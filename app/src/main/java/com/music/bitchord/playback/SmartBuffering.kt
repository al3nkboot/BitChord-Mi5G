package com.music.bitchord.playback

/**
 * Smart buffering: the load-control numbers, chosen from the network the
 * listener is actually on instead of one fixed tuning for every network.
 *
 * The fixed tuning this replaces was generous on purpose — buffer far ahead
 * so a flaky connection never reaches the listener's ears. On a metered or
 * slow link that same generosity is the problem: it spends data on audio
 * that may never be played (the track gets skipped, the app gets closed)
 * and it competes with the very bytes needed next. On a fast unmetered link
 * the opposite holds: a bigger byte ceiling costs nothing and buys whole
 * tracks of read-ahead.
 *
 * Pure and free of Android types so the choice can be tested without a
 * device: [PlaybackService] reads the bandwidth meter's estimate and the
 * active network's metered flag and asks here. The back buffer is not part
 * of the profile — it shares the byte ceiling with read-ahead and widening
 * it starves loading, for reasons documented at the load control itself.
 *
 * The disk cache ceiling (512MB by default, in `AudioCache`) is untouched:
 * this governs how much the player holds in memory ahead of the playhead,
 * not how much it may keep on disk.
 */
object SmartBuffering {

    /** The numbers one profile hands to the load control. */
    data class Profile(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val bufferForPlaybackMs: Int,
        val bufferForPlaybackAfterRebufferMs: Int,
        val targetBufferBytes: Int,
    )

    /** Below this estimate a link is treated as slow, metered or not. */
    const val SLOW_ESTIMATE_BPS = 1_500_000L

    /** At or above this estimate an unmetered link earns the generous profile. */
    const val FAST_ESTIMATE_BPS = 8_000_000L

    /**
     * The profile for a link whose measured estimate is [bitrateEstimateBps]
     * (bits per second; a non-positive value means no measurement yet) and
     * whose metered state is [metered].
     *
     * No measurement yet earns the standard profile rather than the
     * constrained one: a fresh install's first play is the worst moment to
     * be stingy, and the estimate exists by the time the next player is
     * built — which, with crossfade, is one track later.
     */
    fun profileFor(bitrateEstimateBps: Long, metered: Boolean): Profile = when {
        metered || (bitrateEstimateBps > 0 && bitrateEstimateBps < SLOW_ESTIMATE_BPS) -> CONSTRAINED
        bitrateEstimateBps >= FAST_ESTIMATE_BPS -> GENEROUS
        else -> STANDARD
    }

    /** Metered or slow: two minutes ahead and a small ceiling — data is the budget. */
    val CONSTRAINED = Profile(
        minBufferMs = 20_000,
        maxBufferMs = 120_000,
        bufferForPlaybackMs = 1_000,
        bufferForPlaybackAfterRebufferMs = 4_000,
        targetBufferBytes = 3 * 1024 * 1024,
    )

    /** The tuning the app shipped with, kept whole as the middle profile. */
    val STANDARD = Profile(
        minBufferMs = 50_000,
        maxBufferMs = 15 * 60 * 1000,
        bufferForPlaybackMs = 500,
        bufferForPlaybackAfterRebufferMs = 2_000,
        targetBufferBytes = 8 * 1024 * 1024,
    )

    /** Fast and unmetered: triple the ceiling, so whole tracks sit ready. */
    val GENEROUS = Profile(
        minBufferMs = 50_000,
        maxBufferMs = 15 * 60 * 1000,
        bufferForPlaybackMs = 500,
        bufferForPlaybackAfterRebufferMs = 2_000,
        targetBufferBytes = 24 * 1024 * 1024,
    )
}
