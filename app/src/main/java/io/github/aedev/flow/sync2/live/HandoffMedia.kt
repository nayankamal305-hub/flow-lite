package io.github.aedev.flow.sync2.live

import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The address a handoff brought for a video the sender has downloaded, served from the sender's own
 * file over the local network (spec/live.md, Playing on another device).
 *
 * A `play` that carries one is played from it instead of the video being fetched from the internet,
 * once: a load that cannot use it is retried as a stream, as it would have been without it.
 */
@Singleton
class HandoffMedia
    @Inject
    constructor() {
        private val served = ConcurrentHashMap<String, Entry>()

        /** Keeps [url] for [videoId], for the load that handoff opens. */
        fun remember(
            videoId: String,
            url: String,
            now: Long = System.currentTimeMillis(),
        ) {
            served[videoId] = Entry(url, now)
        }

        /** The address the handoff gave for [videoId], once; null when none came or it is too old to belong to a load. */
        fun take(
            videoId: String,
            now: Long = System.currentTimeMillis(),
        ): String? {
            val entry = served.remove(videoId) ?: return null
            return entry.url.takeIf { now - entry.at < TTL_MS }
        }

        private data class Entry(
            val url: String,
            val at: Long,
        )

        internal companion object {
            /** A handed-off video is opened within a moment of the message; one this old belongs to no load. */
            const val TTL_MS = 120_000L
        }
    }
