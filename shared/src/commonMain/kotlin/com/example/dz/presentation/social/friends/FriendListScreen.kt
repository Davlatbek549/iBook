package com.example.dz.presentation.social.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.buildAnnotatedString
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.ORGANIC_TAB_BAR_CLEARANCE
import com.example.dz.designsystem.components.organic.OrganicPersonRowAvatar
import com.example.dz.designsystem.components.organic.OrganicCircleIconButton
import com.example.dz.designsystem.components.organic.OrganicConfirmDialog
import com.example.dz.designsystem.components.organic.OrganicSwipeAction
import com.example.dz.designsystem.components.organic.OrganicSwipeRow
import com.example.dz.designsystem.components.organic.OrganicToast
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.components.organic.OrganicScreen
import com.example.dz.designsystem.components.organic.OrganicScreenHeader
import com.example.dz.designsystem.components.organic.organicIdentityTint
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.presentation.common.shortAge
import com.example.dz.presentation.social.common.SocialErrorCard
import com.example.dz.presentation.social.common.SocialLoadingCard
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.friends_action_archive
import dz.shared.generated.resources.friends_action_delete
import dz.shared.generated.resources.friends_action_mute
import dz.shared.generated.resources.friends_action_unarchive
import dz.shared.generated.resources.friends_action_unmute
import dz.shared.generated.resources.friends_archived_count
import dz.shared.generated.resources.friends_archived_hide
import dz.shared.generated.resources.friends_archived_show
import dz.shared.generated.resources.friends_failed_archive
import dz.shared.generated.resources.friends_failed_body
import dz.shared.generated.resources.friends_failed_mute
import dz.shared.generated.resources.friends_failed_remove
import dz.shared.generated.resources.friends_failed_unarchive
import dz.shared.generated.resources.friends_failed_unmute
import dz.shared.generated.resources.friends_loading
import dz.shared.generated.resources.friends_muted
import dz.shared.generated.resources.friends_remove_body
import dz.shared.generated.resources.friends_remove_cancel
import dz.shared.generated.resources.friends_remove_confirm
import dz.shared.generated.resources.friends_remove_title
import dz.shared.generated.resources.friends_no_book_open
import dz.shared.generated.resources.friends_read_ago
import dz.shared.generated.resources.friends_read_just_now
import dz.shared.generated.resources.friends_unread_messages
import dz.shared.generated.resources.friends_quiet_lately
import dz.shared.generated.resources.friends_reading_book
import dz.shared.generated.resources.friends_search
import dz.shared.generated.resources.friends_title
import dz.shared.generated.resources.friend_reading_now
import dz.shared.generated.resources.person_profile
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Friends — search, then who is reading right now against who has gone quiet. An empty roster
 * never renders here at all: [FriendListViewModel] hands off to the dedicated empty screen instead.
 *
 * Everything here is dz-server's `/friends`. A reading-now row's time is when that friend last read
 * their current book — the only clock the contract carries. Nothing says when a quiet friend was
 * last around, so those rows have no time at all rather than one that looks measured. "3 shared
 * shelves" has no source either and is left out.
 *
 * Friend requests waiting on the reader sit in the banner under search; Review opens them in a
 * sheet (see [FriendRequestsSheet]).
 *
 * Tapping a row opens the chat with that friend; tapping its avatar opens their profile.
 *
 * Each row swipes (see [OrganicSwipeRow]): left reveals Archive, Mute and Delete, and a full swipe
 * right archives. Archived friends wait in a section of their own at the bottom, closed until the
 * reader opens it. Every change shows at once and is put back, with a toast, if the server refuses.
 *
 * Geometry from `dz-all-screens.html`.
 */
@Composable
fun FriendListScreen(
    uiState: FriendListUiState = FriendListUiState(),
    onEvent: (FriendListEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Read once per composition of the screen, not per row: every "2h ago" on the list is measured
    // from the same moment.
    val now = remember(uiState.friends, uiState.requests) { currentEpochMillis() }

    // One row open at a time; scrolling the list closes it, as tapping anywhere else does.
    var openRowId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) openRowId = null
    }
    val rowFor: @Composable (FriendRowUi, String, String?) -> Unit = { friend, subtitle, time ->
        SwipeableFriendRow(
            friend = friend,
            subtitle = subtitle,
            time = time,
            unread = uiState.unreadFor(friend.id),
            isOpen = openRowId == friend.id,
            onOpenChange = { open -> openRowId = if (open) friend.id else openRowId.takeUnless { it == friend.id } },
            onClick = {
                if (openRowId != null) openRowId = null else onEvent(FriendListEvent.FriendClicked(friend.id))
            },
            onAvatarClick = {
                if (openRowId != null) openRowId = null else onEvent(FriendListEvent.FriendAvatarClicked(friend.id))
            },
            onEvent = onEvent,
        )
    }

    OrganicScreen(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(top = 16.dp, bottom = ORGANIC_TAB_BAR_CLEARANCE),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item(key = "header") {
                OrganicScreenHeader(
                    title = stringResource(Res.string.friends_title),
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    trailing = {
                        OrganicCircleIconButton(
                            icon = OrganicIcons.Friends,
                            onClick = { onEvent(FriendListEvent.AddFriendClicked) },
                            contentDescription = stringResource(Res.string.friends_title),
                            size = 38.dp,
                            iconSize = 17.dp,
                            background = OrganicColors.accent,
                            tint = Color.White,
                        )
                    },
                )
            }

            item(key = "search") {
                FriendSearchField(
                    value = uiState.query,
                    onValueChange = { onEvent(FriendListEvent.QueryChanged(it)) },
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                )
            }

            if (uiState.requests.isNotEmpty()) {
                item(key = "requests") {
                    FriendRequestsBanner(
                        requests = uiState.requests,
                        onReview = { onEvent(FriendListEvent.ReviewRequestsClicked) },
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
            }

            val errorMessage = uiState.errorMessage
            if (uiState.isFirstLoad) {
                item(key = "loading") {
                    SocialLoadingCard(
                        title = stringResource(Res.string.friends_loading),
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
            } else if (uiState.showsError && errorMessage != null) {
                item(key = "error") {
                    SocialErrorCard(
                        message = errorMessage,
                        onRetry = { onEvent(FriendListEvent.RetryClicked) },
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
            }

            if (uiState.readingNow.isNotEmpty()) {
                item(key = "reading-now-label") {
                    OrganicKicker(
                        text = stringResource(Res.string.friend_reading_now),
                        color = OrganicColors.neutral600,
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
                items(uiState.readingNow.size, key = { "reading-${uiState.readingNow[it].id}" }) { index ->
                    val friend = uiState.readingNow[index]
                    rowFor(friend, readingSubtitle(friend), readingTime(friend, now))
                }
            }

            if (uiState.quietLately.isNotEmpty()) {
                item(key = "quiet-label") {
                    OrganicKicker(
                        text = stringResource(Res.string.friends_quiet_lately),
                        color = OrganicColors.neutral600,
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
                items(uiState.quietLately.size, key = { "quiet-${uiState.quietLately[it].id}" }) { index ->
                    val friend = uiState.quietLately[index]
                    rowFor(friend, stringResource(Res.string.friends_no_book_open), null)
                }
            }

            val archived = uiState.archived
            if (archived.isNotEmpty()) {
                item(key = "archived-label") {
                    ArchivedSectionHeader(
                        count = archived.size,
                        expanded = uiState.isArchivedExpanded,
                        onToggle = { onEvent(FriendListEvent.ArchivedSectionToggled) },
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
                if (uiState.isArchivedExpanded) {
                    items(archived.size, key = { "archived-${archived[it].id}" }) { index ->
                        val friend = archived[index]
                        if (friend.currentBookTitle != null) {
                            rowFor(friend, readingSubtitle(friend), readingTime(friend, now))
                        } else {
                            rowFor(friend, stringResource(Res.string.friends_no_book_open), null)
                        }
                    }
                }
            }
        }

        uiState.confirmingRemoval?.let { friend ->
            RemoveFriendDialog(
                name = friend.name,
                onConfirm = { onEvent(FriendListEvent.RemoveConfirmed) },
                onDismiss = { onEvent(FriendListEvent.RemoveDismissed) },
            )
        }

        // A change that was put back. Up for three seconds, as Settings' toast is, then gone.
        val failure = uiState.failure
        LaunchedEffect(failure?.id) {
            if (failure != null) {
                delay(FAILURE_VISIBLE_MS)
                onEvent(FriendListEvent.FailureShown)
            }
        }
        // Kept after the failure clears, so the toast has something to show while it fades out.
        var lastFailure by remember { mutableStateOf(failure) }
        if (failure != null) lastFailure = failure
        OrganicToast(
            visible = failure != null,
            title = lastFailure?.let { failureTitle(it) }.orEmpty(),
            body = stringResource(Res.string.friends_failed_body),
            icon = OrganicIcons.Alert,
            iconBackground = OrganicColors.danger,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = ORGANIC_GUTTER, end = ORGANIC_GUTTER, bottom = ORGANIC_TAB_BAR_CLEARANCE),
        )

        if (uiState.isReviewingRequests && uiState.requests.isNotEmpty()) {
            FriendRequestsSheet(
                requests = uiState.requests,
                answeringIds = uiState.answeringRequestIds,
                error = uiState.requestError,
                now = now,
                onAccept = { onEvent(FriendListEvent.AcceptRequestClicked(it)) },
                onDecline = { onEvent(FriendListEvent.DeclineRequestClicked(it)) },
                onDismiss = { onEvent(FriendListEvent.RequestsDismissed) },
            )
        }
    }
}

@Composable
private fun FriendSearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(OrganicShape.pill))
            .background(OrganicColors.neutral200),
        textStyle = TextStyle(
            fontFamily = organicBodyFontFamily(),
            fontSize = 14.sp,
            color = OrganicColors.text
        ),
        singleLine = true,
        cursorBrush = SolidColor(OrganicColors.accent),
        decorationBox = { innerTextField ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = OrganicIcons.Search,
                    contentDescription = null,
                    tint = OrganicColors.neutral600,
                    modifier = Modifier.size(16.dp)
                )
                Box {
                    if (value.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.friends_search),
                            fontFamily = organicBodyFontFamily(),
                            fontSize = 14.sp,
                            color = OrganicColors.neutral600
                        )
                    }
                    innerTextField()
                }
            }
        }
    )
}

@Composable
private fun FriendRow(
    friend: FriendRowUi,
    subtitle: String,
    modifier: Modifier = Modifier,
    time: String? = null,
    /** Messages from them the reader has not opened. Zero draws nothing. */
    unread: Int = 0,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            // With the avatar's 48dp target, these draw as 11 and 13 around its 46dp circle.
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrganicPersonRowAvatar(
            name = friend.name,
            background = organicIdentityTint(friend.id),
            contentDescription = stringResource(Res.string.person_profile, friend.name),
            onClick = onAvatarClick,
            photo = friend.avatarUrl,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = friend.name,
                    fontFamily = organicBodyFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = OrganicColors.text,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (friend.muted) {
                    Icon(
                        imageVector = OrganicIcons.BellOff,
                        contentDescription = stringResource(Res.string.friends_muted),
                        tint = OrganicColors.neutral600,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
            Text(
                text = subtitle,
                fontFamily = organicBodyFontFamily(),
                fontSize = 12.sp,
                lineHeight = 16.8.sp,
                color = OrganicColors.neutral700
            )
        }
        if (time != null) {
            Text(
                text = time,
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = OrganicColors.accent700
            )
        }
        if (unread > 0) {
            UnreadBadge(count = unread, muted = friend.muted)
        }
    }
}

/**
 * How many messages are waiting, on the right of the row: "1" to "9", then "9+". A muted friend's
 * still count, as the server counts them, but in grey: waiting, not calling for the reader.
 */
@Composable
private fun UnreadBadge(count: Int, muted: Boolean = false) {
    val description = pluralStringResource(Res.plurals.friends_unread_messages, count, count)
    Box(
        modifier = Modifier
            .heightIn(min = 20.dp)
            .widthIn(min = 20.dp)
            .clip(CircleShape)
            .background(if (muted) OrganicColors.neutral500 else OrganicColors.accent700)
            .padding(horizontal = 6.dp)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (count > 9) "9+" else count.toString(),
            fontFamily = organicBodyFontFamily(),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = Color.White,
        )
    }
}

/**
 * [FriendRow] on an [OrganicSwipeRow], edge to edge so the actions sit flush with the screen; the
 * row keeps the gutter inside. Archived friends get Unarchive in Archive's place, and Mute turns
 * to Unmute for a muted one.
 */
@Composable
private fun SwipeableFriendRow(
    friend: FriendRowUi,
    subtitle: String,
    time: String?,
    unread: Int,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onAvatarClick: () -> Unit,
    onEvent: (FriendListEvent) -> Unit,
) {
    val archive = OrganicSwipeAction(
        label = stringResource(if (friend.archived) Res.string.friends_action_unarchive else Res.string.friends_action_archive),
        icon = OrganicIcons.Archive,
        background = OrganicColors.accent2_500,
        onClick = { onEvent(FriendListEvent.ArchiveToggled(friend.id)) },
    )
    val mute = OrganicSwipeAction(
        label = stringResource(if (friend.muted) Res.string.friends_action_unmute else Res.string.friends_action_mute),
        icon = if (friend.muted) OrganicIcons.Bell else OrganicIcons.BellOff,
        background = OrganicColors.neutral700,
        onClick = { onEvent(FriendListEvent.MuteToggled(friend.id)) },
    )
    val delete = OrganicSwipeAction(
        label = stringResource(Res.string.friends_action_delete),
        icon = OrganicIcons.Trash,
        background = OrganicColors.danger,
        onClick = { onEvent(FriendListEvent.DeleteClicked(friend.id)) },
    )
    OrganicSwipeRow(
        actions = listOf(archive, mute, delete),
        isOpen = isOpen,
        onOpenChange = onOpenChange,
        rightSwipe = archive,
    ) {
        FriendRow(
            friend = friend,
            subtitle = subtitle,
            time = time,
            unread = unread,
            modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
            onClick = onClick,
            onAvatarClick = onAvatarClick,
        )
    }
}

/** "Archived · 3" with a chevron that turns when the section opens. Tapping anywhere on it toggles. */
@Composable
private fun ArchivedSectionHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val toggleLabel = stringResource(if (expanded) Res.string.friends_archived_hide else Res.string.friends_archived_show)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrganicShape.pill))
            .clickable(role = Role.Button, onClickLabel = toggleLabel, onClick = onToggle)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrganicKicker(
            text = stringResource(Res.string.friends_archived_count, count),
            color = OrganicColors.neutral600,
        )
        Icon(
            imageVector = OrganicIcons.ChevronDown,
            contentDescription = null,
            tint = OrganicColors.neutral600,
            modifier = Modifier.size(12.dp).rotate(if (expanded) 180f else 0f),
        )
    }
}

@Composable
private fun RemoveFriendDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    OrganicConfirmDialog(
        icon = OrganicIcons.Trash,
        title = stringResource(Res.string.friends_remove_title, name),
        body = buildAnnotatedString { append(stringResource(Res.string.friends_remove_body)) },
        dismissText = stringResource(Res.string.friends_remove_cancel),
        confirmText = stringResource(Res.string.friends_remove_confirm),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        confirmColor = OrganicColors.danger,
    )
}

@Composable
private fun readingSubtitle(friend: FriendRowUi): String =
    stringResource(Res.string.friends_reading_book, friend.currentBookTitle.orEmpty())

@Composable
private fun readingTime(friend: FriendRowUi, now: Long): String? =
    friend.lastReadAtMillis?.let { readAt ->
        shortAge(readAt, now)?.let { stringResource(Res.string.friends_read_ago, it) }
            ?: stringResource(Res.string.friends_read_just_now)
    }

@Composable
private fun failureTitle(failure: FriendActionFailure): String = stringResource(
    when (failure.action) {
        FriendAction.Archive -> Res.string.friends_failed_archive
        FriendAction.Unarchive -> Res.string.friends_failed_unarchive
        FriendAction.Mute -> Res.string.friends_failed_mute
        FriendAction.Unmute -> Res.string.friends_failed_unmute
        FriendAction.Remove -> Res.string.friends_failed_remove
    },
    failure.friendName,
)

private const val FAILURE_VISIBLE_MS = 3_000L

@Preview
@Composable
private fun FriendListScreenPreview() {
    FriendListScreen()
}
