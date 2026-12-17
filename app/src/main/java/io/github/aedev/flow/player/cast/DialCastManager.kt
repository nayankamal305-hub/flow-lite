package io.github.aedev.flow.player.cast

import android.content.Context
import android.net.wifi.WifiManager
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.MulticastSocket
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.TimeUnit

/** A TV that runs its own YouTube app and answers DIAL, the way the YouTube phone app casts to it. */
data class DialTarget(
    val id: String,
    val name: String,
    val appUrl: String,
)

/**
 * DIAL discovery and launch.
 *
 * Plenty of smart TVs have no Chromecast inside them but still appear in the YouTube app's device
 * list, because YouTube launches the TV's own app over DIAL. Flow cannot stream to those TVs, but it
 * can ask the TV to open the same video, which is what the YouTube app itself does there.
 *
 * Protocol: SSDP search for the DIAL service, read the device description for its name, then POST
 * `v=<videoId>` to `<Application-URL>YouTube`.
 */
object DialCastManager {
    private const val TAG = "DialCastManager"
    private const val SSDP_ADDR = "239.255.255.250"
    private const val SSDP_PORT = 1900
    private const val SEARCH_MS = 5_000L
    private const val SEARCH_ST = "urn:dial-multiscreen-org:service:dial:1"

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val http =
        OkHttpClient
            .Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()

    private val _devices = MutableStateFlow<List<DialTarget>>(emptyList())
    val devices: StateFlow<List<DialTarget>> = _devices.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    fun startSearch(context: Context) {
        searchJob?.cancel()
        _devices.value = emptyList()
        val appContext = context.applicationContext
        searchJob =
            scope.launch {
                _isSearching.value = true
                val lock = acquireMulticastLock(appContext)
                try {
                    search(::add)
                } finally {
                    runCatching { lock?.takeIf { it.isHeld }?.release() }
                    _isSearching.value = false
                }
            }
    }

    fun stopSearch() {
        searchJob?.cancel()
        searchJob = null
        _isSearching.value = false
    }

    private fun add(device: DialTarget) {
        val current = _devices.value.toMutableList()
        if (current.none { it.id == device.id }) {
            current.add(device)
            _devices.value = current
        }
    }

    /** Opens [videoId] in [target]'s own YouTube app. False when the TV refused or could not be reached. */
    fun play(
        videoId: String,
        target: DialTarget,
    ): Boolean =
        runCatching {
            val body = "v=$videoId".toRequestBody("text/plain; charset=utf-8".toMediaType())
            http
                .newCall(Request.Builder().url(target.appUrl + "YouTube").post(body).build())
                .execute()
                .use { response ->
                    Log.i(TAG, "DIAL launch on ${target.name}: HTTP ${response.code}")
                    response.code in 200..299
                }
        }.onFailure { Log.w(TAG, "DIAL launch failed: ${it.message}") }
            .getOrDefault(false)

    private fun acquireMulticastLock(context: Context): WifiManager.MulticastLock? =
        runCatching {
            val manager = context.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
            manager.createMulticastLock("flow_dial_search").also {
                it.setReferenceCounted(false)
                it.acquire()
            }
        }.getOrNull()

    private fun search(onFound: (DialTarget) -> Unit) {
        val socket = runCatching { MulticastSocket(0) }.getOrNull() ?: return
        try {
            socket.soTimeout = 500
            val group = InetAddress.getByName(SSDP_ADDR)
            val query =
                buildString {
                    append("M-SEARCH * HTTP/1.1\r\n")
                    append("HOST: $SSDP_ADDR:$SSDP_PORT\r\n")
                    append("MAN: \"ssdp:discover\"\r\n")
                    append("MX: 3\r\n")
                    append("ST: $SEARCH_ST\r\n\r\n")
                }.toByteArray(Charsets.UTF_8)
            val started = SystemClock.elapsedRealtime()
            var rounds = 0
            val buffer = ByteArray(4096)
            while (SystemClock.elapsedRealtime() - started < SEARCH_MS) {
                if (rounds < 3 && SystemClock.elapsedRealtime() - started >= rounds * 1_000L) {
                    runCatching { socket.send(DatagramPacket(query, query.size, group, SSDP_PORT)) }
                    rounds++
                }
                val packet = DatagramPacket(buffer, buffer.size)
                val answer =
                    try {
                        socket.receive(packet)
                        String(packet.data, 0, packet.length, Charsets.UTF_8)
                    } catch (_: SocketTimeoutException) {
                        null
                    }
                if (answer == null) continue
                val location = header(answer, "location") ?: continue
                val appUrl = header(answer, "application-url")
                scope.launch { resolve(location, appUrl)?.let(onFound) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "DIAL search failed: ${e.message}")
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun header(
        response: String,
        name: String,
    ): String? =
        response
            .lineSequence()
            .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
            ?.substringAfter(":")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }

    private fun resolve(
        location: String,
        appUrl: String?,
    ): DialTarget? =
        runCatching {
            val xml =
                http
                    .newCall(Request.Builder().url(location).build())
                    .execute()
                    .use { it.body?.string().orEmpty() }
            var name: String? = null
            var base: String? = null
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(xml.reader())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    when (parser.name.lowercase()) {
                        "friendlyname" -> if (parser.next() == XmlPullParser.TEXT) name = parser.text.trim()
                        "urlbase" -> if (parser.next() == XmlPullParser.TEXT) base = parser.text.trim()
                    }
                }
                event = parser.next()
            }
            val resolved =
                appUrl
                    ?: base?.let { if (it.endsWith("/")) "$it/apps/" else "$it/apps/" }
                    ?: URI(location).resolve("/apps/").toString()
            DialTarget(
                id = location,
                name = name?.takeIf { it.isNotBlank() } ?: (URI(location).host ?: location),
                appUrl = if (resolved.endsWith("/")) resolved else "$resolved/",
            )
        }.onFailure { Log.w(TAG, "DIAL description failed for $location: ${it.message}") }
            .getOrNull()
}
