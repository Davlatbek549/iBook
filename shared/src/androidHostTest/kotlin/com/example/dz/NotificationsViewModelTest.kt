package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.core.time.localUtcOffsetMillis
import com.example.dz.domain.model.AppNotification
import com.example.dz.domain.model.NotificationCategory
import com.example.dz.domain.repository.NotificationRepository
import com.example.dz.domain.usecase.notification.GetNotificationsUseCase
import com.example.dz.domain.usecase.notification.MarkNotificationAsReadUseCase
import com.example.dz.presentation.notifications.NotificationFilter
import com.example.dz.presentation.notifications.NotificationsEffect
import com.example.dz.presentation.notifications.NotificationsEvent
import com.example.dz.presentation.notifications.NotificationsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationsViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    /** Noon local time on a day well clear of any boundary, wherever the test runs. */
    private val noon: Long = run {
        val approximate = 20_600L * 86_400_000 + 12 * 3_600_000
        approximate - localUtcOffsetMillis(approximate)
    }
    private fun hoursAgo(hours: Int) = Instant.fromEpochMilliseconds(noon - hours * 3_600_000L)

    private fun note(id: String, category: NotificationCategory, hoursAgo: Int, read: Boolean = false) =
        AppNotification(id, category, "Title $id", "Message $id", hoursAgo(hoursAgo), isRead = read)

    /** A feed the test controls; can hold every mark-read until [gate] opens, and counts how many run at once. */
    private class Feed(
        var notifications: AppResult<List<AppNotification>>,
        val failing: Set<String> = emptySet(),
    ) : NotificationRepository {
        var gate: CompletableDeferred<Unit>? = null
        var inFlight = 0
        var mostAtOnce = 0
        val marked = mutableListOf<String>()

        /** What the device kept from last time; null is nothing kept. */
        var cached: List<AppNotification>? = null
        /** When set, loading the feed waits on it — a server still waking up. */
        var loadGate: CompletableDeferred<Unit>? = null

        override suspend fun getNotifications(): AppResult<List<AppNotification>> {
            loadGate?.await()
            return notifications
        }

        override suspend fun getCachedNotifications(): List<AppNotification>? = cached

        override suspend fun markAsRead(notificationId: String): AppResult<AppNotification> {
            inFlight++
            mostAtOnce = maxOf(mostAtOnce, inFlight)
            gate?.await()
            inFlight--
            marked += notificationId
            if (notificationId in failing) return AppResult.Error(AppError.Network)
            val note = (notifications as AppResult.Success).data.first { it.id == notificationId }
            return AppResult.Success(note.copy(isRead = true))
        }
    }

    private fun viewModel(feed: Feed) =
        NotificationsViewModel(GetNotificationsUseCase(feed), MarkNotificationAsReadUseCase(feed), now = { noon })

    @Test
    fun `today and earlier are split on the reader's local day, from each createdAt`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Success(listOf(note("a", NotificationCategory.Chat, 2), note("b", NotificationCategory.Goals, 30, read = true))))
        val vm = viewModel(feed)
        assertTrue(vm.uiState.value.isFirstLoad)
        advanceUntilIdle()

        assertEquals(listOf("a"), vm.uiState.value.todayItems.map { it.id })
        assertEquals(listOf("b"), vm.uiState.value.earlierItems.map { it.id })
        assertEquals(1, vm.uiState.value.unreadCount)
    }

    @Test
    fun `the filters narrow by the server's category, with chat under friends`() = runTest(dispatcher) {
        val vm = viewModel(
            Feed(
                AppResult.Success(
                    listOf(
                        note("chat", NotificationCategory.Chat, 1),
                        note("friend", NotificationCategory.Friends, 1),
                        note("goal", NotificationCategory.Goals, 1),
                        note("store", NotificationCategory.Store, 1),
                        note("other", NotificationCategory.Other, 1),
                    )
                )
            )
        )
        advanceUntilIdle()

        fun shown(filter: NotificationFilter): List<String> {
            vm.onEvent(NotificationsEvent.FilterSelected(filter))
            return vm.uiState.value.visibleItems.map { it.id }
        }
        assertEquals(listOf("chat", "friend"), shown(NotificationFilter.Friends))
        assertEquals(listOf("goal"), shown(NotificationFilter.Goals))
        assertEquals(listOf("store"), shown(NotificationFilter.Store))
        assertEquals(5, shown(NotificationFilter.All).size)
    }

    @Test
    fun `a feed that fails to load says so, and retry loads it`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Error(AppError.Timeout))
        val vm = viewModel(feed)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.showsError)
        assertFalse(vm.uiState.value.isEmpty)

        feed.notifications = AppResult.Success(emptyList())
        vm.onEvent(NotificationsEvent.RetryClicked)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isEmpty)
    }

    @Test
    fun `mark all read sends at most four at a time and marks each as the server confirms it`() = runTest(dispatcher) {
        val notes = (1..10).map { note("n$it", NotificationCategory.Friends, 1) }
        val feed = Feed(AppResult.Success(notes)).apply { gate = CompletableDeferred() }
        val vm = viewModel(feed)
        advanceUntilIdle()

        vm.onEvent(NotificationsEvent.MarkAllReadClicked)
        advanceUntilIdle()

        assertEquals(4, feed.mostAtOnce)
        assertTrue(vm.uiState.value.isMarkingAllRead)
        // Nothing has been confirmed yet, so nothing is shown read yet.
        assertEquals(10, vm.uiState.value.unreadCount)
        // A second press while it works is not a second round of requests.
        vm.onEvent(NotificationsEvent.MarkAllReadClicked)

        feed.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(10, feed.marked.size)
        assertEquals(0, vm.uiState.value.unreadCount)
        assertFalse(vm.uiState.value.isMarkingAllRead)
        assertEquals(0, vm.uiState.value.markAllFailedCount)
    }

    @Test
    fun `a partial failure leaves those unread and says how many, and pressing again finishes`() = runTest(dispatcher) {
        val notes = (1..5).map { note("n$it", NotificationCategory.Goals, 1) }
        val vm = viewModel(Feed(AppResult.Success(notes), failing = setOf("n2", "n4")))
        advanceUntilIdle()

        vm.onEvent(NotificationsEvent.MarkAllReadClicked)
        advanceUntilIdle()

        assertEquals(listOf("n2", "n4"), vm.uiState.value.items.filter { it.unread }.map { it.id })
        assertEquals(2, vm.uiState.value.markAllFailedCount)
        assertFalse(vm.uiState.value.isMarkingAllRead)
    }

    @Test
    fun `pressing again after a partial failure only resends the ones still unread`() = runTest(dispatcher) {
        val notes = (1..3).map { note("n$it", NotificationCategory.Goals, 1) }
        val feed = Feed(AppResult.Success(notes), failing = setOf("n2"))
        val vm = viewModel(feed)
        advanceUntilIdle()
        vm.onEvent(NotificationsEvent.MarkAllReadClicked)
        advanceUntilIdle()
        feed.marked.clear()

        vm.onEvent(NotificationsEvent.MarkAllReadClicked)
        advanceUntilIdle()

        assertEquals(listOf("n2"), feed.marked)
    }

    @Test
    fun `tapping a friends or chat notification opens the friends list and marks it read`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Success(listOf(note("chat", NotificationCategory.Chat, 1))))
        val vm = viewModel(feed)
        advanceUntilIdle()

        vm.onEvent(NotificationsEvent.NotificationClicked("chat"))
        assertEquals(NotificationsEffect.NavigateToFriends, vm.effects.first())
        advanceUntilIdle()

        assertEquals(listOf("chat"), feed.marked)
        assertEquals(0, vm.uiState.value.unreadCount)
    }

    @Test
    fun `a tap the server does not take puts the unread dot back`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Success(listOf(note("goal", NotificationCategory.Goals, 1))), failing = setOf("goal"))
        val vm = viewModel(feed)
        advanceUntilIdle()

        vm.onEvent(NotificationsEvent.NotificationClicked("goal"))
        assertEquals(0, vm.uiState.value.unreadCount)
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.unreadCount)
    }

    // ── Opening on what was there last time ──────────────────────────────────────────────────

    @Test
    fun `the feed opens on what was there last time, and the server's feed replaces it`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Success(listOf(note("b", NotificationCategory.Friends, 1), note("a", NotificationCategory.Chat, 2, read = true)))).apply {
            cached = listOf(note("a", NotificationCategory.Chat, 2))
            loadGate = CompletableDeferred()
        }
        val vm = viewModel(feed)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.isFirstLoad, "no spinner: there is something to show")
        assertEquals(listOf("a"), vm.uiState.value.items.map { it.id })
        assertEquals(1, vm.uiState.value.unreadCount)

        feed.loadGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(listOf("b", "a"), vm.uiState.value.items.map { it.id })
        assertEquals(1, vm.uiState.value.unreadCount)
    }

    @Test
    fun `offline, the feed kept from last time stays, with no error over it`() = runTest(dispatcher) {
        val feed = Feed(AppResult.Error(AppError.Network)).apply { cached = listOf(note("a", NotificationCategory.Chat, 2)) }
        val vm = viewModel(feed)
        advanceUntilIdle()

        assertFalse(vm.uiState.value.showsError)
        assertFalse(vm.uiState.value.isEmpty)
        assertEquals(listOf("a"), vm.uiState.value.items.map { it.id })
    }
}
