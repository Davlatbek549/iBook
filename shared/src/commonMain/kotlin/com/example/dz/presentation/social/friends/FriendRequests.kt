package com.example.dz.presentation.social.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.organic.OrganicAvatar
import com.example.dz.designsystem.components.organic.OrganicAvatarStack
import com.example.dz.designsystem.components.organic.OrganicBottomSheet
import com.example.dz.designsystem.components.organic.organicIdentityTint
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.presentation.common.shortAge
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.friends_request_accept
import dz.shared.generated.resources.friends_request_decline
import dz.shared.generated.resources.friends_request_sent_ago
import dz.shared.generated.resources.friends_request_sent_just_now
import dz.shared.generated.resources.friends_requests_count_one
import dz.shared.generated.resources.friends_requests_count_other
import dz.shared.generated.resources.friends_requests_review
import dz.shared.generated.resources.friends_requests_sheet_subtitle
import org.jetbrains.compose.resources.stringResource

/**
 * The handoff's "2 friend requests · Review" banner: the first two requesters' initials on the
 * sage pill, the count, and Review. Only drawn when a request is waiting — there is no "0 friend
 * requests".
 */
@Composable
internal fun FriendRequestsBanner(
    requests: List<FriendRequestUi>,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrganicShape.radiusLg))
            .background(OrganicColors.accent2_200)
            .clickable(role = Role.Button, onClick = onReview)
            .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrganicAvatarStack(
            names = requests.take(2).map { it.fromName },
            size = 34.dp,
            ringColor = OrganicColors.accent2_200,
            backgrounds = listOf(OrganicColors.accent, OrganicColors.neutral500),
        )
        Text(
            text = if (requests.size == 1) {
                stringResource(Res.string.friends_requests_count_one)
            } else {
                stringResource(Res.string.friends_requests_count_other, requests.size)
            },
            modifier = Modifier.weight(1f),
            fontFamily = organicBodyFontFamily(),
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = OrganicColors.text,
        )
        Box(
            modifier = Modifier
                .height(34.dp)
                .clip(RoundedCornerShape(OrganicShape.pill))
                .background(OrganicColors.neutral100)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.friends_requests_review),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = OrganicColors.text,
            )
        }
    }
}

/**
 * What Review opens. The handoff draws the banner but not this, so it is built from what is there:
 * the Organic sheet, the Friends row's avatar and name, and the Invite frame's Add/Invite pills as
 * Accept and Decline.
 */
@Composable
internal fun FriendRequestsSheet(
    requests: List<FriendRequestUi>,
    answeringIds: Set<String>,
    error: String?,
    now: Long,
    onAccept: (String) -> Unit,
    onDecline: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    OrganicBottomSheet(
        title = if (requests.size == 1) {
            stringResource(Res.string.friends_requests_count_one)
        } else {
            stringResource(Res.string.friends_requests_count_other, requests.size)
        },
        subtitle = stringResource(Res.string.friends_requests_sheet_subtitle),
        onDismiss = onDismiss,
    ) {
        if (error != null) {
            Text(
                text = error,
                fontFamily = organicBodyFontFamily(),
                fontSize = 13.sp,
                lineHeight = 19.5.sp,
                color = OrganicColors.accent700,
            )
        }
        requests.forEach { request ->
            RequestRow(
                request = request,
                sent = shortAge(request.sentAtMillis, now)
                    ?.let { stringResource(Res.string.friends_request_sent_ago, it) }
                    ?: stringResource(Res.string.friends_request_sent_just_now),
                answering = request.id in answeringIds,
                onAccept = { onAccept(request.id) },
                onDecline = { onDecline(request.id) },
            )
        }
    }
}

@Composable
private fun RequestRow(
    request: FriendRequestUi,
    sent: String,
    answering: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OrganicAvatar(
            name = request.fromName,
            size = 46.dp,
            background = organicIdentityTint(request.fromId),
            textColor = Color.White,
            fontSize = 18.sp,
            photo = request.fromAvatarUrl,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = request.fromName,
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = OrganicColors.text,
            )
            Text(
                text = sent,
                fontFamily = organicBodyFontFamily(),
                fontSize = 12.sp,
                color = OrganicColors.neutral700,
            )
        }
        RequestPill(
            text = stringResource(Res.string.friends_request_decline),
            background = OrganicColors.neutral200,
            textColor = OrganicColors.text,
            enabled = !answering,
            onClick = onDecline,
        )
        RequestPill(
            text = stringResource(Res.string.friends_request_accept),
            background = OrganicColors.accent,
            textColor = Color.White,
            enabled = !answering,
            onClick = onAccept,
        )
    }
}

/** The Invite frame's small "Add" / "Invite" pill. */
@Composable
internal fun RequestPill(
    text: String,
    background: Color,
    textColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(OrganicShape.pill))
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = organicBodyFontFamily(),
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = textColor,
        )
    }
}
