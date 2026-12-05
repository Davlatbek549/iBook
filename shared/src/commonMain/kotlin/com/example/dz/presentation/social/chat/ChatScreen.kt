package com.example.dz.presentation.social.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.OrganicAvatar
import com.example.dz.designsystem.components.organic.OrganicCircleIconButton
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.components.organic.OrganicScreen
import com.example.dz.designsystem.components.organic.organicIdentityTint
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.core.time.localDayKey
import com.example.dz.presentation.book.review.formatDate
import com.example.dz.presentation.social.common.SocialErrorCard
import com.example.dz.presentation.social.common.SocialLoadingCard
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.chat_loading
import dz.shared.generated.resources.chat_message_placeholder
import dz.shared.generated.resources.chat_not_sent
import dz.shared.generated.resources.chat_sending
import dz.shared.generated.resources.chat_today
import dz.shared.generated.resources.chat_yesterday
import dz.shared.generated.resources.friends_reading_book
import dz.shared.generated.resources.person_open_profile
import dz.shared.generated.resources.person_open_profile_unnamed
import org.jetbrains.compose.resources.stringResource

/**
 * Chat — one thread with a friend, from dz-server's `/messages/{friendId}`.
 *
 * Geometry from `#scr-chat`: 38dp back button, 40dp avatar with bold 15sp name + "Reading {book}"
 * subtitle — the avatar and name together open the friend's detail, as the handoff's "Header ->
 * Friend detail" asks — plain sent/received bubbles with no per-message time, and a pill composer with the send
 * button. The mock draws one "Today" divider; here there is one wherever the day changes, worked
 * out from each message's `createdAt` in the reader's own timezone.
 *
 * A message is drawn the moment it is sent, faded while it is on its way. One the server did not
 * take stays in the thread marked "Not sent · Tap to retry" — it is never dropped.
 *
 * Left out, because the contract has nothing behind them: the book-share card (a message is plain
 * text, with no attachment type), the "..." typing indicator (no typing signal), and the leading
 * "+" (nothing to attach). The mock draws no read receipts, so `readAt` is carried but not shown.
 */
@Composable
fun ChatScreen(
    uiState: ChatUiState = ChatUiState(),
    onEvent: (ChatEvent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    // Whether the reader is down at the newest message. Only the reader moving the thread changes
    // it: the thread growing below them leaves the offset where it was, so it does not.
    var atNewest by remember { mutableStateOf(true) }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.value }.collect { offset -> atNewest = offset >= scroll.maxValue - FOLLOW_SLOP_PX }
    }
    // What arrives — the thread loading, a reply a check found — is followed to the bottom only
    // when the reader is already there. Reading back up through the thread, they stay put.
    LaunchedEffect(uiState.messages.size) {
        if (atNewest) scroll.animateScrollTo(scroll.maxValue)
    }
    // Their own message, just sent or sent again, is always shown: they are looking for it.
    val newestSending = uiState.messages.lastOrNull { it.fromMe && it.status == SendStatus.Sending }?.id
    LaunchedEffect(newestSending) {
        if (newestSending != null) scroll.animateScrollTo(scroll.maxValue)
    }
    val todayKey = remember(uiState.messages) { localDayKey(currentEpochMillis()) }

    OrganicScreen(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ORGANIC_GUTTER, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OrganicCircleIconButton(
                    icon = OrganicIcons.ChevronLeft,
                    onClick = { onEvent(ChatEvent.BackClicked) },
                    contentDescription = "Back",
                    size = 38.dp
                )

                FriendIdentity(
                    friendName = uiState.friendName,
                    onClick = { onEvent(ChatEvent.FriendClicked) },
                    modifier = Modifier.weight(1f),
                ) {
                    OrganicAvatar(
                        name = uiState.friendName,
                        size = 40.dp,
                        fontSize = 16.sp,
                        background = organicIdentityTint(uiState.friendId),
                        textColor = Color.White,
                        photo = uiState.friendAvatarUrl,
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.friendName,
                            fontFamily = organicBodyFontFamily(),
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = OrganicColors.text
                        )
                        val bookTitle = uiState.friendCurrentBookTitle
                        if (bookTitle != null) {
                            Text(
                                text = stringResource(Res.string.friends_reading_book, bookTitle),
                                fontFamily = organicBodyFontFamily(),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = OrganicColors.accent2_900
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = OrganicColors.neutral200)

            // Messages List
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scroll)
                    .padding(horizontal = ORGANIC_GUTTER, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val errorMessage = uiState.errorMessage
                if (uiState.isFirstLoad) {
                    SocialLoadingCard(title = stringResource(Res.string.chat_loading))
                } else if (uiState.showsError && errorMessage != null) {
                    SocialErrorCard(message = errorMessage, onRetry = { onEvent(ChatEvent.RetryLoadClicked) })
                }

                uiState.messages.forEachIndexed { index, message ->
                    if (index == 0 || uiState.messages[index - 1].dayKey != message.dayKey) {
                        OrganicKicker(
                            text = dayLabel(message, todayKey),
                            color = OrganicColors.neutral600,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    }
                    Bubble(
                        message = message,
                        onRetry = { onEvent(ChatEvent.RetrySendClicked(message.id)) },
                    )
                }
            }

            // Composer Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OrganicColors.bg)
                    .navigationBarsPadding()
                    .padding(horizontal = ORGANIC_GUTTER, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(OrganicShape.pill))
                        .background(OrganicColors.neutral100)
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BasicTextField(
                        value = uiState.composerText,
                        onValueChange = { onEvent(ChatEvent.ComposerChanged(it)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = organicBodyFontFamily(),
                            fontSize = 14.sp,
                            color = OrganicColors.text
                        ),
                        cursorBrush = SolidColor(OrganicColors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (uiState.canSend) onEvent(ChatEvent.SendClicked)
                        }),
                        decorationBox = { innerTextField ->
                            if (uiState.composerText.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.chat_message_placeholder, uiState.firstName),
                                    fontFamily = organicBodyFontFamily(),
                                    fontSize = 14.sp,
                                    color = OrganicColors.neutral600
                                )
                            }
                            innerTextField()
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (uiState.canSend) OrganicColors.accent else OrganicColors.neutral300)
                        .clickable(enabled = uiState.canSend, role = Role.Button) {
                            onEvent(ChatEvent.SendClicked)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = OrganicIcons.Send,
                        contentDescription = "Send",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * The header's avatar and name as one tap target that opens the friend's profile — at least 48dp
 * tall though the avatar is 40, with the same ripple as every other tappable row. Read out as one
 * thing, "Open Maya Okonjo's profile", rather than the name and subtitle separately.
 */
@Composable
private fun FriendIdentity(
    friendName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val description = if (friendName.isBlank()) {
        stringResource(Res.string.person_open_profile_unnamed)
    } else {
        stringResource(Res.string.person_open_profile, friendName)
    }
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(OrganicShape.radiusLg))
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** How far above the bottom, in pixels, still counts as being at the newest message. */
private const val FOLLOW_SLOP_PX = 48

/** "Today", "Yesterday", or the date — "17 Sep 2026" — for anything older. */
@Composable
private fun dayLabel(message: ChatMessageUi, todayKey: Int): String = when (message.dayKey) {
    todayKey -> stringResource(Res.string.chat_today)
    todayKey - 1 -> stringResource(Res.string.chat_yesterday)
    else -> formatDate(message.sentAtMillis)
}

@Composable
private fun Bubble(
    message: ChatMessageUi,
    onRetry: () -> Unit,
) {
    val fromMe = message.fromMe
    val failed = message.status == SendStatus.Failed
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (failed) Modifier.clickable(role = Role.Button, onClick = onRetry) else Modifier),
        horizontalAlignment = if (fromMe) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .alpha(if (message.status == SendStatus.Sent) 1f else 0.55f)
                .widthIn(max = 265.dp)
                .clip(
                    RoundedCornerShape(
                        topStart = OrganicShape.radiusLg,
                        topEnd = OrganicShape.radiusLg,
                        bottomStart = if (fromMe) OrganicShape.radiusLg else 6.dp,
                        bottomEnd = if (fromMe) 6.dp else OrganicShape.radiusLg
                    )
                )
                .background(if (fromMe) OrganicColors.accent else OrganicColors.neutral200)
                .padding(horizontal = 15.dp, vertical = 12.dp)
        ) {
            Text(
                text = message.text,
                fontFamily = organicBodyFontFamily(),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = if (fromMe) Color.White else OrganicColors.text
            )
        }
        when (message.status) {
            SendStatus.Sent -> Unit
            SendStatus.Sending -> Text(
                text = stringResource(Res.string.chat_sending),
                fontFamily = organicBodyFontFamily(),
                fontSize = 11.sp,
                color = OrganicColors.neutral600
            )
            SendStatus.Failed -> Text(
                text = stringResource(Res.string.chat_not_sent),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = OrganicColors.accent700
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 375, heightDp = 820)
@Composable
private fun ChatScreenPreview() {
    ChatScreen()
}
