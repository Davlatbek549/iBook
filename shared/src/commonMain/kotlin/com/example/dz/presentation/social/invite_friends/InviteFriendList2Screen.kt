package com.example.dz.presentation.social.invite_friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.ORGANIC_TAB_BAR_CLEARANCE
import com.example.dz.designsystem.components.organic.OrganicAvatar
import com.example.dz.designsystem.components.organic.OrganicCircleIconButton
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.components.organic.OrganicScreen
import com.example.dz.designsystem.components.organic.OrganicScreenHeader
import com.example.dz.designsystem.components.organic.organicIdentityTint
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.designsystem.theme.organicHeadingFontFamily
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.invite_add
import dz.shared.generated.resources.invite_already_friends
import dz.shared.generated.resources.invite_already_on_dz
import dz.shared.generated.resources.invite_loading
import dz.shared.generated.resources.invite_no_suggestions
import dz.shared.generated.resources.invite_not_sent
import dz.shared.generated.resources.invite_requested
import dz.shared.generated.resources.invite_copied
import dz.shared.generated.resources.invite_copy
import dz.shared.generated.resources.invite_email
import dz.shared.generated.resources.invite_headline
import dz.shared.generated.resources.invite_share
import dz.shared.generated.resources.invite_subtext
import dz.shared.generated.resources.invite_title
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import com.example.dz.presentation.social.common.SocialErrorCard
import com.example.dz.presentation.social.common.SocialLoadingCard

/**
 * Invite Friends — referral link sharing, then the readers already on dz the reader could add.
 *
 * Geometry from `#scr-invite-friends`: 24dp gutter, dark olive referral card with a decorative
 * circle and an inset "Copy" pill, then Email/Share pills, then "Already on dz". "Copy" is wired to
 * the real clipboard; Email/Share have no platform share-sheet yet, so they dispatch ShareClicked
 * and currently no-op.
 *
 * "Already on dz" is dz-server's `/friends/suggested` — real accounts with no friendship or request
 * either way — and Add sends a real friend request. The frame's row subtitles ("From your
 * contacts", "Reads a lot of poetry") and its "Invite by text" section are not drawn: there is no
 * contacts permission, no contact matching and no SMS invite endpoint behind any of them.
 */
@Composable
fun InviteFriendList2Screen(
    uiState: InviteFriendsUiState = InviteFriendsUiState(),
    onEvent: (InviteFriendsEvent) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var justCopied by remember { mutableStateOf(false) }
    LaunchedEffect(justCopied) {
        if (justCopied) {
            delay(1500)
            justCopied = false
        }
    }

    OrganicScreen(modifier = modifier) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                top = 16.dp,
                bottom = ORGANIC_TAB_BAR_CLEARANCE
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            item(key = "header") {
                OrganicScreenHeader(
                    title = stringResource(Res.string.invite_title),
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    leading = {
                        OrganicCircleIconButton(
                            icon = OrganicIcons.ChevronLeft,
                            onClick = { onEvent(InviteFriendsEvent.BackClicked) },
                            contentDescription = "Back",
                            size = 38.dp
                        )
                    }
                )
            }

            // Referral Card
            item(key = "referral") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ORGANIC_GUTTER)
                        .clip(RoundedCornerShape(OrganicShape.radiusLg))
                        .background(OrganicColors.accent2_800)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 50.dp, y = (-60).dp)
                            .size(170.dp)
                            .clip(CircleShape)
                            .background(OrganicColors.accent2_700)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.invite_headline),
                            fontFamily = organicHeadingFontFamily(),
                            fontWeight = FontWeight.Normal,
                            fontSize = 24.sp,
                            lineHeight = 27.sp,
                            color = OrganicColors.bg
                        )
                        Text(
                            text = stringResource(Res.string.invite_subtext),
                            fontFamily = organicBodyFontFamily(),
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = OrganicColors.accent2_200
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(OrganicShape.pill))
                                .background(OrganicColors.bg)
                                .padding(start = 18.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.referralLink,
                                modifier = Modifier.weight(1f),
                                fontFamily = organicBodyFontFamily(),
                                fontSize = 13.sp,
                                color = OrganicColors.neutral800
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(OrganicShape.pill))
                                    .background(OrganicColors.accent)
                                    .clickable(role = Role.Button) {
                                        clipboard.setText(AnnotatedString(uiState.referralLink))
                                        justCopied = true
                                    }
                                    .padding(horizontal = 15.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (justCopied) Res.string.invite_copied else Res.string.invite_copy
                                    ),
                                    fontFamily = organicBodyFontFamily(),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }

            // Email / Share
            item(key = "share_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ORGANIC_GUTTER),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ShareOptionButton(
                        icon = OrganicIcons.Mail,
                        label = stringResource(Res.string.invite_email),
                        onClick = { onEvent(InviteFriendsEvent.ShareClicked) },
                        modifier = Modifier.weight(1f)
                    )
                    ShareOptionButton(
                        icon = OrganicIcons.Share,
                        label = stringResource(Res.string.invite_share),
                        onClick = { onEvent(InviteFriendsEvent.ShareClicked) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "on_dz_header") {
                OrganicKicker(
                    text = stringResource(Res.string.invite_already_on_dz),
                    color = OrganicColors.neutral600,
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER)
                )
            }

            val errorMessage = uiState.errorMessage
            when {
                uiState.isFirstLoad -> item(key = "loading") {
                    SocialLoadingCard(
                        title = stringResource(Res.string.invite_loading),
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
                uiState.showsError && errorMessage != null -> item(key = "error") {
                    SocialErrorCard(
                        message = errorMessage,
                        onRetry = { onEvent(InviteFriendsEvent.RetryClicked) },
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                    )
                }
                uiState.hasNoSuggestions -> item(key = "none") {
                    Text(
                        text = stringResource(Res.string.invite_no_suggestions),
                        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                        fontFamily = organicBodyFontFamily(),
                        fontSize = 13.sp,
                        lineHeight = 19.5.sp,
                        color = OrganicColors.neutral700
                    )
                }
            }

            itemsIndexed(items = uiState.suggestions, key = { _, reader -> reader.id }) { index, reader ->
                Column(modifier = Modifier.padding(horizontal = ORGANIC_GUTTER)) {
                    ReaderRow(
                        reader = reader,
                        onAdd = { onEvent(InviteFriendsEvent.AddClicked(reader.id)) }
                    )
                    if (index < uiState.suggestions.size - 1) {
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 8.dp),
                            thickness = 1.dp,
                            color = OrganicColors.neutral200
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareOptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(OrganicShape.pill))
            .background(OrganicColors.neutral200)
            .clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = OrganicColors.neutral800,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            fontFamily = organicBodyFontFamily(),
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = OrganicColors.neutral900
        )
    }
}

/**
 * One reader on dz. The pill is Add until it is pressed, then says where the request got to;
 * a request that did not go through says so under the name and offers Add again.
 */
@Composable
private fun ReaderRow(
    reader: SuggestedReaderUi,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        OrganicAvatar(
            name = reader.name,
            size = 44.dp,
            fontSize = 17.sp,
            background = organicIdentityTint(reader.id),
            textColor = Color.White,
            photo = reader.avatarUrl,
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = reader.name,
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = OrganicColors.text
            )
            if (reader.status == AddStatus.Failed) {
                Text(
                    text = stringResource(Res.string.invite_not_sent),
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 12.sp,
                    color = OrganicColors.accent700
                )
            }
        }

        val canAdd = reader.status == AddStatus.Idle || reader.status == AddStatus.Failed
        Box(
            modifier = Modifier
                .alpha(if (reader.status == AddStatus.Sending) 0.55f else 1f)
                .clip(RoundedCornerShape(OrganicShape.pill))
                .background(if (canAdd || reader.status == AddStatus.Sending) OrganicColors.accent else OrganicColors.neutral200)
                .then(if (canAdd) Modifier.clickable(role = Role.Button, onClick = onAdd) else Modifier)
                .padding(horizontal = 16.dp, vertical = 9.dp)
        ) {
            Text(
                text = stringResource(
                    when (reader.status) {
                        AddStatus.Requested -> Res.string.invite_requested
                        AddStatus.Friends -> Res.string.invite_already_friends
                        else -> Res.string.invite_add
                    }
                ),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = if (canAdd || reader.status == AddStatus.Sending) Color.White else OrganicColors.neutral700
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 375, heightDp = 900)
@Composable
private fun InviteFriendList2ScreenPreview() {
    InviteFriendList2Screen()
}
