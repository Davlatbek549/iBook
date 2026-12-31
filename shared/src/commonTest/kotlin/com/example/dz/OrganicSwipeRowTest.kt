package com.example.dz

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.dz.designsystem.components.organic.SwipeOutcome
import com.example.dz.designsystem.components.organic.swipeOutcome
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * What letting go of a swiped row does. The drags are written as plain distances a thumb makes, not
 * in terms of the constants, so changing a constant until the gesture is out of reach fails here.
 */
class OrganicSwipeRowTest {

    private fun release(offset: Dp, velocity: Dp = 0.dp, canCommit: Boolean = true) =
        swipeOutcome(offset, velocity, canCommit)

    @Test
    fun `a comfortable drag right commits even when the finger stops before letting go`() {
        // No speed at all is also what a mouse on an emulator reports.
        assertEquals(SwipeOutcome.Commit, release(120.dp))
        assertEquals(SwipeOutcome.Commit, release(300.dp))
    }

    @Test
    fun `a short slow drag right snaps back`() {
        assertEquals(SwipeOutcome.Close, release(60.dp))
        assertEquals(SwipeOutcome.Close, release(90.dp, velocity = 150.dp))
    }

    @Test
    fun `a quick flick right commits without going the distance`() {
        assertEquals(SwipeOutcome.Commit, release(50.dp, velocity = 500.dp))
    }

    @Test
    fun `a twitch is not a flick however fast`() {
        assertEquals(SwipeOutcome.Close, release(15.dp, velocity = 2000.dp))
        assertEquals(SwipeOutcome.Close, release((-15).dp, velocity = (-2000).dp))
    }

    @Test
    fun `flicking back changes your mind`() {
        assertEquals(SwipeOutcome.Close, release(200.dp, velocity = (-500).dp))
        assertEquals(SwipeOutcome.Close, release((-200).dp, velocity = 500.dp))
    }

    @Test
    fun `both sides count at the same distance and speed`() {
        for (distance in 1..300) {
            for (velocity in listOf(-600, -200, 0, 200, 600)) {
                val right = release(distance.dp, velocity.dp)
                val left = release((-distance).dp, (-velocity).dp)
                assertEquals(right == SwipeOutcome.Commit, left == SwipeOutcome.OpenTray, "$distance dp at $velocity")
            }
        }
    }

    @Test
    fun `left only ever opens the tray`() {
        assertEquals(SwipeOutcome.OpenTray, release((-120).dp))
        assertEquals(SwipeOutcome.OpenTray, release((-300).dp, velocity = (-3000).dp))
    }

    @Test
    fun `right does nothing on a row with no right action`() {
        assertEquals(SwipeOutcome.Close, release(300.dp, velocity = 3000.dp, canCommit = false))
    }
}
