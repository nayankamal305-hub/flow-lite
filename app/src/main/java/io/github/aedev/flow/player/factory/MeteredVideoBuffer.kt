package io.github.aedev.flow.player.factory

/**
 * What the main video player may buffer while the network is metered.
 *
 * Media3 fills the window it is given as fast as the link allows and then stops until that window
 * drains, so the window is the whole of a video start's burst: with the stock 50 s window and 10 MB
 * target a 4G link downloads at about 3 MB/s for the first seconds of every video and again on
 * every refill, where YouTube holds roughly ten to twenty seconds and paces the rest to the
 * bitrate it is playing. On a 1 GB daily allowance those bursts are most of the allowance, and a
 * video abandoned after thirty seconds has already paid for its whole window.
 *
 * The cap keeps the picture, the adaptive ladder and the seek behaviour exactly as they were; it
 * only stops the player holding more video than the viewer is likely to reach. Wi-Fi, Ethernet and
 * every other unmetered network keep the window the viewer chose.
 */
internal object MeteredVideoBuffer {
    /** Enough to ride out a cell handover or a short tunnel, far less than the stock 15-50 s. */
    const val MIN_BUFFER_MS = 8_000

    /** What the player loads ahead on mobile data; YouTube's own window sits in this range. */
    const val MAX_BUFFER_MS = 20_000

    /** About twenty seconds of 480p, so a taller rung cannot refill the same window with more bytes. */
    const val TARGET_BUFFER_BYTES = 4 * 1024 * 1024

    fun minBufferMs(
        requestedMs: Int,
        metered: Boolean,
    ): Int = if (metered) minOf(requestedMs, MIN_BUFFER_MS) else requestedMs

    fun maxBufferMs(
        requestedMs: Int,
        metered: Boolean,
    ): Int = if (metered) minOf(requestedMs, MAX_BUFFER_MS) else requestedMs

    fun targetBufferBytes(
        requestedBytes: Int,
        metered: Boolean,
    ): Int = if (metered) minOf(requestedBytes, TARGET_BUFFER_BYTES) else requestedBytes
}
