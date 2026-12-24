package io.github.aedev.flow.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The cast picker read the player's duration from a worker thread and crashed the app with "Player
 * is accessed on the wrong thread" (nightly.40). The cache is what a worker gets instead.
 */
class PlayerDurationCacheTest {
    @Test
    fun `nothing is cached before the player reports a duration`() {
        assertThat(PlayerDurationCache().cached).isEqualTo(0L)
    }

    @Test
    fun `a duration read on the player thread is kept for other threads`() {
        val cache = PlayerDurationCache()
        cache.record(93_000L)
        assertThat(cache.cached).isEqualTo(93_000L)
    }

    @Test
    fun `an unknown duration keeps the last real one`() {
        val cache = PlayerDurationCache()
        cache.record(120_000L)
        // C.TIME_UNSET while a stream has not loaded yet.
        cache.record(-9_223_372_036_854_775_807L)
        assertThat(cache.cached).isEqualTo(120_000L)
    }

    @Test
    fun `a later duration replaces the earlier one`() {
        val cache = PlayerDurationCache()
        cache.record(120_000L)
        cache.record(60_000L)
        assertThat(cache.cached).isEqualTo(60_000L)
    }
}
