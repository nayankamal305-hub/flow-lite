package io.github.aedev.flow.player.cast

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.CastState
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import io.github.aedev.flow.player.dlna.StreamProxyServer
import io.github.aedev.flow.player.error.PlayerDiagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One Chromecast, or a TV with Chromecast built in, that this phone can play a video on. */
data class ChromecastTarget(
    val id: String,
    val name: String,
    val detail: String? = null,
)

/** What the Cast side actually found, so the picker can explain an empty list instead of showing one. */
data class CastDiagnostics(
    val playServices: String,
    val castState: String,
    val routesSeen: Int,
    val routesMatched: Int,
    val error: String? = null,
)

/**
 * Why a Cast device did not start the video, in the terms that decide what the viewer does next.
 *
 * [outcome] separates a TV that never reached this phone from one that fetched the video and still
 * could not play it: the first is a network problem, the second is the TV's own player.
 */
data class CastFailure(
    val message: String,
    val outcome: CastStartPolicy.Outcome,
)

/** A media URL on this phone and the content type the Cast device should open it as. */
data class CastSource(
    val url: String,
    val contentType: String,
)

/**
 * Google Cast (Chromecast) sender: finds the Cast devices on this network through Google Play
 * services and plays a video on the one the viewer picks.
 *
 * YouTube's own stream URLs only work from the phone that asked for them, so the player hands this
 * manager a URL on this phone's [io.github.aedev.flow.player.dlna.StreamProxyServer]. The Cast
 * device's Default Media Receiver plays that URL, which is why no receiver app of our own (and no
 * Google Cast developer account) is needed.
 *
 * Everything here fails quietly when Play services is missing or too old: [isSupported] turns false
 * and the picker simply offers the DLNA renderers.
 */
object ChromecastManager {
    private const val TAG = "ChromecastManager"
    private const val CONNECT_TIMEOUT_MS = 12_000L

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val _devices = MutableStateFlow<List<ChromecastTarget>>(emptyList())
    val devices: StateFlow<List<ChromecastTarget>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _diagnostics = MutableStateFlow<CastDiagnostics?>(null)
    val diagnostics: StateFlow<CastDiagnostics?> = _diagnostics.asStateFlow()

    private val _connectedName = MutableStateFlow<String?>(null)

    /** Friendly name of the Cast device a session is open on, or null when nothing is cast. */
    val connectedName: StateFlow<String?> = _connectedName.asStateFlow()

    val isCasting: Boolean get() = _connectedName.value != null

    private var castContext: CastContext? = null
    private var router: MediaRouter? = null
    private var selector: MediaRouteSelector? = null
    private var routeCallback: MediaRouter.Callback? = null
    private var sessionListener: SessionManagerListener<CastSession>? = null
    private var castJob: Job? = null
    private var appContext: Context? = null

    /** Whether this phone's Google Play services can run the Cast sender at all. */
    fun isSupported(context: Context): Boolean = castContextOf(context) != null

    private fun castContextOf(context: Context): CastContext? {
        castContext?.let { return it }
        val created =
            runCatching { CastContext.getSharedInstance(context.applicationContext) }
                .onFailure { Log.w(TAG, "Google Cast unavailable: ${it.message}") }
                .getOrNull()
        castContext = created
        created?.let(::listenToSessions)
        return created
    }

    private fun listenToSessions(context: CastContext) {
        if (sessionListener != null) return
        val listener =
            object : SessionManagerListener<CastSession> {
                override fun onSessionStarted(
                    session: CastSession,
                    sessionId: String,
                ) {
                    _connectedName.value = session.castDevice?.friendlyName
                }

                override fun onSessionResumed(
                    session: CastSession,
                    wasSuspended: Boolean,
                ) {
                    _connectedName.value = session.castDevice?.friendlyName
                }

                override fun onSessionEnded(
                    session: CastSession,
                    error: Int,
                ) {
                    _connectedName.value = null
                }

                override fun onSessionStartFailed(
                    session: CastSession,
                    error: Int,
                ) {
                    Log.w(TAG, "Cast session failed: $error")
                }

                override fun onSessionStarting(session: CastSession) = Unit

                override fun onSessionEnding(session: CastSession) = Unit

                override fun onSessionResuming(
                    session: CastSession,
                    sessionId: String,
                ) = Unit

                override fun onSessionResumeFailed(
                    session: CastSession,
                    error: Int,
                ) = Unit

                override fun onSessionSuspended(
                    session: CastSession,
                    reason: Int,
                ) = Unit
            }
        sessionListener = listener
        runCatching { context.sessionManager.addSessionManagerListener(listener, CastSession::class.java) }
            .onFailure { Log.w(TAG, "Could not watch cast sessions: ${it.message}") }
    }

    // ── Discovery ──────────────────────────────────────────────────────────────

    /** Asks Play services for the Cast devices on this network and keeps [devices] up to date. */
    fun startScan(context: Context) {
        val appContext = context.applicationContext
        this.appContext = appContext
        val cast = castContextOf(appContext)
        if (cast == null) {
            _diagnostics.value =
                CastDiagnostics(
                    playServices = playServicesLabel(appContext),
                    castState = "unavailable",
                    routesSeen = 0,
                    routesMatched = 0,
                    error = "Google Cast could not start on this phone",
                )
            return
        }
        val mediaRouter = MediaRouter.getInstance(appContext)
        router = mediaRouter
        val routeSelector: MediaRouteSelector = selector ?: cast.mergedSelector?.also { selector = it } ?: return
        routeCallback?.let { mediaRouter.removeCallback(it) }
        _devices.value = emptyList()
        val callback =
            object : MediaRouter.Callback() {
                override fun onRouteAdded(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = publish(router, cast)

                override fun onRouteRemoved(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = publish(router, cast)

                override fun onRouteChanged(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = publish(router, cast)

                override fun onRouteSelected(
                    router: MediaRouter,
                    route: MediaRouter.RouteInfo,
                ) = publish(router, cast)
            }
        routeCallback = callback
        runCatching {
            mediaRouter.addCallback(routeSelector, callback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        }.onFailure { Log.w(TAG, "Cast discovery could not start: ${it.message}") }
        _isScanning.value = true
        publish(mediaRouter, cast)
    }

    fun stopScan() {
        val mediaRouter = router ?: return
        routeCallback?.let { mediaRouter.removeCallback(it) }
        routeCallback = null
        _isScanning.value = false
    }

    private fun publish(
        mediaRouter: MediaRouter,
        cast: CastContext,
    ) {
        val routeSelector = selector ?: return
        val routes = mediaRouter.routes
        val matched =
            routes.filter {
                it.matchesSelector(routeSelector) && it.playbackType == MediaRouter.RouteInfo.PLAYBACK_TYPE_REMOTE
            }
        val context = appContext ?: return
        _devices.value =
            matched.map { route ->
                ChromecastTarget(
                    id = route.id,
                    name = route.name,
                    detail = route.description?.toString()?.takeIf { it.isNotBlank() && it != route.name },
                )
            }
        _diagnostics.value =
            CastDiagnostics(
                playServices = playServicesLabel(context),
                castState = castStateLabel(cast),
                routesSeen = routes.size,
                routesMatched = matched.size,
            )
    }

    /** "available", or why Play services cannot run the Cast sender on this phone. */
    private fun playServicesLabel(context: Context): String {
        val code =
            runCatching { GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) }
                .getOrDefault(ConnectionResult.SERVICE_INVALID)
        return when (code) {
            ConnectionResult.SUCCESS -> "available"
            ConnectionResult.SERVICE_MISSING -> "missing"
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED -> "out of date"
            ConnectionResult.SERVICE_DISABLED -> "disabled"
            ConnectionResult.SERVICE_INVALID -> "invalid"
            else -> "error $code"
        }
    }

    private fun castStateLabel(cast: CastContext): String =
        when (cast.castState) {
            CastState.NO_DEVICES_AVAILABLE -> "no devices"
            CastState.NOT_CONNECTED -> "devices found"
            CastState.CONNECTING -> "connecting"
            CastState.CONNECTED -> "connected"
            else -> "unknown"
        }

    // ── Playback ───────────────────────────────────────────────────────────────

    /**
     * Opens a session on [target] and plays the first [sources] entry it accepts, falling through to
     * the next one when the device fails to start.
     *
     * @return false when the device is gone or nothing could be handed to it.
     */
    fun cast(
        context: Context,
        target: ChromecastTarget,
        sources: List<CastSource>,
        title: String,
        onStarted: () -> Unit = {},
        onFailed: (CastFailure) -> Unit = {},
    ): Boolean {
        val cast = castContextOf(context) ?: return false
        if (sources.isEmpty()) return false
        val mediaRouter = router ?: MediaRouter.getInstance(context.applicationContext).also { router = it }
        val route = mediaRouter.routes.firstOrNull { it.id == target.id } ?: return false
        castJob?.cancel()
        castJob =
            scope.launch {
                runCatching { mediaRouter.selectRoute(route) }
                val session = awaitSession(cast)
                if (session == null) {
                    Log.w(TAG, "Cast session did not connect")
                    onFailed(CastFailure("The TV did not accept the connection", CastStartPolicy.Outcome.TV_NEVER_FETCHED))
                    return@launch
                }
                _connectedName.value = session.castDevice?.friendlyName ?: target.name
                val client = session.remoteMediaClient
                if (client == null) {
                    Log.w(TAG, "No media client on the cast session")
                    onFailed(CastFailure("The TV did not offer a player", CastStartPolicy.Outcome.TV_COULD_NOT_PLAY))
                    return@launch
                }
                var lastOutcome = CastStartPolicy.Outcome.TV_NEVER_FETCHED
                for (source in sources) {
                    // Both lines carry the URL: the diagnostics log is what he can copy out of the app
                    // (Settings > Diagnostics) when a receiver opens its session and plays nothing.
                    Log.i(TAG, "Loading on ${target.name}: ${source.contentType} ${source.url}")
                    PlayerDiagnostics.logWarning(TAG, "cast load ${source.contentType} ${source.url}")
                    load(client, source, title)
                    if (awaitPlayback(client, source)) {
                        onStarted()
                        return@launch
                    }
                    // Did the receiver even fetch this source from this phone? A receiver that never
                    // asked has a network problem; one that asked and stayed on its logo cannot play
                    // the stream, which is what the viewer is told.
                    lastOutcome = CastStartPolicy.outcome(playing = false, receiverFetched = wasFetched(source))
                    Log.w(
                        TAG,
                        "Receiver did not start ${source.contentType} ${source.url} (${lastOutcome.name.lowercase()}), " +
                            "trying the next source",
                    )
                }
                Log.w(TAG, "Nothing played on ${target.name}, last source ${sources.lastOrNull()?.url}")
                PlayerDiagnostics.logWarning(
                    TAG,
                    "Nothing played on ${target.name} (${lastOutcome.name.lowercase()}), last source ${sources.lastOrNull()?.url}",
                )
                onFailed(CastFailure("The TV did not start playing", lastOutcome))
            }
        return true
    }

    fun pause() {
        runCatching { client()?.pause() }
    }

    fun resume() {
        runCatching { client()?.play() }
    }

    fun seekTo(positionMs: Long) {
        runCatching { client()?.seek(MediaSeekOptions.Builder().setPosition(positionMs).build()) }
    }

    /** Stops playback and closes the session, so the TV goes back to its home screen. */
    fun stop() {
        castJob?.cancel()
        castJob = null
        val cast = castContext
        if (cast != null) {
            runCatching { cast.sessionManager.currentCastSession?.remoteMediaClient?.stop() }
            runCatching { cast.sessionManager.endCurrentSession(true) }
        }
        _connectedName.value = null
    }

    private fun client(): RemoteMediaClient? = castContext?.sessionManager?.currentCastSession?.remoteMediaClient

    private suspend fun awaitSession(cast: CastContext): CastSession? =
        withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            var session = cast.sessionManager.currentCastSession
            while (session?.isConnected != true) {
                delay(250)
                session = cast.sessionManager.currentCastSession
            }
            session
        }

    private fun load(
        client: RemoteMediaClient,
        source: CastSource,
        title: String,
    ) {
        val metadata =
            MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                putString(MediaMetadata.KEY_TITLE, title)
            }
        val info =
            MediaInfo
                .Builder(source.url)
                .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(source.contentType)
                .setMetadata(metadata)
                .build()
        runCatching { client.load(MediaLoadRequestData.Builder().setMediaInfo(info).build()) }
            .onFailure { Log.w(TAG, "Load failed: ${it.message}") }
    }

    /** Whether this phone's proxy was asked for [source], which a receiver that reached us will have done. */
    private fun wasFetched(source: CastSource): Boolean = runCatching { StreamProxyServer.getInstance().fetches(source.url) > 0 }.getOrDefault(false)

    /**
     * Waits for the receiver to report PLAYING, which is the only state that means the video is on
     * the TV. BUFFERING is the receiver's logo screen, and a receiver that stays there has either
     * not reached this phone or cannot play what it fetched; both are reported as a failure now.
     */
    private suspend fun awaitPlayback(
        client: RemoteMediaClient,
        source: CastSource,
    ): Boolean =
        withTimeoutOrNull(CastStartPolicy.FETCHING_WAIT_MS + 5_000L) {
            var playing = false
            var stop = false
            val startedAt = SystemClock.elapsedRealtime()
            while (!stop) {
                val state = client.playerState
                playing = state == MediaStatus.PLAYER_STATE_PLAYING
                val buffering = state == MediaStatus.PLAYER_STATE_BUFFERING
                val errored =
                    state == MediaStatus.PLAYER_STATE_IDLE && client.idleReason == MediaStatus.IDLE_REASON_ERROR
                stop =
                    errored ||
                    !CastStartPolicy.keepWaiting(
                        elapsedMs = SystemClock.elapsedRealtime() - startedAt,
                        playing = playing,
                        buffering = buffering,
                        receiverFetched = wasFetched(source),
                    )
                if (!stop) delay(500)
            }
            playing
        } ?: false
}
