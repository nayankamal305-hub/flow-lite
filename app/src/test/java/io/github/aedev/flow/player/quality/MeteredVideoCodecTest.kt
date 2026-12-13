package io.github.aedev.flow.player.quality

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.player.quality.LadderTestStreams.h264
import io.github.aedev.flow.player.quality.LadderTestStreams.vp9
import io.github.aedev.flow.player.stream.VideoCodecUtils
import io.github.aedev.flow.player.stream.model.VideoStream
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

    private val mixed =
        listOf(
            h264(360, 315_000),
            vp9(360, 226_000),
            h264(480, 530_000),
            vp9(480, 352_000),
            h264(720, 994_000),
            vp9(720, 664_000),
        )

    private fun height(stream: VideoStream?) = stream?.let(VideoCodecUtils::qualityHeightFromStream)

    @Test
    fun `without the guard the cheaper encoding lets Auto climb a height`() {
        // A 700 kbit/s budget carries VP9 720p but never H.264 720p.
        val pick = AutoQualityPolicy.initialPick(mixed, 1_000_000L, MeteredVideoCodec.VP9)

        assertThat(height(pick)).isEqualTo(720)
    }

    @Test
    fun `the guard keeps Auto at the height H264 would have carried and plays it in VP9`() {
        val pick = AutoQualityPolicy.initialPick(mixed, 1_000_000L, MeteredVideoCodec.VP9, judgeByTallestEncoding = true)

        assertThat(height(pick)).isEqualTo(480)
        assertThat(VideoCodecUtils.codecKeyFromStream(pick!!)).isEqualTo("vp9")
    }

    @Test
    fun `the guard holds a step up until H264 would have paid for it`() {
        val current = mixed.first { height(it) == 480 && VideoCodecUtils.codecKeyFromStream(it) == "vp9" }

        assertThat(AutoQualityPolicy.stepUp(current, mixed, 900_000L, MeteredVideoCodec.VP9)).isNotNull()
        assertThat(AutoQualityPolicy.stepUp(current, mixed, 900_000L, MeteredVideoCodec.VP9, judgeByTallestEncoding = true)).isNull()
    }

    @Test
    fun `a preloaded ladder stops at the height Auto would have carried`() {
        val preloadLadder = listOf(vp9(360, 226_000), vp9(480, 352_000), vp9(720, 664_000), vp9(1080, 1_158_000))
        val top = AutoQualityPolicy.initialPick(mixed, 1_000_000L, MeteredVideoCodec.VP9, judgeByTallestEncoding = true)

        val capped = AdaptiveLadder.capAt(preloadLadder, VideoCodecUtils.qualityHeightFromStream(top!!))

        assertThat(capped.map(::height)).containsExactly(360, 480)
    }

    @Test
    fun `a reel's ladder is capped at the height its own setting picked`() {
        val reelLadder = listOf(vp9(480, 352_000), vp9(720, 664_000), vp9(1080, 1_158_000))

        val capped = AdaptiveLadder.capAt(reelLadder, 480)

        assertThat(capped.map(::height)).containsExactly(480)
    }
}
