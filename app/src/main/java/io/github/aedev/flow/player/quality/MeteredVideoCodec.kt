package io.github.aedev.flow.player.quality

import androidx.media3.common.MimeTypes
import io.github.aedev.flow.FlowApplication
import io.github.aedev.flow.data.local.PlayerPreferences
import io.github.aedev.flow.player.stream.VideoCodecUtils
import io.github.aedev.flow.utils.NetworkState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The codec playback asks for when the viewer left the choice on Auto.
 *
 * YouTube serves the same picture at the same resolution in more than one encoding, and VP9 is
 * markedly smaller than H.264 for it: in Flow's own 480p sample the H.264 stream runs at 530 kbit/s
 * against 353 kbit/s for VP9, and 360p at 315 against 226. On mobile data every byte comes out of the
 * viewer's allowance, so Auto asks for VP9 there and the same video costs about a third less.
 * Resolution, frame rate and audio are untouched, so nothing the viewer sees gets worse.
 *
 * Wi-Fi keeps the built-in order, where H.264 is the compatibility default, and so does any codec the
 * viewer picked. VP9 is only asked for on a device with a hardware VP9 decoder: a software decoder
 * would cost more battery and heat than the bytes it saves.
 */
internal object MeteredVideoCodec {
    const val VP9 = "vp9"

    /**
     * [preference] as playback should rank streams with: the viewer's own order, or VP9 in its place
     * when the network is [metered] and the device decodes VP9 in [hardwareVp9]. "auto", blank and a
     * real choice all pass through untouched.
     */
    fun preference(
        preference: String?,
        metered: Boolean,
        hardwareVp9: Boolean,
    ): String {
        val chosen = preference.orEmpty()
        if (!metered || !hardwareVp9) return chosen
        return if (VideoCodecUtils.codecPriorityList(chosen).isEmpty()) VP9 else chosen
    }

    /**
     * Whether Auto must judge a height by its dearest encoding: true while playback is on the VP9 order
     * over a metered network. Without it the cheaper encoding would let Auto climb a height taller than
     * the bandwidth used to carry before, spending more bytes than it did instead of fewer.
     */
    fun capsAutoHeight(codecKey: String?): Boolean = codecKey == VP9 && meteredNow()

    /**
     * [preferences]' codec order as every stream pick should use it now. The decoder list is asked on
     * a background thread, and only on a metered network, so Wi-Fi playback pays nothing for this.
     */
    suspend fun current(preferences: PlayerPreferences): String {
        val chosen = preferences.videoCodecPriority.first()
        if (!meteredNow()) return chosen
        val hardwareVp9 = withContext(Dispatchers.Default) { VideoDecoderSupport.hasHardwareDecoder(MimeTypes.VIDEO_VP9) }
        return preference(preference = chosen, metered = true, hardwareVp9 = hardwareVp9)
    }

    /** The network's answer, false before the application context exists rather than throwing mid-playback. */
    private fun meteredNow(): Boolean =
        try {
            NetworkState.isMetered(FlowApplication.appContext)
        } catch (_: UninitializedPropertyAccessException) {
            false
        }
}
