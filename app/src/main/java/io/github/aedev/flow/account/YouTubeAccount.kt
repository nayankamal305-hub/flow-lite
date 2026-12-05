package io.github.aedev.flow.account

import android.content.Context
import android.webkit.CookieManager
import io.github.aedev.flow.innertube.YouTube

/**
 * Google sign-in has been removed from this build: nothing captures or stores a Google session any
 * more. This only erases what an earlier build may have left on the device.
 */
object YouTubeAccount {
    private const val LEGACY_PREFS = "yt_account_sync"

    fun wipeLegacySession(context: Context) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        // Nothing to do on a device that never signed in, so a normal launch touches nothing else.
        if (prefs.all.isEmpty()) return
        runCatching { prefs.edit().clear().commit() }
        runCatching { app.deleteSharedPreferences(LEGACY_PREFS) }
        YouTube.cookie = null
        runCatching {
            val cookies = CookieManager.getInstance()
            cookies.removeAllCookies(null)
            cookies.flush()
        }
    }
}
