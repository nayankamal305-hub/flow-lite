package io.github.aedev.flow.ui.components.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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

/** Home's "Last played" row: the newest videos as thumbnail cards with where each stopped, whatever the progress. */
@Composable
fun VideoLastPlayedRow(
    onResume: (VideoHistoryEntry) -> Unit,
    onSeeAll: () -> Unit,
    cardWidth: androidx.compose.ui.unit.Dp = ContinueWatchingShelfDefaults.CardWidth,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val history = remember(context) { ViewHistory.getInstance(context) }
    val recent by remember(history) { history.getVideoHistoryFlow().map(::recentVideos) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    ContinueWatchingShelf(
        entries = recent,
        onVideoClick = { id -> recent.firstOrNull { it.videoId == id }?.let(onResume) },
        onSeeAllClick = onSeeAll,
        cardWidth = cardWidth,
        title = "Last played",
        modifier = modifier,
    )
}

/** Up to 10 newest real videos (no songs, shorts or device files). */
internal fun recentVideos(entries: List<VideoHistoryEntry>): List<VideoHistoryEntry> =
    entries.filter { !it.isMusic && !it.isShort && !it.isLocal }.sortedByDescending { it.timestamp }.take(10)
