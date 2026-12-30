package com.example.dz.designsystem.components.organic

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.organicBodyFontFamily
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** One action behind an [OrganicSwipeRow]: a white icon over a short label, on its own colour. */
data class OrganicSwipeAction(
    val label: String,
    val icon: ImageVector,
    val background: Color,
    val onClick: () -> Unit,
)

/** How wide each action behind the row is. Three of them leave most of the row in view. */
private val ACTION_WIDTH = 74.dp

/** A flick faster than this settles the way it was going, however far the row had moved. */
private val FLING_VELOCITY = 900.dp

/** How far right the row has to go, as a share of its width, for the right swipe to commit. */
private const val COMMIT_FRACTION = 0.5f

/** Past the open tray, the row still gives a little under the finger, at this rate. */
private const val OVERDRAG_RESISTANCE = 0.25f

/**
 * A list row that slides sideways under the finger, the way a messaging app's chat rows do.
 *
 * Swiping left reveals [actions] behind the row's trailing edge. A short swipe snaps back; one past
 * halfway the tray stays open for the reader to tap an action. A left swipe never does anything
 * on its own, however far it goes: the destructive action sits on that side.
 *
 * Swiping right, when [rightSwipe] is given, commits that action once the row has gone past
 * [COMMIT_FRACTION] of its width. Its colour fills in as it reaches that point, so the reader can
 * see when letting go will count; anything shorter snaps back.
 *
 * [isOpen] belongs to the caller, so that a list can keep only one row open at a time: opening this
 * row calls [onOpenChange] with true, and setting [isOpen] false from outside closes it again.
 * Tapping an action closes the row as well.
 *
 * Screen readers get [actions] as custom actions on the row, since swiping is not available to them.
 */
@Composable
fun OrganicSwipeRow(
    actions: List<OrganicSwipeAction>,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    rightSwipe: OrganicSwipeAction? = null,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val scope = rememberCoroutineScope()
    val currentOnOpenChange by rememberUpdatedState(onOpenChange)
    val currentRightSwipe by rememberUpdatedState(rightSwipe)

    val trayWidth = with(density) { ACTION_WIDTH.toPx() } * actions.size
    val flingVelocity = with(density) { FLING_VELOCITY.toPx() }
    var rowWidth by remember { mutableIntStateOf(0) }

    // Negative is left, towards the actions; positive is right, towards [rightSwipe]. Always in
    // left-to-right terms: a right-to-left layout mirrors the gesture and the drawing together.
    val offset = remember { Animatable(0f) }
    val settleSpring = remember { spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow) }

    val pastCommit by remember {
        derivedStateOf { rowWidth > 0 && offset.value > rowWidth * COMMIT_FRACTION }
    }

    LaunchedEffect(isOpen, trayWidth) {
        val target = if (isOpen) -trayWidth else 0f
        if (offset.value != target && !offset.isRunning) offset.animateTo(target, settleSpring)
    }

    fun close() {
        currentOnOpenChange(false)
        scope.launch { offset.animateTo(0f, settleSpring) }
    }

    val dragState = rememberDraggableState { delta ->
        val now = offset.value
        val canGoRight = currentRightSwipe != null
        val next = when {
            now + delta > 0f && !canGoRight -> 0f
            now + delta < -trayWidth -> now + delta * (if (now <= -trayWidth) OVERDRAG_RESISTANCE else 1f)
            else -> now + delta
        }
        scope.launch { offset.snapTo(next.coerceIn(-trayWidth * 1.35f, rowWidth.toFloat())) }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { rowWidth = it.width },
    ) {
        // Behind the row: the right swipe's colour on the leading side, the tray on the trailing.
        Box(Modifier.matchParentSize()) {
            if (rightSwipe != null) {
                val fill by animateColorAsState(
                    targetValue = if (pastCommit) rightSwipe.background else OrganicColors.neutral300,
                    animationSpec = tween(durationMillis = 120),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = if (offset.value > 0f) 1f else 0f }
                        .background(fill)
                        .padding(start = 26.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    SwipeActionFace(rightSwipe.icon, rightSwipe.label)
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .graphicsLayer { alpha = if (offset.value < 0f) 1f else 0f },
            ) {
                actions.forEach { action ->
                    Box(
                        modifier = Modifier
                            .width(ACTION_WIDTH)
                            .fillMaxHeight()
                            .background(action.background)
                            .clickable(role = Role.Button) {
                                close()
                                action.onClick()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        SwipeActionFace(action.icon, action.label)
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(((if (rtl) -1 else 1) * offset.value).roundToInt(), 0) }
                .background(OrganicColors.bg)
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    reverseDirection = rtl,
                    onDragStopped = { velocity ->
                        val v = if (rtl) -velocity else velocity
                        val now = offset.value
                        val commit = currentRightSwipe
                        when {
                            now > 0f && commit != null && (pastCommit || (v > flingVelocity && now > rowWidth * 0.25f)) -> {
                                offset.animateTo(rowWidth.toFloat(), tween(durationMillis = 140))
                                commit.onClick()
                                offset.snapTo(0f)
                                currentOnOpenChange(false)
                            }
                            now >= 0f -> {
                                offset.animateTo(0f, settleSpring)
                                currentOnOpenChange(false)
                            }
                            v < -flingVelocity || (abs(v) < flingVelocity && now < -trayWidth / 2f) -> {
                                offset.animateTo(-trayWidth, settleSpring)
                                currentOnOpenChange(true)
                            }
                            else -> {
                                offset.animateTo(0f, settleSpring)
                                currentOnOpenChange(false)
                            }
                        }
                    },
                )
                .semantics {
                    customActions = actions.map { action ->
                        CustomAccessibilityAction(action.label) { action.onClick(); true }
                    }
                },
        ) {
            content()
        }
    }
}

@Composable
private fun SwipeActionFace(icon: ImageVector, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            fontFamily = organicBodyFontFamily(),
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = Color.White,
        )
    }
}
