package io.github.aedev.flow.ui.screens.music

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import io.github.aedev.flow.data.model.toMusicTrack
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.ui.components.layout.topbar.FlowTopBar
import kotlinx.coroutines.flow.map

/** "1:05" or "1:02:03" for a position in milliseconds. */
internal fun formatClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Where a song stopped: "Stopped at 1:05 of 3:40", or just the length when it was never started. */
internal fun stoppedAtText(
    positionMs: Long,
    durationMs: Long,
): String =
    when {
        positionMs <= 0L && durationMs > 0L -> "Length ${formatClock(durationMs)}"
        durationMs > 0L && positionMs >= durationMs - 1000L -> "Played to the end (${formatClock(durationMs)})"
        durationMs > 0L -> "Stopped at ${formatClock(positionMs)} of ${formatClock(durationMs)}"
        positionMs > 0L -> "Stopped at ${formatClock(positionMs)}"
        else -> ""
    }

/** Where Resume starts: the stop place, or 0 when the song never started or already ended. */
internal fun resumeStartMs(
    positionMs: Long,
    durationMs: Long,
): Long =
    when {
        positionMs < 1000L -> 0L
        durationMs > 0L && positionMs >= durationMs - 1000L -> 0L
        else -> positionMs
    }

/** Music rows of the history, newest first; videos and shorts never appear here. */
internal fun musicOnly(entries: List<VideoHistoryEntry>): List<VideoHistoryEntry> =
    entries.filter { it.isMusic && !it.isLocal }.sortedByDescending { it.timestamp }

/** The Music tab's "last played" card: the song, where it stopped, and a way back into it. */
@Composable
internal fun MusicLastPlayedCard(
    onResume: (MusicTrack, Long) -> Unit,
    onHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val history = remember(context) { ViewHistory.getInstance(context) }
    val last by remember(history) { history.getMusicHistoryFlow().map { musicOnly(it).firstOrNull() } }
        .collectAsStateWithLifecycle(initialValue = null)
    val entry = last ?: return
    Card(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Last played", style = MaterialTheme.typography.labelMedium)
            Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(entry.channelName, stoppedAtText(entry.position, entry.duration)).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val startAt = resumeStartMs(entry.position, entry.duration)
                TextButton(onClick = { onResume(entry.toMusicTrack(), startAt) }) {
                    Text(if (startAt > 0L) "Resume" else "Play again")
                }
                TextButton(onClick = onHistory) { Text("Music history") }
            }
        }
    }
}

/** Music history on its own page: only songs, newest first, with where each one stopped. */
@Composable
fun MusicHistoryScreen(
    onBack: () -> Unit,
    onSongClick: (MusicTrack, List<MusicTrack>) -> Unit,
) {
    val context = LocalContext.current
    val history = remember(context) { ViewHistory.getInstance(context) }
    val entries by remember(history) { history.getMusicHistoryFlow().map(::musicOnly) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    Scaffold(
        topBar = { FlowTopBar(title = "Music history", onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (entries.isEmpty()) {
            Text("No music played yet.", modifier = Modifier.padding(padding).padding(16.dp))
        } else {
            val queue = remember(entries) { entries.map { it.toMusicTrack() } }
            LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding)) {
                items(entries, key = { it.videoId }) { entry ->
                    ListItem(
                        modifier = Modifier.clickable { onSongClick(entry.toMusicTrack(), queue) },
                        headlineContent = { Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            val when_ = DateUtils.getRelativeTimeSpanString(entry.timestamp).toString()
                            Text(
                                listOf(entry.channelName, stoppedAtText(entry.position, entry.duration), when_)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · "),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}
