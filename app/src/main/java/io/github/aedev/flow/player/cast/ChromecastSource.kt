package io.github.aedev.flow.player.cast

import android.util.Log
import io.github.aedev.flow.player.dlna.CastNetwork
import io.github.aedev.flow.player.dlna.CastStreamVariant
import io.github.aedev.flow.player.dlna.CastXml
import io.github.aedev.flow.player.dlna.StreamProxyServer
import io.github.aedev.flow.player.dlna.castSegmentRanges
import io.github.aedev.flow.player.error.PlayerDiagnostics
import io.github.aedev.flow.player.stream.VideoCodecUtils
import io.github.aedev.flow.player.stream.model.AudioStream
import io.github.aedev.flow.player.stream.model.VideoStream

/**
 * Turns the streams the player already holds into URLs a Cast device can play, served by this
 * phone's [StreamProxyServer].
 *
 * YouTube's googlevideo URLs are bound to the phone that asked for them, so the Cast device cannot
 * fetch them itself. The proxy relays them, and its HLS playlist keeps video and audio together,
 * which is what the Default Media Receiver plays best. A pre-muxed stream is the last entry, for
 * devices that reject the playlist.
 */
internal object ChromecastSource {
    private const val TAG = "ChromecastSource"

    fun build(
        currentPlayerUrl: String?,
        videoOnlyStreams: List<VideoStream>,
        audioStreams: List<AudioStream>,
        muxedStreams: List<VideoStream>,
        durationSeconds: Long,
    ): List<CastSource> {
        val host = CastNetwork.advertisedHostFor(rendererIp = null, addresses = CastNetwork.localAddresses()) ?: return emptyList()
        val proxy = StreamProxyServer.getInstance()
        proxy.start()

        val hlsSources = mutableListOf<CastSource>()
        val video =
            videoOnlyStreams
                .filter { it.height > 0 && !(it.content ?: it.url).isNullOrEmpty() }
                .filter { VideoCodecUtils.codecKeyFromStream(it) == "h264" }
                .maxByOrNull { VideoCodecUtils.qualityHeightFromStream(it) }
        val audio =
            audioStreams
                .filter {
                    val mime = it.format?.mimeType ?: ""
                    mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac")
                }.maxByOrNull { it.bitrate }
        val audioStreamUrl = audio?.let { it.content ?: it.url }.orEmpty()

        if (video != null && audio != null && audioStreamUrl.isNotEmpty()) {
            val variant =
                CastStreamVariant(
                    url = video.content ?: video.url ?: "",
                    width = video.width.takeIf { it > 0 } ?: (video.height * 16 / 9),
                    height = video.height,
                    bitrate = video.bitrate.takeIf { it > 0 } ?: 2_500_000,
                    codec = video.codec?.takeIf { it.isNotBlank() } ?: "avc1.64001F",
                    segmentRanges = video.castSegmentRanges(),
                )
            val audioMime =
                audio.format?.mimeType?.let {
                    if (it.contains("mp4") || it.contains("m4a")) "audio/mp4" else it
                } ?: "audio/mp4"
            val audioCodec = audio.codec?.takeIf { it.isNotBlank() } ?: "mp4a.40.2"
            val audioBitrate = audio.bitrate.takeIf { it > 0 } ?: 128_000
            val audioRanges = audio.castSegmentRanges()

            fun hls(ranges: Boolean): String? =
                runCatching {
                    proxy.registerHlsCast(
                        host = host,
                        videoVariants = listOf(if (ranges) variant else variant.copy(segmentRanges = null)),
                        audioUrl = audioStreamUrl,
                        audioMime = audioMime,
                        audioBitrate = audioBitrate,
                        audioCodec = audioCodec,
                        audioSegmentRanges = if (ranges) audioRanges else null,
                        durationSeconds = durationSeconds,
                    )
                }.onFailure { Log.w(TAG, "HLS cast registration failed: ${it.message}") }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }

            // Byte-range segments start playing in seconds; a whole-file playlist suits receivers
            // that can't seek inside a segment.
            if (audioRanges != null && variant.segmentRanges != null) {
                hls(true)?.let { hlsSources += CastSource(it, "application/vnd.apple.mpegurl") }
            }
            hls(false)?.let { hlsSources += CastSource(it, "application/vnd.apple.mpegurl") }
        }

        val muxed = muxedStreams.filter { it.height > 0 }.maxByOrNull { VideoCodecUtils.qualityHeightFromStream(it) }
        val muxedUrl =
            (muxed?.let { it.content ?: it.url } ?: currentPlayerUrl)
                ?.takeIf { it.isNotEmpty() && !it.startsWith("local://") }
        val muxedSource =
            muxedUrl?.let { url ->
                val type = CastXml.guessContentType(url, "video/mp4")
                runCatching { proxy.registerStream(url, host, type) }
                    .getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { CastSource(it, type) }
            }

        val ordered = orderCastSources(muxed = muxedSource, hls = hlsSources)
        // Also written to the diagnostics log, so the URL can be read off Settings > Diagnostics when
        // a receiver opens its session and then never starts playing.
        PlayerDiagnostics.logWarning(
            TAG,
            "Cast sources: " + ordered.joinToString(" | ") { "${it.contentType} ${it.url}" },
        )
        return ordered
    }
}

/**
 * The order a Cast device is offered our sources in.
 *
 * A cheap TV's Cast app is a thin Default Media Receiver: a plain progressive MP4 starts far more
 * reliably on it than an HLS playlist whose audio sits in a separate rendition. That playlist was
 * what it was handed first, and on 25 Dec the session opened, the TV stayed on the Cast logo and
 * nothing played. The MP4 goes first now and the playlist stays as the fallback for devices that
 * need it.
 */
internal fun orderCastSources(
    muxed: CastSource?,
    hls: List<CastSource>,
): List<CastSource> = (listOfNotNull(muxed) + hls).distinctBy { it.url }
