package io.github.aedev.flow.player.cast

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * On 25 Dec the Cast session opened, the TV stayed on the Cast logo and nothing played: the Default
 * Media Receiver on a cheap TV was handed the HLS playlist first, whose audio sits in a separate
 * rendition. The plain MP4 is offered first now, with the playlist kept as the fallback.
 */
class CastSourceOrderTest {
    private val mp4 = CastSource("http://192.168.1.5:8080/cast/movie.mp4", "video/mp4")
    private val hls = CastSource("http://192.168.1.5:8080/cast/movie.m3u8", "application/vnd.apple.mpegurl")

    @Test
    fun `the plain mp4 is offered first`() {
        assertThat(orderCastSources(muxed = mp4, hls = listOf(hls))).containsExactly(mp4, hls).inOrder()
    }

    @Test
    fun `the playlist is still offered when there is no mp4`() {
        assertThat(orderCastSources(muxed = null, hls = listOf(hls))).containsExactly(hls)
    }

    @Test
    fun `the mp4 is still offered when there is no playlist`() {
        assertThat(orderCastSources(muxed = mp4, hls = emptyList())).containsExactly(mp4)
    }

    @Test
    fun `a source is not offered twice`() {
        assertThat(orderCastSources(muxed = mp4, hls = listOf(mp4, hls))).containsExactly(mp4, hls).inOrder()
    }
}
