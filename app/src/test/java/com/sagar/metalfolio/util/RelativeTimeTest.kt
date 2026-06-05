package com.sagar.metalfolio.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** "Updated X ago" label for the dashboard price banner. */
class RelativeTimeTest {

    private val now = 1_780_000_000_000L

    private fun ago(millisAgo: Long) = RelativeTime.agoLabel(now, now - millisAgo)

    @Test
    fun `under a minute is just now`() {
        assertEquals("just now", ago(0))
        assertEquals("just now", ago(59_000))
    }

    @Test
    fun `minutes between 1 and 59`() {
        assertEquals("1m ago", ago(60_000))
        assertEquals("59m ago", ago(59 * 60_000L))
    }

    @Test
    fun `hours between 1 and 23`() {
        assertEquals("1h ago", ago(60 * 60_000L))
        assertEquals("23h ago", ago(23 * 60 * 60_000L))
    }

    @Test
    fun `days from 24h onward`() {
        assertEquals("1d ago", ago(24 * 60 * 60_000L))
        assertEquals("3d ago", ago(3 * 24 * 60 * 60_000L))
    }

    @Test
    fun `future timestamp from clock skew clamps to just now`() {
        assertEquals("just now", RelativeTime.agoLabel(now, now + 5_000))
    }
}
