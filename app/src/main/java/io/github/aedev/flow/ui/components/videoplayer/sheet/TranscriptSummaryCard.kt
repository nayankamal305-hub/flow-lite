package io.github.aedev.flow.ui.components.videoplayer.sheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.data.transcript.TranscriptCue
import io.github.aedev.flow.utils.formatDurationMillis
import kotlin.math.ln
import kotlin.math.sqrt

/** One picked passage of the video and where it starts. */
internal data class SummaryPoint(
    val startMs: Long,
    val text: String,
)

internal data class TranscriptSummary(
    val keywords: List<String>,
    val points: List<SummaryPoint>,
)

private const val SEGMENT_MS = 25_000L
private const val MAX_POINTS = 6
private val WORD = Regex("[\\p{L}\\p{N}']+")

/**
 * A summary built on the phone from the captions the video already has: the passages that carry the
 * most distinctive words are picked and shown in time order. Nothing is sent anywhere, and there is
 * no model to download. It selects what was said; it does not rewrite it.
 */
internal fun summarizeTranscript(cues: List<TranscriptCue>): TranscriptSummary {
    if (cues.size < 8) return TranscriptSummary(emptyList(), emptyList())
    // Group lines into ~25 second passages.
    val segments = ArrayList<Pair<Long, String>>()
    var start = cues.first().startMs
    val sb = StringBuilder()
    for (c in cues) {
        if (c.startMs - start >= SEGMENT_MS && sb.isNotEmpty()) {
            segments.add(start to sb.toString().trim())
            sb.clear()
            start = c.startMs
        }
        sb.append(c.text.replace('\n', ' ')).append(' ')
    }
    if (sb.isNotBlank()) segments.add(start to sb.toString().trim())
    if (segments.size < 3) return TranscriptSummary(emptyList(), emptyList())

    val tokens = segments.map { (_, t) -> WORD.findAll(t.lowercase()).map { it.value }.filter { it.length >= 4 }.toList() }
    val df = HashMap<String, Int>()
    tokens.forEach { ws -> ws.toSet().forEach { df[it] = (df[it] ?: 0) + 1 } }
    val n = segments.size.toDouble()
    val tf = HashMap<String, Int>()
    tokens.forEach { ws -> ws.forEach { tf[it] = (tf[it] ?: 0) + 1 } }
    // Words in nearly every passage (fillers, the video's own topic word said constantly) carry little.
    fun weight(w: String): Double {
        val d = df[w] ?: return 0.0
        return (tf[w] ?: 0) * ln(1.0 + n / d) * (if (d > n * 0.6) 0.2 else 1.0)
    }

    val scores =
        tokens.map { ws ->
            val uniq = ws.toSet()
            if (uniq.isEmpty()) 0.0 else uniq.sumOf { weight(it) } / sqrt(uniq.size.toDouble() + 8.0)
        }
    val want = (segments.size / 10).coerceIn(4, MAX_POINTS)
    val chosen = ArrayList<Int>()
    for (i in scores.indices.sortedByDescending { scores[it] }) {
        if (chosen.size >= want) break
        val a = tokens[i].toSet()
        val similar =
            chosen.any { j ->
                val b = tokens[j].toSet()
                val inter = a.intersect(b).size.toDouble()
                val union = a.union(b).size.toDouble()
                union > 0 && inter / union > 0.35
            }
        // Skip the very first and last stretch only when better ones exist: intros and sign-offs score high on filler.
        if (!similar) chosen.add(i)
    }
    val points =
        chosen.sorted().map { i ->
            val (ms, text) = segments[i]
            SummaryPoint(ms, text.take(220).trimEnd() + if (text.length > 220) "..." else "")
        }
    val keywords = tf.keys.filter { (df[it] ?: 0) in 2..(n * 0.6).toInt().coerceAtLeast(2) }.sortedByDescending { weight(it) }.take(6)
    return TranscriptSummary(keywords, points)
}

@Composable
internal fun TranscriptSummaryCard(
    cues: List<TranscriptCue>,
    onSeekMs: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = TranscriptHorizontalPadding, vertical = 2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = "Summary", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
            Text(
                text = if (expanded) "Hide" else "Show",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (expanded) {
            val summary = remember(cues) { summarizeTranscript(cues) }
            if (summary.points.isEmpty()) {
                Text(
                    text = "Not enough captions to summarize this video.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (summary.keywords.isNotEmpty()) {
                    Text(
                        text = summary.keywords.joinToString("  \u2022  "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                summary.points.forEach { p ->
                    Text(
                        text = formatDurationMillis(p.startMs) + "  " + p.text,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().clickable { onSeekMs(p.startMs) }.padding(vertical = 4.dp),
                    )
                }
                Text(
                    text = "Picked from the captions on your phone. Tap a line to jump there.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                )
            }
        }
    }
}
