package io.github.aedev.flow.ui.components.videoplayer.info

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.account.AiSummary
import io.github.aedev.flow.data.transcript.TranscriptCue
import io.github.aedev.flow.ui.components.videoplayer.sheet.summarizeTranscript

/** The Summary button's result: a free AI summary of the video's captions, with an on-device fallback. */
@Composable
internal fun VideoSummaryDialog(
    videoId: String,
    title: String,
    hasCaptions: Boolean,
    cues: List<TranscriptCue>,
    isLoadingCaptions: Boolean,
    onDismiss: () -> Unit,
) {
    var text by remember(videoId) { mutableStateOf(AiSummary.cached(videoId)) }
    var note by remember(videoId) { mutableStateOf<String?>(null) }
    var failed by remember(videoId) { mutableStateOf(false) }

    LaunchedEffect(videoId, cues.size) {
        if (text != null || cues.isEmpty()) return@LaunchedEffect
        val result = AiSummary.summarize(videoId, title, cues)
        val ai = result.getOrNull()
        if (ai != null) {
            text = ai
        } else {
            val local = summarizeTranscript(cues)
            if (local.points.isNotEmpty()) {
                text = local.points.joinToString("\n") { "\u2022 " + it.text }
                note = "The free AI service did not answer, so these are key passages picked on your phone."
            } else {
                failed = true
            }
        }
    }

    val status =
        when {
            text != null -> null
            !hasCaptions -> "This video has no captions, so there is nothing to summarize."
            failed -> "Could not summarize this video. Try again later."
            isLoadingCaptions || cues.isEmpty() -> "Reading captions..."
            else -> "Summarizing with a free AI..."
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
        title = { Text("Summary") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (status != null) {
                    Text(text = status, style = MaterialTheme.typography.bodyMedium)
                } else {
                    SelectionContainer { Text(text = text.orEmpty(), style = MaterialTheme.typography.bodyMedium) }
                    Text(
                        text = note ?: "Made by a free AI service from this video's captions, which are sent to it. It can make mistakes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
    )
}
