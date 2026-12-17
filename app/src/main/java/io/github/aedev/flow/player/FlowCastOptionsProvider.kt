package io.github.aedev.flow.player

import android.content.Context
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider

/**
 * Google Cast options for the Chromecast sender.
 *
 * The Default Media Receiver (CC1AD845) is a receiver Google already hosts, so casting needs no
 * receiver app of our own and no Cast developer registration. It plays the HLS playlist that
 * [io.github.aedev.flow.player.dlna.StreamProxyServer] serves from this phone.
 *
 * DLNA/UPnP casting is unchanged and lives in [io.github.aedev.flow.player.dlna.DlnaCastManager];
 * the two share the picker.
 */
class FlowCastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions
            .Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
