package io.github.aedev.flow.player.cast

/** A target the cast picker offers, by what it can actually do with a video. */
enum class CastRouteKind { CHROMECAST, DLNA, TV_APP }

/** The whole answer the cast picker gives for this network. */
enum class CastFinderResult { NOTHING, CAN_PLAY, TV_APP_ONLY }

/**
 * What each kind of cast target can do, and what that means for the phone.
 *
 * A Chromecast or a DLNA renderer is handed the stream and plays it itself. A TV that only answers
 * DIAL runs its own YouTube app: Flow can ask that app to open, but YouTube's TV app waits for a
 * Cast pairing before it plays anything, so the app opens and the video never starts.
 */
object CastRoutePolicy {
    fun canBeHandedVideo(kind: CastRouteKind): Boolean = kind != CastRouteKind.TV_APP

    /**
     * Whether the phone stops playing once the target accepted. It keeps playing for a TV app,
     * because that app opens without the video and the viewer would otherwise be left with silence
     * on both screens.
     */
    fun pausePhoneAfterLaunch(kind: CastRouteKind): Boolean = canBeHandedVideo(kind)

    fun result(
        castCount: Int,
        dlnaCount: Int,
        tvAppCount: Int,
    ): CastFinderResult =
        when {
            castCount > 0 || dlnaCount > 0 -> CastFinderResult.CAN_PLAY
            tvAppCount > 0 -> CastFinderResult.TV_APP_ONLY
            else -> CastFinderResult.NOTHING
        }
}

/**
 * When a Cast receiver has really started, and what to tell the viewer when it has not.
 *
 * A receiver that accepts a load and then sits on its Cast logo is BUFFERING, not PLAYING. That was
 * read as a start, so the phone paused and the TV stayed on the logo: nothing played on either
 * screen. Buffering alone is not a start now. The wait continues past the first budget only while
 * the receiver is still fetching bytes from this phone, which is also what tells the two failures
 * apart: a TV that never reached this phone has a network problem, and a TV that fetched the video
 * and still did not play it cannot play that stream.
 */
object CastStartPolicy {
    /** How long a receiver gets to report PLAYING. */
    const val FIRST_WAIT_MS = 20_000L

    /** How long it may keep buffering once it has proved it can reach this phone. */
    const val FETCHING_WAIT_MS = 45_000L

    fun keepWaiting(
        elapsedMs: Long,
        playing: Boolean,
        buffering: Boolean,
        receiverFetched: Boolean,
    ): Boolean =
        when {
            playing -> false
            !buffering -> false
            elapsedMs >= FETCHING_WAIT_MS -> false
            elapsedMs < FIRST_WAIT_MS -> true
            else -> receiverFetched
        }

    enum class Outcome { STARTED, TV_NEVER_FETCHED, TV_COULD_NOT_PLAY }

    fun outcome(
        playing: Boolean,
        receiverFetched: Boolean,
    ): Outcome =
        when {
            playing -> Outcome.STARTED
            receiverFetched -> Outcome.TV_COULD_NOT_PLAY
            else -> Outcome.TV_NEVER_FETCHED
        }
}
