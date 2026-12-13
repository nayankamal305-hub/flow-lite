package io.github.aedev.flow.player

import androidx.media3.common.Player

internal object BackgroundHandoffPolicy {
    fun needsServiceLayerReload(
        isSameVideo: Boolean,
        hasMediaItem: Boolean,
        playbackState: Int?,
        isPrepared: Boolean,
    ): Boolean = isSameVideo && (!hasMediaItem || playbackState == Player.STATE_IDLE || !isPrepared)
}

internal class AudioOnlyMode {
    var isActive: Boolean = false
        private set

    @Volatile
    var restorePending: Boolean = false
        private set

    var tracksDisabled: Boolean = false
        private set

    /**
     * Whether what is loaded now was asked for without video, so nothing video is on the wire. It
     * differs from [isActive]: a source loaded with video keeps its video until it is reloaded.
     */
    var sourceIsAudioOnly: Boolean = false
        private set

    fun markSource(audioOnly: Boolean) {
        sourceIsAudioOnly = audioOnly
    }

    /** Resuming has to undo a deferred restore as well as an active audio-only mode. */
    val needsVideoRestore: Boolean
        get() = isActive || restorePending

    fun enter() {
        isActive = true
    }

    /**
     * Applies the mode a newly loaded set of streams was loaded for. A queue advance that happens
     * while backgrounded has to stay audio-only, or playback stalls waiting for a surface that is
     * not there.
     */
    fun applyStreams(keepAudioOnly: Boolean) {
        isActive = keepAudioOnly
    }

    /**
     * @param canRestore whether there is a display and surface to restore video output onto.
     * @return true when video output can be restored now; false when it was deferred until a
     *   surface comes back.
     */
    fun restore(canRestore: Boolean): Boolean {
        if (!canRestore) {
            restorePending = true
            return false
        }
        isActive = false
        restorePending = false
        return true
    }

    /** @return whether this changed anything, i.e. whether the track selector needs updating. */
    fun setTracksDisabled(disabled: Boolean): Boolean {
        if (tracksDisabled == disabled) return false
        tracksDisabled = disabled
        return true
    }

    /** Clears audio-only but not [restorePending], which only a completed [restore] clears. */
    fun reset() {
        isActive = false
    }
}

/**
 * When listening only, Flow asks for the audio stream and leaves video out of the request, rather
 * than loading video and switching its tracks off. A phone on mobile data then pays for audio alone.
 */
internal object AudioOnlySourcePolicy {
    /**
     * Whether a load asks for the audio stream only. An explicit request always does; the mode being
     * active does when there is an audio stream to play. A live stream keeps its video manifest,
     * which has no separate audio to ask for.
     */
    fun loadsAudioOnly(
        requested: Boolean,
        modeActive: Boolean,
        hasAudioStream: Boolean,
        isLive: Boolean,
    ): Boolean = requested || (modeActive && hasAudioStream && !isLive)

    /**
     * Whether going audio-only mid-playback must reload the item without video: the item was loaded
     * with video, there is an audio stream to load instead, and the server is not already dropping
     * video for us (a local file has none on the wire, a SABR session is told to stop sending it).
     */
    fun needsReloadOnEnter(
        sourceIsAudioOnly: Boolean,
        hasMediaItem: Boolean,
        hasAudioStream: Boolean,
        isLive: Boolean,
        videoAlreadyOffTheWire: Boolean,
    ): Boolean = hasMediaItem && !sourceIsAudioOnly && hasAudioStream && !isLive && !videoAlreadyOffTheWire

    /** Whether coming back to video has to reload, because the loaded source has no video in it. */
    fun needsReloadOnRestore(
        sourceIsAudioOnly: Boolean,
        hasVideoStream: Boolean,
    ): Boolean = sourceIsAudioOnly && hasVideoStream
}
