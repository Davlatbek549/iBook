package com.example.dz

import com.example.dz.presentation.common.shortAge
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RelativeTimeTest {

    private val now = 1_800_000_000_000L
    private fun ago(minutes: Long) = now - minutes * 60_000

    @Test
    fun `each step rounds down to the unit the handoff uses`() {
        assertEquals("5m", shortAge(ago(5), now))
        assertEquals("59m", shortAge(ago(59), now))
        assertEquals("2h", shortAge(ago(2 * 60 + 59), now))
        assertEquals("1d", shortAge(ago(24 * 60), now))
        assertEquals("6d", shortAge(ago(7 * 24 * 60 - 1), now))
        assertEquals("3w", shortAge(ago(21 * 24 * 60), now))
        assertEquals("4mo", shortAge(ago(125L * 24 * 60), now))
        assertEquals("2y", shortAge(ago(800L * 24 * 60), now))
    }

    @Test
    fun `under a minute, or a clock running ahead, has no age`() {
        assertNull(shortAge(now - 30_000, now))
        assertNull(shortAge(now + 120_000, now))
    }
}
