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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.organicBodyFontFamily
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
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

/**
 * How far the row has to move, either way, for letting go to count: right commits, left opens the
 * tray. One distance for both so the two sides feel like one gesture, and a distance rather than a
 * share of the width because a thumb reaches no further on a wider screen.
 */
internal val SWIPE_DISTANCE = 110.dp

/** A flick at least this fast, per second, counts without going the whole [SWIPE_DISTANCE]. */
internal val FLICK_VELOCITY = 300.dp

/** But not before the row has visibly moved, so a jittery tap or scroll is never a flick. */
internal val FLICK_MIN_DISTANCE = 32.dp

/** Past the open tray, the row still gives a little under the finger, at this rate. */
private const val OVERDRAG_RESISTANCE = 0.25f

/** Where a row goes when the finger lifts. */
internal enum class SwipeOutcome { Close, OpenTray, Commit }

/**
 * What letting go does, from how far the row has moved and how fast it is going per second. Both
 * are negative to the left and positive to the right. A flick back the other way always closes.
 */
internal fun swipeOutcome(offset: Dp, velocity: Dp, canCommit: Boolean): SwipeOutcome {
    val toTheRight = offset > 0.dp
    if (toTheRight && !canCommit) return SwipeOutcome.Close
    val distance = if (toTheRight) offset else -offset
    val outward = if (toTheRight) velocity else -velocity
    val counts = when {
        outward <= -FLICK_VELOCITY -> false
        distance >= SWIPE_DISTANCE -> true
        else -> outward >= FLICK_VELOCITY && distance >= FLICK_MIN_DISTANCE
    }
    return when {
        !counts -> SwipeOutcome.Close
        toTheRight -> SwipeOutcome.Commit
        else -> SwipeOutcome.OpenTray
    }
}

/**
 * A list row that slides sideways under the finger, the way a messaging app's chat rows do.
 *
 * Swiping left reveals [actions] behind the row's trailing edge, and past [SWIPE_DISTANCE] the tray
 * stays open for the reader to tap an action. A left swipe never does anything on its own, however
 * far it goes: the destructive action sits on that side.
 *
 * Swiping right, when [rightSwipe] is given, commits that action past the same distance. As the row
 * reaches it the action's colour fills in and the phone ticks, so the reader knows letting go will
 * count. Either way a quick flick counts sooner, and anything less snaps back (see [swipeOutcome]).
 *
 * A drag that starts with the tray open only closes it, so closing hard never commits by accident.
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
    val swipeDistance = with(density) { SWIPE_DISTANCE.toPx() }
    val haptics = LocalHapticFeedback.current
    var rowWidth by remember { mutableIntStateOf(0) }

    // Negative is left, towards the actions; positive is right, towards [rightSwipe]. Always in
    // left-to-right terms: a right-to-left layout mirrors the gesture and the drawing together.
    val offset = remember { Animatable(0f) }
    val settleSpring = remember { spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow) }

    val pastCommit by remember(swipeDistance) {
        derivedStateOf { offset.value >= swipeDistance }
    }
    // The last step of the drag, which may still be on its way when the finger lifts.
    var lastStep by remember { mutableStateOf<Job?>(null) }
    var ticked by remember { mutableStateOf(false) }
    var closingTray by remember { mutableStateOf(false) }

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
        val canGoRight = currentRightSwipe != null && !closingTray
        val next = when {
            now + delta > 0f && !canGoRight -> 0f
            now + delta < -trayWidth -> now + delta * (if (now <= -trayWidth) OVERDRAG_RESISTANCE else 1f)
            else -> now + delta
        }
        // Here rather than on [pastCommit], which a flick also passes on its way out after the
        // finger has gone. Crossing back only gets it ready to tick on the next way over.
        val past = next >= swipeDistance
        if (past && !ticked) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        ticked = past
        lastStep = scope.launch { offset.snapTo(next.coerceIn(-trayWidth * 1.35f, rowWidth.toFloat())) }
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
                    onDragStarted = {
                        ticked = false
                        closingTray = offset.value <= -swipeDistance
                    },
                    onDragStopped = { velocity ->
                        // A guess at a rare bug: rows seen stuck where they were let go, one with its
                        // commit lost. A last step landing after the animation below has begun
                        // would do that, by cancelling it. Never reproduced; see PR #52.
                        lastStep?.join()
                        val commit = currentRightSwipe
                        val outcome = with(density) {
                            swipeOutcome(
                                offset = offset.value.toDp(),
                                velocity = (if (rtl) -velocity else velocity).toDp(),
                                canCommit = commit != null,
                            )
                        }
                        when (outcome) {
                            SwipeOutcome.Commit -> {
                                offset.animateTo(rowWidth.toFloat(), tween(durationMillis = 140))
                                commit?.onClick()
                                offset.snapTo(0f)
                                currentOnOpenChange(false)
                            }
                            SwipeOutcome.OpenTray -> {
                                offset.animateTo(-trayWidth, settleSpring)
                                currentOnOpenChange(true)
                            }
                            SwipeOutcome.Close -> {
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
