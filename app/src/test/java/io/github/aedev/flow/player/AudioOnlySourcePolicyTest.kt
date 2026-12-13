package io.github.aedev.flow.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Listening only must not cost video bytes. Switching video tracks off does not stop a source that
 * was loaded with video from being fetched, so audio-only has to change what is requested.
 */
class AudioOnlySourcePolicyTest {
    @Test
    fun `a load made while listening asks for the audio stream only`() {
        assertThat(
            AudioOnlySourcePolicy.loadsAudioOnly(requested = false, modeActive = true, hasAudioStream = true, isLive = false),
        ).isTrue()
    }

    @Test
    fun `an explicit audio-only request always asks for audio only`() {
        assertThat(
            AudioOnlySourcePolicy.loadsAudioOnly(requested = true, modeActive = false, hasAudioStream = true, isLive = false),
        ).isTrue()
    }

    @Test
    fun `normal playback still loads video`() {
        assertThat(
            AudioOnlySourcePolicy.loadsAudioOnly(requested = false, modeActive = false, hasAudioStream = true, isLive = false),
        ).isFalse()
    }

    @Test
    fun `listening without a separate audio stream keeps the video source rather than failing`() {
        assertThat(
            AudioOnlySourcePolicy.loadsAudioOnly(requested = false, modeActive = true, hasAudioStream = false, isLive = false),
        ).isFalse()
    }

    @Test
    fun `a live stream keeps its manifest while listening`() {
        assertThat(
            AudioOnlySourcePolicy.loadsAudioOnly(requested = false, modeActive = true, hasAudioStream = true, isLive = true),
        ).isFalse()
    }

    @Test
    fun `going audio-only mid-playback reloads a source that was loaded with video`() {
        assertThat(
            AudioOnlySourcePolicy.needsReloadOnEnter(
                sourceIsAudioOnly = false,
                hasMediaItem = true,
                hasAudioStream = true,
                isLive = false,
                videoAlreadyOffTheWire = false,
            ),
        ).isTrue()
    }

    @Test
    fun `a source that is already audio only is not reloaded again`() {
        assertThat(
            AudioOnlySourcePolicy.needsReloadOnEnter(
                sourceIsAudioOnly = true,
                hasMediaItem = true,
                hasAudioStream = true,
                isLive = false,
                videoAlreadyOffTheWire = false,
            ),
        ).isFalse()
    }

    @Test
    fun `nothing is reloaded when there is no item, no audio stream, a live stream or no video on the wire`() {
        fun enter(
            hasMediaItem: Boolean = true,
            hasAudioStream: Boolean = true,
            isLive: Boolean = false,
            offTheWire: Boolean = false,
        ) = AudioOnlySourcePolicy.needsReloadOnEnter(false, hasMediaItem, hasAudioStream, isLive, offTheWire)

        assertThat(enter(hasMediaItem = false)).isFalse()
        assertThat(enter(hasAudioStream = false)).isFalse()
        assertThat(enter(isLive = true)).isFalse()
        assertThat(enter(offTheWire = true)).isFalse()
    }

    @Test
    fun `coming back to video reloads only a source that has none`() {
        assertThat(AudioOnlySourcePolicy.needsReloadOnRestore(sourceIsAudioOnly = true, hasVideoStream = true)).isTrue()
        assertThat(AudioOnlySourcePolicy.needsReloadOnRestore(sourceIsAudioOnly = false, hasVideoStream = true)).isFalse()
        assertThat(AudioOnlySourcePolicy.needsReloadOnRestore(sourceIsAudioOnly = true, hasVideoStream = false)).isFalse()
    }

    @Test
    fun `the mode remembers whether the loaded source has video`() {
        val mode = AudioOnlyMode()
        assertThat(mode.sourceIsAudioOnly).isFalse()

        mode.markSource(audioOnly = true)
        assertThat(mode.sourceIsAudioOnly).isTrue()

        // Leaving audio-only does not by itself put video back in the source; only a reload does.
        mode.restore(canRestore = true)
        assertThat(mode.sourceIsAudioOnly).isTrue()

        mode.markSource(audioOnly = false)
        assertThat(mode.sourceIsAudioOnly).isFalse()
    }
}
