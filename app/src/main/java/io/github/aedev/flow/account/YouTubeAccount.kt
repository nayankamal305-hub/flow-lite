package io.github.aedev.flow.account

import android.content.Context
import io.github.aedev.flow.data.local.ChannelSubscription
import io.github.aedev.flow.data.local.KeystoreSecretBox
import io.github.aedev.flow.data.local.LikedVideoInfo
import io.github.aedev.flow.data.local.LikedVideosRepository
import io.github.aedev.flow.data.local.SubscriptionRepository
import io.github.aedev.flow.data.local.ViewHistory
import io.github.aedev.flow.innertube.YouTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.random.Random

/**
 * Optional Google sign-in for the lite build. The session cookie stays on this device (sealed with the
 * Android Keystore) and is only sent to youtube.com. Sync is read-only: it pulls subscriptions, liked
 * videos and watch history into the local library. Normal browsing in the app stays signed out.
 */
object YouTubeAccount {
    private const val PREFS = "yt_account_sync"
    private const val KEY_COOKIE = "cookie"
    private const val KEY_LAST_SYNC = "last_sync"
    private const val KEY_STATE = "state"
    private const val AUTO_SYNC_INTERVAL_MS = 12L * 60 * 60 * 1000
    private const val MAX_PAGES = 4

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun saveCookie(
        context: Context,
        cookie: String,
    ) {
        prefs(context).edit().putString(KEY_COOKIE, KeystoreSecretBox.seal(cookie)).putString(KEY_STATE, "ok").apply()
        YouTube.cookie = cookie
    }

    fun isLoggedIn(context: Context): Boolean = !KeystoreSecretBox.open(prefs(context).getString(KEY_COOKIE, null)).isNullOrBlank()

    fun lastSync(context: Context): Long = prefs(context).getLong(KEY_LAST_SYNC, 0L)

    fun restore(context: Context) {
        val cookie = KeystoreSecretBox.open(prefs(context).getString(KEY_COOKIE, null))
        if (!cookie.isNullOrBlank()) YouTube.cookie = cookie
    }

    fun logout(context: Context) {
        prefs(context).edit().clear().apply()
        YouTube.cookie = null
    }

    /** Called once at app start: at most one sync every 12 hours, a minute after launch. */
    fun maybeAutoSync(context: Context) {
        val app = context.applicationContext
        if (!isLoggedIn(app)) return
        if (prefs(app).getString(KEY_STATE, "ok") != "ok") return
        if (System.currentTimeMillis() - lastSync(app) < AUTO_SYNC_INTERVAL_MS) return
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            delay(60_000L)
            runCatching { sync(app) { } }
        }
    }

    data class SyncResult(
        val subscriptions: Int,
        val likes: Int,
        val history: Int,
        val error: String?,
    )

    suspend fun sync(
        context: Context,
        log: (String) -> Unit,
    ): SyncResult {
        val app = context.applicationContext
        restore(app)
        if (!isLoggedIn(app)) return SyncResult(0, 0, 0, "Not signed in")
        var subs = 0
        var likes = 0
        var hist = 0
        try {
            log("Subscriptions...")
            val channels = fetchAll("FEchannels") { parseChannels(it) }
            if (channels.isNotEmpty()) {
                SubscriptionRepository.getInstance(app).subscribeAll(channels)
                subs = channels.size
            }
            pause()
            log("Liked videos...")
            val liked = fetchAll("VLLL") { parseLikes(it) }
            if (liked.isNotEmpty()) {
                LikedVideosRepository.getInstance(app).importLikes(liked)
                likes = liked.size
            }
            pause()
            log("Watch history...")
            val items = fetchAll("FEhistory", maxPages = 2) { parseHistory(it) }
            val viewHistory = ViewHistory.getInstance(app)
            // Oldest first, so the newest watch ends up with the latest timestamp.
            for (v in items.reversed()) {
                viewHistory.touchHistoryEntry(
                    videoId = v.videoId,
                    title = v.title,
                    thumbnailUrl = v.thumbnail,
                    channelName = v.channelName,
                    channelId = v.channelId,
                )
                hist++
            }
            prefs(app).edit().putLong(KEY_LAST_SYNC, System.currentTimeMillis()).apply()
            return SyncResult(subs, likes, hist, null)
        } catch (e: Exception) {
            val msg = e.message ?: e.javaClass.simpleName
            if (msg.contains("401") || msg.contains("403")) {
                prefs(app).edit().putString(KEY_STATE, "expired").apply()
                return SyncResult(subs, likes, hist, "Sign-in expired or refused (stopped, no retry). Sign in again later.")
            }
            return SyncResult(subs, likes, hist, msg.take(160))
        }
    }

    private suspend fun pause() = delay(Random.nextLong(1500L, 3500L))

    private suspend fun <T> fetchAll(
        browseId: String,
        maxPages: Int = MAX_PAGES,
        parse: (JsonElement) -> List<T>,
    ): List<T> {
        val out = ArrayList<T>()
        var continuation: String? = null
        var page = 0
        while (page < maxPages) {
            val json =
                YouTube
                    .accountBrowseJson(if (continuation == null) browseId else null, continuation)
                    .getOrThrow()
            out += parse(json)
            continuation = collect(json, "continuationCommand").firstNotNullOfOrNull { str(it, "token") }
            page++
            if (continuation == null) break
            pause()
        }
        return out
    }

    // ---- JSON helpers: the pages change layout often, so read them by renderer name rather than by path.

    private fun collect(
        root: JsonElement,
        key: String,
    ): List<JsonObject> {
        val out = ArrayList<JsonObject>()

        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject ->
                    e.forEach { (k, v) ->
                        if (k == key && v is JsonObject) out.add(v) else walk(v)
                    }
                is JsonArray -> e.forEach { walk(it) }
                else -> {}
            }
        }
        walk(root)
        return out
    }

    private fun step(
        e: JsonElement?,
        p: String,
    ): JsonElement? =
        when (e) {
            is JsonObject -> e[p]
            is JsonArray -> p.toIntOrNull()?.let { i -> e.getOrNull(i) }
            else -> null
        }

    private fun obj(
        o: JsonElement?,
        vararg path: String,
    ): JsonElement? {
        var cur: JsonElement? = o
        for (p in path) cur = step(cur, p)
        return cur
    }

    private fun str(
        o: JsonElement?,
        vararg path: String,
    ): String? {
        var cur: JsonElement? = o
        for (p in path) cur = step(cur, p)
        return (cur as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
    }

    private fun text(o: JsonElement?): String? = str(o, "simpleText") ?: str(o, "runs", "0", "text") ?: str(o, "content")

    private fun thumb(o: JsonElement?): String {
        val arr = obj(o, "thumbnails") as? JsonArray ?: return ""
        val url = (arr.lastOrNull() as? JsonObject)?.let { str(it, "url") } ?: return ""
        return if (url.startsWith("//")) "https:$url" else url
    }

    private fun parseChannels(json: JsonElement): List<ChannelSubscription> =
        collect(json, "channelRenderer").mapNotNull { c ->
            val id = str(c, "channelId") ?: return@mapNotNull null
            ChannelSubscription(
                channelId = id,
                channelName = text(c["title"]) ?: return@mapNotNull null,
                channelThumbnail = thumb(c["thumbnail"]),
            )
        }

    private data class Vid(
        val videoId: String,
        val title: String,
        val thumbnail: String,
        val channelName: String,
        val channelId: String,
        val seconds: Int,
    )

    private fun parseVideoRenderers(
        json: JsonElement,
        key: String,
    ): List<Vid> =
        collect(json, key).mapNotNull { v ->
            val id = str(v, "videoId") ?: return@mapNotNull null
            val byline = obj(v, "ownerText") ?: obj(v, "shortBylineText")
            Vid(
                videoId = id,
                title = text(v["title"]) ?: return@mapNotNull null,
                thumbnail = thumb(v["thumbnail"]),
                channelName = str(byline, "runs", "0", "text") ?: "",
                channelId = str(byline, "runs", "0", "navigationEndpoint", "browseEndpoint", "browseId") ?: "",
                seconds = str(v, "lengthSeconds")?.toIntOrNull() ?: 0,
            )
        }

    private fun parseHistory(json: JsonElement): List<Vid> = parseVideoRenderers(json, "videoRenderer").distinctBy { it.videoId }

    private fun parseLikes(json: JsonElement): List<LikedVideoInfo> =
        parseVideoRenderers(json, "playlistVideoRenderer").distinctBy { it.videoId }.map {
            LikedVideoInfo(
                videoId = it.videoId,
                title = it.title,
                thumbnail = it.thumbnail,
                channelName = it.channelName,
                channelId = it.channelId.ifBlank { null },
                durationSeconds = it.seconds,
            )
        }
}
