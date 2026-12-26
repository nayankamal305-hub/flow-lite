package io.github.aedev.flow.player.cast

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * On 26 Dec the cast logo appeared on the TV and the video never played. Two things were wrong: the
 * phone treated a receiver that was still BUFFERING as started, so it paused and left both screens
 * silent, and the picker offered a TV app entry as if it could be handed the video at all.
 */
class CastPolicyTest {
    @Test
    fun `a chromecast and a renderer are handed the video`() {
        assertThat(CastRoutePolicy.canBeHandedVideo(CastRouteKind.CHROMECAST)).isTrue()
        assertThat(CastRoutePolicy.canBeHandedVideo(CastRouteKind.DLNA)).isTrue()
    }

    @Test
    fun `a tv app is never handed the video`() {
        assertThat(CastRoutePolicy.canBeHandedVideo(CastRouteKind.TV_APP)).isFalse()
    }

    @Test
    fun `the phone stops playing only for a target that plays the video itself`() {
        assertThat(CastRoutePolicy.pausePhoneAfterLaunch(CastRouteKind.CHROMECAST)).isTrue()
        assertThat(CastRoutePolicy.pausePhoneAfterLaunch(CastRouteKind.DLNA)).isTrue()
        assertThat(CastRoutePolicy.pausePhoneAfterLaunch(CastRouteKind.TV_APP)).isFalse()
    }

    @Test
    fun `one tv app entry alone reads as tv app only`() {
        assertThat(CastRoutePolicy.result(castCount = 0, dlnaCount = 0, tvAppCount = 1))
            .isEqualTo(CastFinderResult.TV_APP_ONLY)
    }

    @Test
    fun `a cast device or a renderer reads as able to play`() {
        assertThat(CastRoutePolicy.result(castCount = 1, dlnaCount = 0, tvAppCount = 0))
            .isEqualTo(CastFinderResult.CAN_PLAY)
        assertThat(CastRoutePolicy.result(castCount = 0, dlnaCount = 1, tvAppCount = 1))
            .isEqualTo(CastFinderResult.CAN_PLAY)
    }

    @Test
    fun `nothing found reads as nothing`() {
        assertThat(CastRoutePolicy.result(castCount = 0, dlnaCount = 0, tvAppCount = 0))
            .isEqualTo(CastFinderResult.NOTHING)
    }

    @Test
    fun `buffering is not a start`() {
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 2_000L, playing = false, buffering = true, receiverFetched = false))
            .isTrue()
    }

    @Test
    fun `a receiver that never reached this phone is given up on after the first budget`() {
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 20_000L, playing = false, buffering = true, receiverFetched = false))
            .isFalse()
    }

    @Test
    fun `a receiver that is fetching keeps its extra time`() {
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 20_000L, playing = false, buffering = true, receiverFetched = true))
            .isTrue()
    }

    @Test
    fun `a receiver still buffering at the end of the extra time is given up on`() {
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 45_000L, playing = false, buffering = true, receiverFetched = true))
            .isFalse()
    }

    @Test
    fun `playing stops the wait, and so does an idle receiver`() {
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 500L, playing = true, buffering = false, receiverFetched = true))
            .isFalse()
        assertThat(CastStartPolicy.keepWaiting(elapsedMs = 500L, playing = false, buffering = false, receiverFetched = false))
            .isFalse()
    }

    @Test
    fun `the failure names which of the two problems it was`() {
        assertThat(CastStartPolicy.outcome(playing = true, receiverFetched = false))
            .isEqualTo(CastStartPolicy.Outcome.STARTED)
        assertThat(CastStartPolicy.outcome(playing = false, receiverFetched = false))
            .isEqualTo(CastStartPolicy.Outcome.TV_NEVER_FETCHED)
        assertThat(CastStartPolicy.outcome(playing = false, receiverFetched = true))
            .isEqualTo(CastStartPolicy.Outcome.TV_COULD_NOT_PLAY)
    }

    @Test
    fun `the mirroring screen is the system cast settings page`() {
        assertThat(ScreenMirroring.actions().first()).isEqualTo("android.settings.CAST_SETTINGS")
    }
}
