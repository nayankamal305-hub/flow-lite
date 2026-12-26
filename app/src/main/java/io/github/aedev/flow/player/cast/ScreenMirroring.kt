package io.github.aedev.flow.player.cast

import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Screen mirroring: Smart View on a Samsung phone, Cast screen elsewhere.
 *
 * A TV with no Cast receiver and no UPnP renderer cannot be handed a video at all. The phone plays
 * it and the TV only shows a copy of the screen. That is the one route that plays Flow on those TVs,
 * and because Flow's own player does the decoding, nothing on the TV is an ad.
 */
object ScreenMirroring {
    private const val TAG = "ScreenMirroring"

    /** The system screen that lists the displays this phone can mirror to. */
    const val CAST_SETTINGS_ACTION = "android.settings.CAST_SETTINGS"

    /** Where this phone's own mirroring screen is, in the order it is tried. */
    fun actions(): List<String> = listOf(CAST_SETTINGS_ACTION)

    /** Whether this phone has a mirroring screen the app can open. */
    fun available(context: Context): Boolean = intents(context).isNotEmpty()

    /** Opens this phone's mirroring screen. False when it has none. */
    fun open(context: Context): Boolean {
        for (intent in intents(context)) {
            if (runCatching { context.startActivity(intent) }.isSuccess) return true
            Log.w(TAG, "Mirroring screen ${intent.action} did not open")
        }
        return false
    }

    private fun intents(context: Context): List<Intent> =
        actions()
            .map { Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            .filter { runCatching { context.packageManager.resolveActivity(it, 0) }.getOrNull() != null }
}
