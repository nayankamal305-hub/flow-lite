package io.github.aedev.flow.ui.components.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.player.cast.CastFailure
import io.github.aedev.flow.player.cast.CastStartPolicy

/**
 * What the TV did, said plainly, with the route that does play on that TV.
 *
 * A toast was all the viewer got before: the phone had already stopped playing and the TV sat on its
 * Cast logo, so the screen said nothing about what to do next.
 */
@Composable
fun CastProblemDialog(
    failure: CastFailure,
    onMirror: () -> Unit,
    onDismiss: () -> Unit,
) {
    FlowAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cast_problem_title)) },
        text = {
            Column {
                Text(
                    text =
                        stringResource(
                            when (failure.outcome) {
                                CastStartPolicy.Outcome.TV_NEVER_FETCHED -> R.string.cast_problem_never_fetched
                                else -> R.string.cast_problem_could_not_play
                            },
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.cast_problem_mirror_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onMirror) { Text(stringResource(R.string.cast_mirror_screen)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/**
 * How to put this phone's screen on a TV that cannot be handed a video: Smart View on a Samsung
 * phone, Cast screen elsewhere, with the TV left waiting for the phone.
 */
@Composable
fun MirroringHelpDialog(
    settingsAvailable: Boolean,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    FlowAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mirror_help_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.mirror_help_why),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.mirror_help_steps),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            if (settingsAvailable) {
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.mirror_help_open_settings))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        },
    )
}
