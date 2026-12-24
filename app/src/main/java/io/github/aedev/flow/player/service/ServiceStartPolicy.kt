package io.github.aedev.flow.player.service

/**
 * When a request to start the video media service may open another controller.
 *
 * Playback preparation asks for the service from several places, and a connection that failed used
 * to let every one of those asks open a new `MediaController`, which starts the service again. The
 * nightly.40 report showed eight `onStartCommand` calls for one video. One attempt per gap is
 * enough: the caller that really needs a session asks again on its next playback change.
 */
internal object ServiceStartPolicy {
    /** How long one failed or refused start keeps the next attempt from trying. */
    const val RETRY_GAP_MS = 2_000L

    fun shouldStart(
        connected: Boolean,
        lastAttemptMs: Long,
        nowMs: Long,
    ): Boolean {
        if (connected) return false
        if (lastAttemptMs <= 0L) return true
        return nowMs - lastAttemptMs >= RETRY_GAP_MS
    }
}
