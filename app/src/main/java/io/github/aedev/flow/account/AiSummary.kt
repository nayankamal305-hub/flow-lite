package io.github.aedev.flow.account

import io.github.aedev.flow.data.transcript.TranscriptCue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/**
 * Video summary through Pollinations' anonymous text endpoint: no account, no key in the app. The
 * video's caption text is sent to that service. Results are kept in memory so a video is asked once.
 */
object AiSummary {
    private const val ENDPOINT = "https://text.pollinations.ai/openai"
    private const val MAX_CHARS = 12_000
    private val cache = ConcurrentHashMap<String, String>()

    private val lock = Mutex()

    fun cached(videoId: String): String? = cache[videoId]

    suspend fun summarize(
        videoId: String,
        title: String,
        cues: List<TranscriptCue>,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            cache[videoId]?.let { return@withContext Result.success(it) }
            lock.withLock {
            cache[videoId]?.let { return@withLock Result.success(it) }
            runCatching {
                val text = transcriptText(cues)
                require(text.length > 200) { "Not enough captions" }
                val prompt =
                    "Summarize this YouTube video from its captions. Always write the answer in English, even if the captions are in another language. Give a one line TL;DR, then 5 to 8 short bullet points " +
                        "with the key ideas in order. Use simple English. Do not invent facts that are not in the captions.\n\n" +
                        "Title: $title\n\nCaptions:\n$text"
                val body =
                    JSONObject()
                        .put("model", "openai-fast")
                        .put("max_tokens", 700)
                        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                        .toString()
                val conn = URL(ENDPOINT).openConnection() as HttpURLConnection
                try {
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 60_000
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.outputStream.use { it.write(body.toByteArray()) }
                    val code = conn.responseCode
                    if (code !in 200..299) error("AI service answered $code")
                    val resp = conn.inputStream.bufferedReader().use { it.readText() }
                    val out =
                        JSONObject(resp)
                            .getJSONArray("choices")
                            .getJSONObject(0)
                            .getJSONObject("message")
                            .getString("content")
                            .trim()
                    require(out.isNotBlank()) { "Empty answer" }
                    cache[videoId] = out
                    out
                } finally {
                    conn.disconnect()
                }
            }
            }
        }

    /** The captions as plain text, thinned evenly if the video is long so the whole video is still covered. */
    private fun transcriptText(cues: List<TranscriptCue>): String {
        val full = cues.joinToString(" ") { it.text.replace('\n', ' ').trim() }
        if (full.length <= MAX_CHARS) return full
        val chunk = 400
        val chunks = MAX_CHARS / chunk
        val sb = StringBuilder()
        for (i in 0 until chunks) {
            val from = (i * (full.length.toDouble() / chunks)).toInt()
            sb.append(full, from, minOf(full.length, from + chunk)).append(" ... ")
        }
        return sb.toString()
    }
}
