package io.github.aedev.flow.account

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A small screen to sign in with Google and pull subscriptions, likes and history into the library. */
class AccountSyncActivity : Activity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var status: TextView
    private lateinit var signIn: Button
    private lateinit var syncNow: Button
    private lateinit var signOut: Button
    private lateinit var webContainer: LinearLayout
    private var webView: WebView? = null
    private lateinit var loginInfo: TextView
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad * 2, pad, pad)
        }
        panel.addView(TextView(this).apply {
            text = "Flow account sync"
            textSize = 22f
            setTextColor(Color.BLACK)
        })
        panel.addView(TextView(this).apply {
            text = "Sign in with Google to copy your YouTube subscriptions, liked videos and recent watch history into Flow. " +
                "It only reads from your account, at most once every 12 hours, and your sign-in stays on this phone. " +
                "This is an unofficial method and YouTube can change or restrict it at any time. Brand accounts are not supported."
            setPadding(0, pad / 2, 0, pad / 2)
        })
        status = TextView(this).apply { setPadding(0, pad / 2, 0, pad / 2) }
        panel.addView(status)
        signIn = Button(this).apply {
            text = "Sign in with Google"
            setOnClickListener { startLogin() }
        }
        syncNow = Button(this).apply {
            text = "Sync now"
            setOnClickListener { runSync() }
        }
        signOut = Button(this).apply {
            text = "Sign out"
            setOnClickListener {
                YouTubeAccount.logout(this@AccountSyncActivity)
                refresh("Signed out. The saved sign-in is deleted from this phone.")
            }
        }
        panel.addView(signIn)
        panel.addView(syncNow)
        panel.addView(signOut)
        root.addView(ScrollView(this).apply { addView(panel) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        webContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        loginInfo = TextView(this).apply { setPadding(pad, pad / 2, pad, pad / 2) }
        root.addView(webContainer, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        refresh(null)
    }

    private fun refresh(message: String?) {
        val loggedIn = YouTubeAccount.isLoggedIn(this)
        signIn.visibility = if (loggedIn) View.GONE else View.VISIBLE
        syncNow.visibility = if (loggedIn) View.VISIBLE else View.GONE
        signOut.visibility = if (loggedIn) View.VISIBLE else View.GONE
        val last = YouTubeAccount.lastSync(this)
        val lastText = if (last == 0L) "Never synced." else "Last sync: " + DateUtils.getRelativeTimeSpanString(last)
        status.text = message ?: if (loggedIn) "Signed in. $lastText" else "Not signed in."
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startLogin() {
        val wv = WebView(this)
        webView = wv
        wv.settings.javaScriptEnabled = true
        wv.settings.domStorageEnabled = true
        wv.settings.userAgentString =
            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, true)
        wv.webViewClient =
            object : WebViewClient() {
                override fun onPageFinished(
                    view: WebView?,
                    url: String?,
                ) {
                    val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: return
                    val cookie = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
                    val has = cookie.contains("SAPISID=")
                    loginInfo.text = "Page: $host | signed in cookie: " + if (has) "yes" else "not yet"
                    if (host.endsWith("youtube.com") && !host.startsWith("accounts") && has) finishLogin(cookie)
                }
            }
        webContainer.removeAllViews()
        loginInfo.text = "Opening Google sign-in..."
        webContainer.addView(loginInfo)
        webContainer.addView(
            Button(this).apply {
                text = "I am signed in, continue"
                setOnClickListener {
                    val c = CookieManager.getInstance().getCookie("https://www.youtube.com").orEmpty()
                    if (c.contains("SAPISID=")) finishLogin(c) else loginInfo.text = "No sign-in found yet. Finish signing in first."
                }
            },
        )
        webContainer.addView(wv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        webContainer.visibility = View.VISIBLE
        wv.loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fwww.youtube.com%2F")
    }

    private fun finishLogin(cookie: String) {
        YouTubeAccount.saveCookie(this, cookie)
        hideWeb()
        // The sign-in lives only in our own sealed copy; the browser's copy is wiped.
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        refresh("Signed in. Starting first sync...")
        runSync()
    }

    private fun hideWeb() {
        webView?.let {
            it.stopLoading()
            webContainer.removeAllViews()
            it.destroy()
        }
        webView = null
        webContainer.visibility = View.GONE
    }

    private fun runSync() {
        if (syncing) return
        syncing = true
        syncNow.isEnabled = false
        scope.launch {
            val result =
                withContext(Dispatchers.IO) {
                    YouTubeAccount.sync(this@AccountSyncActivity) { step -> runOnUiThread { status.text = "Syncing: $step" } }
                }
            syncing = false
            syncNow.isEnabled = true
            val summary = "${result.subscriptions} subscriptions, ${result.likes} liked videos, ${result.history} history items."
            refresh(if (result.error == null) "Done: $summary" else "Stopped: ${result.error}\nSo far: $summary")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webContainer.visibility == View.VISIBLE) hideWeb() else super.onBackPressed()
    }

    override fun onDestroy() {
        hideWeb()
        scope.cancel()
        super.onDestroy()
    }
}
