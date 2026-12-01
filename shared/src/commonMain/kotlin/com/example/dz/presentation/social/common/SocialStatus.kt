package com.example.dz.presentation.social.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.designsystem.components.organic.OrganicSecondaryButton
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.organicBodyFontFamily
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.social_loading_slow_hint
import dz.shared.generated.resources.social_try_again
import org.jetbrains.compose.resources.stringResource

/**
 * The first load on every social screen. dz-server sleeps when nobody is using it and can take
 * up to a minute to answer the first call after, so the card says so — a spinner on its own for
 * a minute reads as broken.
 */
@Composable
fun SocialLoadingCard(title: String, modifier: Modifier = Modifier) {
    OrganicCard(
        modifier = modifier.fillMaxWidth(),
        background = OrganicColors.neutral100,
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = OrganicColors.accent,
                trackColor = OrganicColors.neutral200,
                strokeWidth = 2.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 14.sp,
                    color = OrganicColors.text
                )
                Text(
                    text = stringResource(Res.string.social_loading_slow_hint),
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 12.sp,
                    lineHeight = 16.8.sp,
                    color = OrganicColors.neutral700
                )
            }
        }
    }
}

/** A load that failed, in Browse's error card, with the one thing the reader can do about it. */
@Composable
fun SocialErrorCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    OrganicCard(
        modifier = modifier.fillMaxWidth(),
        background = OrganicColors.neutral100,
        contentPadding = PaddingValues(18.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = message,
                fontFamily = organicBodyFontFamily(),
                fontSize = 13.sp,
                lineHeight = 19.5.sp,
                color = OrganicColors.neutral700
            )
            OrganicSecondaryButton(
                text = stringResource(Res.string.social_try_again),
                onClick = onRetry,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
