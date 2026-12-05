package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.core.time.LocalDate
import com.example.dz.core.time.localDate
import com.example.dz.core.time.localHourOfDay
import com.example.dz.data.billing.FakeStoreAnswer
import com.example.dz.data.billing.FakeStoreBilling
import com.example.dz.data.billing.FakeStoreRequest
import com.example.dz.data.billing.PurchaseLedger
import com.example.dz.data.billing.UnavailableStoreBilling
import com.example.dz.data.repository.MembershipRepositoryImpl
import com.example.dz.data.repository.PurchaseRepositoryImpl
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StorePurchaseResult
import com.example.dz.domain.billing.addTo
import com.example.dz.domain.model.Author
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.domain.repository.BookRepository
import com.example.dz.presentation.payment.payment_failed.PaymentFailedViewModel
import com.example.dz.presentation.payment.payment_success.PaymentSuccessEffect
import com.example.dz.presentation.payment.payment_success.PaymentSuccessEvent
import com.example.dz.presentation.payment.payment_success.PaymentSuccessViewModel
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsEffect
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsEvent
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsNotice
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsViewModel
import com.example.dz.presentation.premium_membership.PremiumMembershipEvent
import com.example.dz.presentation.premium_membership.PremiumMembershipViewModel
import com.example.dz.presentation.premium_membership.PremiumNotice
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StoreBillingTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun local(user: String = "alice") = FakeLocalDataSource().apply {
        saveUserSession(user, user, "$user@example.com", "token", "refresh", true)
    }

    private val frankenstein = Book("gutenberg-84", "Frankenstein", authors = listOf(Author("mary", "Mary Shelley")))

    /** Answers the fake store's next payment sheet as soon as it opens. */
    private fun TestScope.answerNext(store: FakeStoreBilling, answer: FakeStoreAnswer) = async(start = CoroutineStart.UNDISPATCHED) {
        store.request.filterIsInstance<FakeStoreRequest.Payment>().first().answer(answer)
    }

    // ── The fake store ────────────────────────────────────────────────────────

    @Test fun fakeStoreEndsEachPaymentTheWayItIsTold() = runTest(dispatcher) {
        val store = FakeStoreBilling(now = { 1_000 })
        val book = DzProducts.book("gutenberg-84")

        answerNext(store, FakeStoreAnswer.Cancel)
        assertEquals(StorePurchaseResult.Cancelled, store.purchase(book))
        answerNext(store, FakeStoreAnswer.Decline)
        assertEquals(StorePurchaseResult.Failed(StoreFailure.PaymentDeclined), store.purchase(book))
        answerNext(store, FakeStoreAnswer.Wait)
        assertEquals(StorePurchaseResult.Pending, store.purchase(book))
        answerNext(store, FakeStoreAnswer.Pay)
        val paid = assertIs<StorePurchaseResult.Purchased>(store.purchase(book))
        assertEquals(book, paid.receipt.productId)
        assertNull(store.request.value, "the sheet closes once answered")

        assertEquals(StorePurchaseResult.Failed(StoreFailure.AlreadyOwned), store.purchase(book))
        assertEquals(StorePurchaseResult.Failed(StoreFailure.NotForSale), store.purchase("something.else"))
    }

    @Test fun fakeStoreOffersTheFreeTrialOnlyOnce() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val before = (store.products(DzProducts.premiumPlans) as AppResult.Success).data
        assertTrue(before.all { it.freeTrial != null })

        answerNext(store, FakeStoreAnswer.Pay)
        store.purchase(DzProducts.PREMIUM_MONTHLY)
        val after = (store.products(DzProducts.premiumPlans) as AppResult.Success).data
        assertTrue(after.all { it.freeTrial == null })
    }

    @Test fun closingTheFakeSheetCancels() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val closed = async(start = CoroutineStart.UNDISPATCHED) {
            store.request.filterIsInstance<FakeStoreRequest.Payment>().first()
            store.dismiss()
        }
        assertEquals(StorePurchaseResult.Cancelled, store.purchase(DzProducts.PREMIUM_YEARLY))
        closed.await()
    }

    @Test fun releaseBuildsSellNothing() = runTest(dispatcher) {
        assertNull(UnavailableStoreBilling.store)
        assertEquals(AppResult.Success(emptyList()), UnavailableStoreBilling.products(DzProducts.premiumPlans))
        assertEquals(StorePurchaseResult.Failed(StoreFailure.Unavailable), UnavailableStoreBilling.purchase(DzProducts.PREMIUM_YEARLY))
    }

    @Test fun bookProductIdsUseOnlyWhatBothStoresAllow() {
        assertEquals("dz.book.gutenberg_84", DzProducts.book("gutenberg-84"))
        assertEquals("dz.book.ol123m_x", DzProducts.book("OL123M/x"))
    }

    // ── Dates and the ledger ──────────────────────────────────────────────────

    @Test fun monthsFollowTheCalendar() {
        val jan31 = millisOf(2027, 1, 31)
        assertEquals(LocalDate(2027, 2, 28), localDate(StorePeriod(1, StorePeriod.PeriodUnit.Month).addTo(jan31)))
        assertEquals(LocalDate(2027, 3, 31), localDate(StorePeriod(2, StorePeriod.PeriodUnit.Month).addTo(jan31)))
        val leapDay = millisOf(2028, 2, 29)
        assertEquals(LocalDate(2029, 2, 28), localDate(StorePeriod(1, StorePeriod.PeriodUnit.Year).addTo(leapDay)))
        assertEquals(LocalDate(2027, 2, 7), localDate(StorePeriod(1, StorePeriod.PeriodUnit.Week).addTo(millisOf(2027, 1, 31))))
    }

    @Test fun ledgerKeepsEachAccountsPurchasesApart() {
        val local = local("alice")
        val ledger = PurchaseLedger(local)
        val book = PurchaseRecord("A-1", DzProducts.book("gutenberg-84"),
            PurchasedItem.Book("gutenberg-84", "Frankenstein", "Mary Shelley", null), "$4.99", 2_000, StoreName.Fake)
        val plan = PurchaseRecord("A-2", DzProducts.PREMIUM_YEARLY,
            PurchasedItem.Premium(StorePeriod(1, StorePeriod.PeriodUnit.Year), StorePeriod(1, StorePeriod.PeriodUnit.Month)),
            "$69.00", 3_000, StoreName.Fake)
        ledger.add(book)
        ledger.add(plan)
        assertEquals(listOf(plan, book), ledger.all(), "newest first, and both kinds survive storage")

        local.saveUserSession("bob", "Bob", "bob@example.com", "t", "r", true)
        assertEquals(emptyList(), ledger.all())
        local.saveUserSession("alice", "alice", "alice@example.com", "t", "r", true)
        assertEquals(2, ledger.all().size)
    }

    @Test fun membershipCountsRenewalsFromTheEndOfTheTrial() = runTest(dispatcher) {
        val start = millisOf(2027, 1, 10)
        var now = start
        val local = local()
        val ledger = PurchaseLedger(local)
        ledger.add(PurchaseRecord("A-1", DzProducts.PREMIUM_MONTHLY,
            PurchasedItem.Premium(StorePeriod(1, StorePeriod.PeriodUnit.Month), StorePeriod(1, StorePeriod.PeriodUnit.Month)),
            "$7.99", start, StoreName.Fake))
        val repo = MembershipRepositoryImpl(FakeStoreBilling(), ledger, now = { now })

        val inTrial = (repo.current() as AppResult.Success).data!!
        assertTrue(inTrial.inFreeTrial)
        assertEquals(LocalDate(2027, 2, 10), localDate(inTrial.renewsAtMillis))

        now = millisOf(2027, 3, 1)
        val paying = (repo.current() as AppResult.Success).data!!
        assertFalse(paying.inFreeTrial)
        assertEquals(LocalDate(2027, 3, 10), localDate(paying.renewsAtMillis))
    }

    // ── Premium screen ────────────────────────────────────────────────────────

    private fun premiumModel(store: FakeStoreBilling, local: FakeLocalDataSource = local()): PremiumMembershipViewModel {
        val ledger = PurchaseLedger(local)
        return PremiumMembershipViewModel(
            MembershipRepositoryImpl(store, ledger),
            PurchaseRepositoryImpl(store, ledger, Books(frankenstein)),
        )
    }

    @Test fun premiumOffersYearlyFirstWithItsSaving() = runTest(dispatcher) {
        val model = premiumModel(FakeStoreBilling())
        advanceUntilIdle()
        val state = model.uiState.value
        assertNull(state.membership)
        assertEquals(listOf(DzProducts.PREMIUM_YEARLY, DzProducts.PREMIUM_MONTHLY), state.plans.map { it.id })
        assertEquals(DzProducts.PREMIUM_YEARLY, state.selectedPlanId)
        assertEquals(28, state.plans.first().savingsPercent)
        assertNull(state.plans.last().savingsPercent)
        assertTrue(state.canBuy)
    }

    @Test fun subscribingThroughTheStoreTurnsPremiumOn() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val model = premiumModel(store)
        advanceUntilIdle()
        model.onEvent(PremiumMembershipEvent.PlanSelected(DzProducts.PREMIUM_MONTHLY))

        answerNext(store, FakeStoreAnswer.Pay)
        model.onEvent(PremiumMembershipEvent.SubscribeClicked)
        advanceUntilIdle()

        val state = model.uiState.value
        assertEquals(DzProducts.PREMIUM_MONTHLY, state.membership?.productId)
        assertTrue(state.membership!!.inFreeTrial)
        assertEquals(PremiumNotice.Welcome, state.notice)
        assertFalse(state.isPurchasing)
        assertEquals(DzProducts.PREMIUM_YEARLY, state.otherPlan?.id)
    }

    @Test fun aTrialIsRecordedOnlyWhenTheStoreActuallyGaveOne() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val ledger = PurchaseLedger(local())
        val repo = MembershipRepositoryImpl(store, ledger)
        // The price list as the screen first loaded it: both plans still offer the free month.
        val stale = (repo.plans() as AppResult.Success).data

        answerNext(store, FakeStoreAnswer.Pay)
        repo.subscribe(stale.first { it.id == DzProducts.PREMIUM_YEARLY })
        answerNext(store, FakeStoreAnswer.Pay)
        repo.subscribe(stale.first { it.id == DzProducts.PREMIUM_MONTHLY })

        val monthly = (repo.current() as AppResult.Success).data!!
        assertEquals(DzProducts.PREMIUM_MONTHLY, monthly.productId)
        assertFalse(monthly.inFreeTrial, "the store had no trial left to give")
    }

    @Test fun switchingPlansRefreshesWhatIsOffered() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val model = premiumModel(store)
        advanceUntilIdle()
        answerNext(store, FakeStoreAnswer.Pay)
        model.onEvent(PremiumMembershipEvent.SubscribeClicked)
        advanceUntilIdle()
        assertNull(model.uiState.value.otherPlan?.product?.freeTrial)
    }

    @Test fun aCancelledOrDeclinedSubscriptionLeavesTheFreePlan() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val model = premiumModel(store)
        advanceUntilIdle()

        answerNext(store, FakeStoreAnswer.Cancel)
        model.onEvent(PremiumMembershipEvent.SubscribeClicked)
        advanceUntilIdle()
        assertNull(model.uiState.value.membership)
        assertNull(model.uiState.value.notice, "closing the store's sheet needs no message")

        answerNext(store, FakeStoreAnswer.Decline)
        model.onEvent(PremiumMembershipEvent.SubscribeClicked)
        advanceUntilIdle()
        assertNull(model.uiState.value.membership)
        assertEquals(PremiumNotice.Failed(StoreFailure.PaymentDeclined), model.uiState.value.notice)
    }

    @Test fun withNoStorePremiumIsNotOnSale() = runTest(dispatcher) {
        val ledger = PurchaseLedger(local())
        val model = PremiumMembershipViewModel(
            MembershipRepositoryImpl(UnavailableStoreBilling, ledger),
            PurchaseRepositoryImpl(UnavailableStoreBilling, ledger, Books(frankenstein)),
        )
        advanceUntilIdle()
        assertFalse(model.uiState.value.canBuy)
        assertNull(model.uiState.value.membership)
    }

    // ── Buying a book ─────────────────────────────────────────────────────────

    private fun detailsModel(store: FakeStoreBilling, ledger: PurchaseLedger) =
        PurchaseDetailsViewModel("gutenberg-84", PurchaseRepositoryImpl(store, ledger, Books(frankenstein)))

    @Test fun buyingABookKeepsItAndOpensItsSuccessScreen() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val ledger = PurchaseLedger(local())
        val model = detailsModel(store, ledger)
        advanceUntilIdle()
        assertEquals("$4.99", model.uiState.value.price)
        assertTrue(model.uiState.value.canBuy)

        val effect = async(start = CoroutineStart.UNDISPATCHED) { model.effects.first() }
        answerNext(store, FakeStoreAnswer.Pay)
        model.onEvent(PurchaseDetailsEvent.BuyClicked)
        advanceUntilIdle()

        val record = ledger.all().single()
        assertEquals(PurchaseDetailsEffect.NavigateToSuccess(record.orderId), effect.await())
        assertEquals("gutenberg-84", (record.item as PurchasedItem.Book).bookId)

        // Opened again, the book is owned and not for sale.
        val again = detailsModel(store, ledger)
        advanceUntilIdle()
        assertTrue(again.uiState.value.owned)
        assertFalse(again.uiState.value.canBuy)
    }

    @Test fun aDeclinedCardGoesToTheFailureScreenAndARefusalStaysPut() = runTest(dispatcher) {
        val store = FakeStoreBilling()
        val model = detailsModel(store, PurchaseLedger(local()))
        advanceUntilIdle()

        val effect = async(start = CoroutineStart.UNDISPATCHED) { model.effects.first() }
        answerNext(store, FakeStoreAnswer.Decline)
        model.onEvent(PurchaseDetailsEvent.BuyClicked)
        advanceUntilIdle()
        assertEquals(PurchaseDetailsEffect.NavigateToFailure(StoreFailure.PaymentDeclined), effect.await())

        answerNext(store, FakeStoreAnswer.Wait)
        model.onEvent(PurchaseDetailsEvent.BuyClicked)
        advanceUntilIdle()
        assertEquals(PurchaseDetailsNotice.Pending, model.uiState.value.notice)

        // The store account owns it, but this dz account has no record: nothing to retry.
        answerNext(store, FakeStoreAnswer.Pay)
        PurchaseRepositoryImpl(store, PurchaseLedger(local("bob")), Books(frankenstein)).let { other ->
            other.buyBook((other.bookOffer("gutenberg-84") as AppResult.Success).data)
        }
        model.onEvent(PurchaseDetailsEvent.BuyClicked)
        advanceUntilIdle()
        assertEquals(PurchaseDetailsNotice.Refused(StoreFailure.AlreadyOwned), model.uiState.value.notice)
    }

    @Test fun successAndFailureScreensReadTheirOwnRecord() = runTest(dispatcher) {
        val ledger = PurchaseLedger(local())
        ledger.add(PurchaseRecord("GPA.1-2", DzProducts.book("gutenberg-84"),
            PurchasedItem.Book("gutenberg-84", "Frankenstein", "Mary Shelley", null), "$4.99", 5_000, StoreName.GooglePlay))
        val repo = PurchaseRepositoryImpl(FakeStoreBilling(), ledger, Books(frankenstein))

        val success = PaymentSuccessViewModel("GPA.1-2", repo)
        advanceUntilIdle()
        assertEquals("Frankenstein", success.uiState.value.title)
        assertEquals(StoreName.GooglePlay, success.uiState.value.store)
        val receipt = async(start = CoroutineStart.UNDISPATCHED) { success.effects.first() }
        success.onEvent(PaymentSuccessEvent.ViewReceiptClicked)
        assertEquals(PaymentSuccessEffect.NavigateToReceipt("GPA.1-2"), receipt.await())

        val missing = PaymentSuccessViewModel("nope", repo)
        advanceUntilIdle()
        assertTrue(missing.uiState.value.isMissing)

        val failed = PaymentFailedViewModel(StoreFailure.PaymentDeclined, StoreName.AppStore)
        assertEquals(StoreFailure.PaymentDeclined, failed.uiState.value.reason)
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    /** Noon local time on that day, so no timezone can move it to another date. */
    private fun millisOf(year: Int, month: Int, day: Int): Long {
        val hour = 60L * 60 * 1000
        // Starts on or before the day (no leap days, short months) and walks forward an hour at a time.
        var millis = ((year - 1970) * 365L + (month - 1) * 28L) * 24 * hour
        while (true) {
            val date = localDate(millis)
            if (date == LocalDate(year, month, day) && localHourOfDay(millis) == 12) return millis
            millis += hour
        }
    }

    private class Books(private vararg val books: Book) : BookRepository {
        override suspend fun getBookDetails(bookId: String): AppResult<Book> =
            books.firstOrNull { it.id == bookId }?.let { AppResult.Success(it) }
                ?: AppResult.Error(com.example.dz.core.error.AppError.NotFound)
        override suspend fun searchBooks(query: String): AppResult<List<Book>> = AppResult.Success(books.toList())
        override suspend fun getHomeBooks(): AppResult<List<Book>> = AppResult.Success(books.toList())
        override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> = AppResult.Success(emptyList())
        override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = AppResult.Success(null)
        override suspend fun getCategories(): AppResult<List<Category>> = AppResult.Success(emptyList())
        override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = AppResult.Success(0)
        override suspend fun getBookText(textUrl: String): AppResult<String> = AppResult.Success("")
    }
}
