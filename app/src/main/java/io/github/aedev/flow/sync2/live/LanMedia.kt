package io.github.aedev.flow.sync2.live

import android.content.Context
import android.net.Uri
import android.util.Log
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.aedev.flow.data.video.VideoDownloadManager
import io.github.aedev.flow.data.video.storage.DownloadFiles
import io.github.aedev.flow.di.ApplicationScope
import io.github.aedev.flow.player.dlna.CastNetwork
import io.github.aedev.flow.player.dlna.StreamProxyServer
import io.github.aedev.flow.sync.transport.SyncForegroundService
import io.github.aedev.flow.sync2.lan.LanSync
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LanMedia"

/** The type of a video download that says nothing about its own type. */
private const val DEFAULT_VIDEO_TYPE = "video/mp4"

/** How often serving checks whether a TV is still fetching from this phone. */
private const val IDLE_CHECK_MS = 15_000L

/**
 * Serves a video this phone has downloaded to another device on the same network, so a TV plays the
 * file this phone holds instead of fetching the same video from the internet (spec/live.md, Playing
 * on another device).
 *
 * The file goes out through the same [StreamProxyServer] the cast paths use, at the downloaded
 * quality, with nothing re-fetched or transcoded. A video this phone has no finished download of, or
 * a device that isn't on one of this phone's networks, gets no address and keeps streaming as before.
 */
@Singleton
class LanMedia
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val downloads: VideoDownloadManager,
        private val lan: LanSync,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        /** Whether a foreground service is held so the proxy keeps serving with the screen off. */
        private val awake = AtomicBoolean(false)

        /**
         * The address [device] can fetch [videoId]'s downloaded file at, or null when this phone holds
         * no finished download of it or [device] is not on one of this phone's networks.
         */
        suspend fun urlFor(
            videoId: String,
            device: String,
        ): String? =
            withContext(Dispatchers.IO) {
                try {
                    serve(videoId, device)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Nothing to serve is the same answer as a failed attempt: the video streams.
                    Log.w(TAG, "Serving $videoId to $device failed: ${e.message}")
                    null
                }
            }

        private suspend fun serve(
            videoId: String,
            device: String,
        ): String? {
            val copy = downloads.findLocalCopy(videoId) ?: return null
            val peer = lan.hostOf(device) ?: return null
            // The device's own subnet, so a phone sharing its hotspot serves on the hotspot address
            // rather than on a Wi-Fi one the device behind it cannot dial.
            val host = CastNetwork.hostOnSubnetOf(peer, CastNetwork.localAddresses()) ?: return null
            val proxy = StreamProxyServer.getInstance()
            proxy.start()
            if (!proxy.awaitStarted()) return null
            val uri =
                if (DownloadFiles.isDocument(copy.filePath)) {
                    Uri.parse(copy.filePath)
                } else {
                    Uri.fromFile(File(copy.filePath))
                }
            val url = proxy.registerLocal(context.contentResolver, uri, host, contentTypeOf(uri))
            keepServing(proxy)
            Log.i(TAG, "Serving the downloaded $videoId (${copy.quality}) to $device at $url")
            return url
        }

        private fun contentTypeOf(uri: Uri): String {
            val declared = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            if (!declared.isNullOrEmpty()) return declared
            val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase().orEmpty()
            return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: DEFAULT_VIDEO_TYPE
        }

        /**
         * Holds a foreground service while a device may be fetching from the proxy, so a sleeping
         * screen or a backgrounded app does not end the TV's playback halfway.
         */
        private fun keepServing(proxy: StreamProxyServer) {
            if (!awake.compareAndSet(false, true)) return
            val token = runCatching { SyncForegroundService.start(context) }.getOrNull()
            if (token == null) {
                awake.set(false)
                return
            }
            scope.launch {
                while (proxy.lanServing()) delay(IDLE_CHECK_MS)
                runCatching { SyncForegroundService.stop(context, token) }
                awake.set(false)
            }
        }
    }
