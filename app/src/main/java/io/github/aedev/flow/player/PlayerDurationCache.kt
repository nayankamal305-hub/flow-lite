package io.github.aedev.flow.player

/**
 * The duration the player last reported, kept so a caller on another thread never has to ask the
 * player itself.
 *
 * ExoPlayer throws "Player is accessed on the wrong thread" when anything reads it off the thread
 * that built it, and that is what took the app down in nightly.40: the cast picker built its cast
 * sources inside `withContext(Dispatchers.IO)` and read the duration there. This cache is written
 * only from the player's own thread, by the playback listener and by `getDuration` on that thread,
 * and it keeps the last real value when the player has none yet (the duration is `C.TIME_UNSET`,
 * a negative value, until a stream has loaded).
 */
internal class PlayerDurationCache {
    @Volatile
    private var durationMs: Long = 0L

    /** What the player last reported; 0 until it has reported a real duration. */
    val cached: Long get() = durationMs

    /** Records a duration read on the player's own thread, keeping the last real one. */
    fun record(valueMs: Long): Long {
        if (valueMs > 0L) durationMs = valueMs
        return valueMs
    }
}
