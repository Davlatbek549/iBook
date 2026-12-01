package com.example.dz.presentation.social.friend_detail

import com.example.dz.designsystem.components.organic.OrganicAvatar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.ORGANIC_TAB_BAR_CLEARANCE
import com.example.dz.designsystem.components.organic.OrganicBookCover
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.designsystem.components.organic.OrganicCircleIconButton
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.components.organic.OrganicProgressBar
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.designsystem.theme.organicHeadingFontFamily
import com.example.dz.presentation.social.common.SocialErrorCard
import com.example.dz.presentation.social.common.SocialLoadingCard
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.friend_loading
import dz.shared.generated.resources.friend_message
import dz.shared.generated.resources.friend_reading_now
import dz.shared.generated.resources.friends_no_book_open
import dz.shared.generated.resources.nav_back
import org.jetbrains.compose.resources.stringResource

/**
 * Friend detail — identity on a sage wash, Message, and the book they are reading with how far in
 * they are, all from dz-server's `/friends/{id}`.
 *
 * The frame draws more than the server knows, and those parts are left out rather than filled:
 * the "books in 2026" and "day streak" cards, "Friends since March" and "3 shared shelves" under
 * the name, and the "Shared with you" collection. Nothing records a friend's yearly count or streak,
 * when a friendship began, or a collection shared between two accounts. The header's options and
 * share buttons are out too — there is nothing yet for either to do.
 *
 * Geometry from `dz-all-screens.html`.
 */
@Composable
fun FriendScreen(
    uiState: FriendDetailUiState = FriendDetailUiState(),
    onEvent: (FriendDetailEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth().background(OrganicColors.bg),
        contentPadding = PaddingValues(bottom = ORGANIC_TAB_BAR_CLEARANCE),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "header") { FriendHeader(uiState = uiState, onEvent = onEvent) }

        val errorMessage = uiState.errorMessage
        if (!uiState.isLoaded) {
            item(key = "status") {
                if (errorMessage != null) {
                    SocialErrorCard(
                        message = errorMessage,
                        onRetry = { onEvent(FriendDetailEvent.RetryClicked) },
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                } else {
                    SocialLoadingCard(
                        title = stringResource(Res.string.friend_loading),
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
            }
            return@LazyColumn
        }

        item(key = "reading-now") {
            Column(
                modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OrganicKicker(text = stringResource(Res.string.friend_reading_now), color = OrganicColors.neutral600)
                val title = uiState.currentBookTitle
                if (title == null) {
                    Text(
                        text = stringResource(Res.string.friends_no_book_open),
                        fontFamily = organicBodyFontFamily(),
                        fontSize = 13.sp,
                        color = OrganicColors.neutral700
                    )
                } else {
                    CurrentBookCard(
                        title = title,
                        author = uiState.currentBookAuthor,
                        coverUrl = uiState.currentBookCoverUrl,
                        progressPercent = uiState.currentBookProgressPercent,
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentBookCard(title: String, author: String?, coverUrl: String?, progressPercent: Int?) {
    OrganicCard(modifier = Modifier.fillMaxWidth(), elevated = true) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OrganicBookCover(
                title = title,
                coverUrl = coverUrl,
                width = 46.dp,
                height = 68.dp,
                cornerRadius = 9.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    fontFamily = organicBodyFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = OrganicColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                author?.let {
                    Text(
                        text = it,
                        fontFamily = organicBodyFontFamily(),
                        fontSize = 12.sp,
                        color = OrganicColors.neutral700,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (progressPercent != null) {
                    OrganicProgressBar(
                        progress = progressPercent / 100f,
                        modifier = Modifier.fillMaxWidth(0.6f),
                    )
                }
            }
            if (progressPercent != null) {
                Text(
                    text = "$progressPercent%",
                    fontFamily = organicBodyFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = OrganicColors.accent700
                )
            }
        }
    }
}

/** The sage wash: back, identity, and Message — once there is a friend to message. */
@Composable
private fun FriendHeader(uiState: FriendDetailUiState, onEvent: (FriendDetailEvent) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 34.dp, bottomEnd = 34.dp))
            .background(OrganicColors.accent2_200)
            .statusBarsPadding()
            .padding(horizontal = ORGANIC_GUTTER, vertical = 12.dp)
            .padding(bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OrganicCircleIconButton(
            icon = OrganicIcons.ChevronLeft,
            onClick = { onEvent(FriendDetailEvent.BackClicked) },
            contentDescription = stringResource(Res.string.nav_back),
            size = 38.dp,
            iconSize = 18.dp,
            background = OrganicColors.bg,
            tint = OrganicColors.accent2_900,
        )
        if (!uiState.isLoaded) return@Column

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OrganicAvatar(
                name = uiState.avatarInitial,
                size = 76.dp,
                background = OrganicColors.accent2_700,
                textColor = Color.White,
                fontSize = 32.sp,
                photo = uiState.avatarUrl,
            )
            Text(
                text = uiState.name,
                fontFamily = organicHeadingFontFamily(),
                fontWeight = FontWeight.Normal,
                fontSize = 26.sp,
                lineHeight = 27.3.sp,
                color = OrganicColors.accent2_900
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(RoundedCornerShape(OrganicShape.pill))
                .background(OrganicColors.accent)
                .clickable(role = Role.Button) { onEvent(FriendDetailEvent.MessageClicked) },
            horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = OrganicIcons.Chat,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = stringResource(Res.string.friend_message),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = Color.White
            )
        }
    }
}

@Preview
@Composable
private fun FriendScreenPreview() {
    FriendScreen()
}
