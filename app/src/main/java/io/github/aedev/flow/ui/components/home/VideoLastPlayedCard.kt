package io.github.aedev.flow.ui.components.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.data.local.VideoHistoryEntry
import io.github.aedev.flow.data.local.ViewHistory
import kotlinx.coroutines.flow.map

/** "1:05" or "1:02:03" for a position in milliseconds. */
internal fun formatVideoClock(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** The newest video (not a song, short or device file), whatever its progress. */
internal fun lastPlayedVideo(entries: List<VideoHistoryEntry>): VideoHistoryEntry? =
    entries.filter { !it.isMusic && !it.isShort && !it.isLocal }.maxByOrNull { it.timestamp }

/** Home's "last played" card: the video, where it stopped, and a way back into it. */
@Composable
fun VideoLastPlayedCard(
    onResume: (VideoHistoryEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val history = remember(context) { ViewHistory.getInstance(context) }
    val last by remember(history) { history.getVideoHistoryFlow().map(::lastPlayedVideo) }
        .collectAsStateWithLifecycle(initialValue = null)
    val entry = last ?: return
    val stop =
        when {
            entry.position < 1000L -> ""
            entry.duration > 0L -> "Stopped at ${formatVideoClock(entry.position)} of ${formatVideoClock(entry.duration)}"
            else -> "Stopped at ${formatVideoClock(entry.position)}"
        }
    Card(modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Last played", style = MaterialTheme.typography.labelMedium)
            Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(entry.channelName, stop).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { onResume(entry) }) { Text(if (entry.position >= 1000L) "Resume" else "Play") }
        }
    }
}
