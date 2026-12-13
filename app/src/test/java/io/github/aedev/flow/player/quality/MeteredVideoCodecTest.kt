package io.github.aedev.flow.player.quality

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.player.stream.VideoCodecUtils
import org.junit.Test

class MeteredVideoCodecTest {
    @Test
    fun `mobile data with a hardware VP9 decoder asks for VP9`() {
        assertThat(MeteredVideoCodec.preference("auto", metered = true, hardwareVp9 = true)).isEqualTo("vp9")
    }

    @Test
    fun `a blank preference counts as auto`() {
        assertThat(MeteredVideoCodec.preference(null, metered = true, hardwareVp9 = true)).isEqualTo("vp9")
        assertThat(MeteredVideoCodec.preference("", metered = true, hardwareVp9 = true)).isEqualTo("vp9")
    }

    @Test
    fun `Wi-Fi keeps the built-in order`() {
        assertThat(MeteredVideoCodec.preference("auto", metered = false, hardwareVp9 = true)).isEqualTo("auto")
    }

    @Test
    fun `a device without a hardware VP9 decoder keeps H264`() {
        assertThat(MeteredVideoCodec.preference("auto", metered = true, hardwareVp9 = false)).isEqualTo("auto")
    }

    @Test
    fun `a codec the viewer picked is never overridden`() {
        listOf("h264", "av1", "av1,vp9", "vp9").forEach { picked ->
            assertThat(MeteredVideoCodec.preference(picked, metered = true, hardwareVp9 = true)).isEqualTo(picked)
        }
    }

    @Test
    fun `VP9 outranks H264 at the same resolution once it is the preference`() {
        val vp9 = VideoCodecUtils.codecRankWithPreference("vp9", MeteredVideoCodec.VP9)
        val h264 = VideoCodecUtils.codecRankWithPreference("h264", MeteredVideoCodec.VP9)
        assertThat(vp9).isLessThan(h264)
    }

    @Test
    fun `a video with no VP9 stream still falls back to H264 first`() {
        val h264 = VideoCodecUtils.codecRankWithPreference("h264", MeteredVideoCodec.VP9)
        val av1 = VideoCodecUtils.codecRankWithPreference("av1", MeteredVideoCodec.VP9)
        val vp8 = VideoCodecUtils.codecRankWithPreference("vp8", MeteredVideoCodec.VP9)
        assertThat(h264).isLessThan(av1)
        assertThat(h264).isLessThan(vp8)
    }
}
