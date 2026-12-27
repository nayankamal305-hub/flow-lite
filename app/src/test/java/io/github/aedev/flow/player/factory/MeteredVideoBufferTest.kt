package io.github.aedev.flow.player.factory

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.local.BufferDurations
import org.junit.Test

class MeteredVideoBufferTest {
    private val stockMinMs = 15_000
    private val stockMaxMs = 50_000
    private val stockTargetBytes = 10 * 1024 * 1024

    @Test
    fun `mobile data caps the stock window`() {
        assertThat(MeteredVideoBuffer.minBufferMs(stockMinMs, metered = true)).isEqualTo(MeteredVideoBuffer.MIN_BUFFER_MS)
        assertThat(MeteredVideoBuffer.maxBufferMs(stockMaxMs, metered = true)).isEqualTo(MeteredVideoBuffer.MAX_BUFFER_MS)
    }

    @Test
    fun `wifi keeps the window the viewer chose`() {
        assertThat(MeteredVideoBuffer.minBufferMs(stockMinMs, metered = false)).isEqualTo(stockMinMs)
        assertThat(MeteredVideoBuffer.maxBufferMs(stockMaxMs, metered = false)).isEqualTo(stockMaxMs)
        assertThat(MeteredVideoBuffer.targetBufferBytes(stockTargetBytes, metered = false)).isEqualTo(stockTargetBytes)
    }

    @Test
    fun `a window already smaller than the cap is left alone`() {
        assertThat(MeteredVideoBuffer.maxBufferMs(12_000, metered = true)).isEqualTo(12_000)
        assertThat(MeteredVideoBuffer.minBufferMs(6_000, metered = true)).isEqualTo(6_000)
    }

    @Test
    fun `a long custom window is capped on mobile data too`() {
        assertThat(MeteredVideoBuffer.maxBufferMs(180_000, metered = true)).isEqualTo(MeteredVideoBuffer.MAX_BUFFER_MS)
        assertThat(MeteredVideoBuffer.minBufferMs(45_000, metered = true)).isEqualTo(MeteredVideoBuffer.MIN_BUFFER_MS)
    }

    @Test
    fun `the byte target never grows`() {
        assertThat(MeteredVideoBuffer.targetBufferBytes(stockTargetBytes, metered = true))
            .isEqualTo(MeteredVideoBuffer.TARGET_BUFFER_BYTES)
        assertThat(MeteredVideoBuffer.targetBufferBytes(2 * 1024 * 1024, metered = true)).isEqualTo(2 * 1024 * 1024)
        assertThat(MeteredVideoBuffer.targetBufferBytes(128 * 1024 * 1024, metered = true))
            .isEqualTo(MeteredVideoBuffer.TARGET_BUFFER_BYTES)
    }

    @Test
    fun `a metered window is still one DefaultLoadControl accepts`() {
        val durations =
            BufferDurations.sanitize(
                minMs = MeteredVideoBuffer.minBufferMs(stockMinMs, metered = true),
                maxMs = MeteredVideoBuffer.maxBufferMs(stockMaxMs, metered = true),
                playbackMs = 500,
                rebufferMs = 1_500,
                maxSafeMinMs = 12_000,
                maxSafeMaxMs = 45_000,
            )

        assertThat(durations.minMs).isEqualTo(MeteredVideoBuffer.MIN_BUFFER_MS)
        assertThat(durations.maxMs).isEqualTo(MeteredVideoBuffer.MAX_BUFFER_MS)
        assertThat(durations.maxMs).isAtLeast(durations.minMs)
        assertThat(durations.minMs).isAtLeast(durations.playbackMs)
        assertThat(durations.minMs).isAtLeast(durations.rebufferMs)
    }

    @Test
    fun `the same window on wifi stays what the viewer saved`() {
        val durations =
            BufferDurations.sanitize(
                minMs = MeteredVideoBuffer.minBufferMs(stockMinMs, metered = false),
                maxMs = MeteredVideoBuffer.maxBufferMs(stockMaxMs, metered = false),
                playbackMs = 500,
                rebufferMs = 1_500,
                maxSafeMinMs = stockMinMs,
                maxSafeMaxMs = stockMaxMs,
            )

        assertThat(durations.minMs).isEqualTo(stockMinMs)
        assertThat(durations.maxMs).isEqualTo(stockMaxMs)
    }
}
