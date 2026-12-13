package io.github.aedev.flow.player.quality

import io.github.aedev.flow.player.config.PlayerConfig
import io.github.aedev.flow.player.stream.VideoCodecUtils
import io.github.aedev.flow.player.stream.model.VideoStream

/**
 * Auto's rules for picking a stream by bandwidth, judged on each stream's own bitrate. Media3's
 * adaptive selection uses the same budget ([PlayerConfig.AUTO_BANDWIDTH_FRACTION] of the estimate),
 * so a ladder source and a single-stream source start at the same quality.
 */
internal object AutoQualityPolicy {
    /**
     * The tallest quality whose stream fits the budget, in the best-ranked codec at that height.
     *
     * [judgeByTallestEncoding] measures each height by its dearest encoding rather than by the one that
     * will play, so a cheaper codec cannot make a height look affordable that the bandwidth would not
     * have carried before.
     */
    fun initialPick(
        streams: List<VideoStream>,
        estimateBps: Long,
        preferredCodec: String?,
        judgeByTallestEncoding: Boolean = false,
    ): VideoStream? {
        if (streams.isEmpty()) return null
        val budget = (estimateBps * PlayerConfig.AUTO_BANDWIDTH_FRACTION).toLong()
        val cost = heightCost(streams, judgeByTallestEncoding)
        val fitting = streams.filter { (cost[height(it)] ?: it.bitrate.toLong()) in 1..budget }
        val height = (fitting.ifEmpty { null }?.maxOf(::height)) ?: streams.minOf(::height)
        return streams
            .filter { height(it) == height }
            .minWithOrNull(
                compareBy<VideoStream> { VideoCodecUtils.codecRankWithPreference(it, preferredCodec) }
                    .thenBy { if (it.bitrate <= budget) 0 else 1 }
                    .thenByDescending { it.bitrate },
            )
    }

    /** One quality up, when the estimate covers its bitrate with [PlayerConfig.QUALITY_UPGRADE_THRESHOLD] to spare. */
    fun stepUp(
        current: VideoStream,
        streams: List<VideoStream>,
        estimateBps: Long,
        preferredCodec: String?,
        judgeByTallestEncoding: Boolean = false,
    ): VideoStream? {
        val next = neighbour(current, streams, preferredCodec) { height(it) > height(current) } ?: return null
        val cost = heightCost(streams, judgeByTallestEncoding)[height(next)] ?: next.bitrate.toLong()
        val required = cost * PlayerConfig.QUALITY_UPGRADE_THRESHOLD
        return next.takeIf { cost == 0L || estimateBps > required }
    }

    /** One quality down, when the estimate has fallen below [PlayerConfig.QUALITY_DOWNGRADE_THRESHOLD] of the current bitrate. */
    fun stepDownForBandwidth(
        current: VideoStream,
        streams: List<VideoStream>,
        estimateBps: Long,
        preferredCodec: String?,
    ): VideoStream? {
        if (current.bitrate <= 0) return null
        if (estimateBps >= current.bitrate * PlayerConfig.QUALITY_DOWNGRADE_THRESHOLD) return null
        return stepDown(current, streams, preferredCodec)
    }

    fun stepDown(
        current: VideoStream,
        streams: List<VideoStream>,
        preferredCodec: String?,
    ): VideoStream? = neighbour(current, streams, preferredCodec, nearestFirst = false) { height(it) < height(current) }

    private fun neighbour(
        current: VideoStream,
        streams: List<VideoStream>,
        preferredCodec: String?,
        nearestFirst: Boolean = true,
        side: (VideoStream) -> Boolean,
    ): VideoStream? {
        val candidates = streams.filter(side).ifEmpty { return null }
        val height = if (nearestFirst) candidates.minOf(::height) else candidates.maxOf(::height)
        val codec = VideoCodecUtils.codecKeyFromStream(current)
        return candidates
            .filter { height(it) == height }
            .minWithOrNull(
                compareBy<VideoStream> { if (VideoCodecUtils.codecKeyFromStream(it) == codec) 0 else 1 }
                    .thenBy { VideoCodecUtils.codecRankWithPreference(it, preferredCodec) }
                    .thenByDescending { it.bitrate },
            )
    }

    /**
     * What each height costs: empty when the height is judged by the stream that will play, else the
     * dearest encoding of that height.
     */
    private fun heightCost(
        streams: List<VideoStream>,
        tallest: Boolean,
    ): Map<Int, Long> =
        if (tallest) {
            streams.groupBy(::height).mapValues { (_, same) -> same.maxOf { it.bitrate.toLong() } }
        } else {
            emptyMap()
        }

    private fun height(stream: VideoStream): Int = VideoCodecUtils.normalizeQualityHeight(VideoCodecUtils.qualityHeightFromStream(stream))
}
