package com.music.bitchord

import com.music.bitchord.playback.SmartBuffering
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The smart-buffering choice is the whole feature: the wrong profile either
 * wastes a metered listener's data or starves a fast one. Pin the boundaries.
 */
class SmartBufferingTest {

    @Test
    fun `a metered link is constrained however fast it measures`() {
        assertSame(SmartBuffering.CONSTRAINED, SmartBuffering.profileFor(50_000_000L, metered = true))
        assertSame(SmartBuffering.CONSTRAINED, SmartBuffering.profileFor(0L, metered = true))
    }

    @Test
    fun `a slow unmetered link is constrained`() {
        assertSame(SmartBuffering.CONSTRAINED, SmartBuffering.profileFor(800_000L, metered = false))
        assertSame(
            SmartBuffering.CONSTRAINED,
            SmartBuffering.profileFor(SmartBuffering.SLOW_ESTIMATE_BPS - 1, metered = false),
        )
    }

    @Test
    fun `no measurement yet earns the standard profile`() {
        assertSame(SmartBuffering.STANDARD, SmartBuffering.profileFor(0L, metered = false))
        assertSame(SmartBuffering.STANDARD, SmartBuffering.profileFor(-1L, metered = false))
    }

    @Test
    fun `a middling unmetered link is standard, a fast one generous`() {
        assertSame(
            SmartBuffering.STANDARD,
            SmartBuffering.profileFor(SmartBuffering.SLOW_ESTIMATE_BPS, metered = false),
        )
        assertSame(
            SmartBuffering.GENEROUS,
            SmartBuffering.profileFor(SmartBuffering.FAST_ESTIMATE_BPS, metered = false),
        )
    }

    @Test
    fun `the standard profile is the tuning the app shipped with`() {
        val p = SmartBuffering.STANDARD
        assertEquals(50_000, p.minBufferMs)
        assertEquals(15 * 60 * 1000, p.maxBufferMs)
        assertEquals(500, p.bufferForPlaybackMs)
        assertEquals(2_000, p.bufferForPlaybackAfterRebufferMs)
        assertEquals(8 * 1024 * 1024, p.targetBufferBytes)
    }

    @Test
    fun `ceilings rise with the profile and never pass the generous cap`() {
        assertTrue(SmartBuffering.CONSTRAINED.targetBufferBytes < SmartBuffering.STANDARD.targetBufferBytes)
        assertTrue(SmartBuffering.STANDARD.targetBufferBytes < SmartBuffering.GENEROUS.targetBufferBytes)
        assertTrue(SmartBuffering.GENEROUS.targetBufferBytes <= 24 * 1024 * 1024)
    }
}
