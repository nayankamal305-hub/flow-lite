package io.github.aedev.flow.ui.components.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ScreenShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.player.cast.CastDiagnostics
import io.github.aedev.flow.player.cast.CastFinderResult
import io.github.aedev.flow.player.cast.CastRoutePolicy
import io.github.aedev.flow.player.cast.ChromecastTarget
import io.github.aedev.flow.player.cast.DialTarget
import io.github.aedev.flow.player.dlna.DlnaDevice

/**
 * The screens on this network a video can play on:
 *  - Cast devices, which play the video from this phone,
 *  - DLNA renderers, which do the same over UPnP,
 *  - TVs that only run their own YouTube app, which Flow can ask to open over DIAL.
 *
 * Mirroring comes first and is always offered: it is the one route that plays a video on a TV with no
 * receiver inside it, and the TV shows a copy of this phone's screen rather than YouTube's player.
 *
 * When nothing is found the dialog says what was actually checked, so an empty list is not the only
 * thing the viewer sees.
 */
@Composable
fun CastTargetPickerDialog(
    castDevices: List<ChromecastTarget>,
    dlnaDevices: List<DlnaDevice>,
    dialDevices: List<DialTarget>,
    diagnostics: CastDiagnostics?,
    isSearching: Boolean,
    isCasting: Boolean,
    castingTo: String?,
    title: String,
    /** The group's other Flow devices, listed above the cast receivers. */
    flowTargets: List<FlowCastTarget> = emptyList(),
    onFlowTarget: (FlowCastTarget) -> Unit = {},
    /** What to say when no device of the group is listed: where to link a TV, or that they are still being found. */
    flowHint: FlowCastHint? = null,
    /** Asks the group's devices to be looked for again now, without multicast discovery. */
    onFlowLook: () -> Unit = {},
    onCastDeviceSelected: (ChromecastTarget) -> Unit,
    onDlnaDeviceSelected: (DlnaDevice) -> Unit,
    onDialDeviceSelected: (DialTarget) -> Unit,
    onMirrorSelected: () -> Unit,
    onStopCasting: () -> Unit,
    onDismiss: () -> Unit,
) {
    val found = castDevices.isNotEmpty() || dlnaDevices.isNotEmpty() || dialDevices.isNotEmpty()
    FlowAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text =
                        stringResource(
                            if (isCasting) R.string.cast_connected else R.string.cast_pick_device,
                        ),
                )
                if (isSearching) {
                    Spacer(Modifier.width(8.dp))
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                }
            }
        },
        text = {
            Column {
                when {
                    isCasting -> {
                        Text(
                            text = stringResource(R.string.dlna_now_casting, castingTo ?: title),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    else -> {
                        // A TV running Flow first: it fetches the video itself, so there is no receiver
                        // to fall back on and no ad in the way. Everything below is the older routes.
                        if (flowTargets.isNotEmpty()) {
                            Text(
                                text = stringResource(R.string.cast_flow_section),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            flowTargets.forEach { target ->
                                CastTargetRow(
                                    name = target.name,
                                    kind =
                                        stringResource(
                                            when {
                                                target.playing -> R.string.cast_flow_playing
                                                target.ready -> R.string.cast_flow_ready
                                                else -> R.string.cast_flow_offline
                                            },
                                        ),
                                    icon = Icons.Outlined.Devices,
                                    onClick = { onFlowTarget(target) },
                                )
                            }
                            HorizontalDivider()
                        }
                        CastTargetRow(
                            name = stringResource(R.string.cast_mirror_screen),
                            kind = stringResource(R.string.cast_mirror_screen_detail),
                            icon = Icons.Rounded.ScreenShare,
                            onClick = onMirrorSelected,
                        )
                        HorizontalDivider()
                        if (!found) {
                            Text(
                                text = stringResource(if (isSearching) R.string.cast_searching else R.string.cast_no_devices),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.cast_same_wifi_hint),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (found) {
                            LazyColumn {
                                items(castDevices, key = { "cast-${it.id}" }) { device ->
                                    CastTargetRow(
                                        name = device.name,
                                        kind = stringResource(R.string.cast_kind_chromecast),
                                        icon = Icons.Rounded.Cast,
                                        onClick = { onCastDeviceSelected(device) },
                                    )
                                    HorizontalDivider()
                                }
                                items(dlnaDevices, key = { "dlna-${it.usn}" }) { device ->
                                    CastTargetRow(
                                        name = device.friendlyName,
                                        kind = stringResource(R.string.cast_kind_dlna),
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onDlnaDeviceSelected(device) },
                                    )
                                    HorizontalDivider()
                                }
                                items(dialDevices, key = { "dial-${it.id}" }) { device ->
                                    CastTargetRow(
                                        name = device.name,
                                        kind = stringResource(R.string.cast_kind_dial),
                                        icon = Icons.Rounded.PlayArrow,
                                        onClick = { onDialDeviceSelected(device) },
                                    )
                                    HorizontalDivider()
                                }
                            }
                        }
                        diagnostics?.let { report ->
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text =
                                    stringResource(
                                        R.string.cast_diagnostics,
                                        report.playServices,
                                        report.castState,
                                        report.routesMatched,
                                        dlnaDevices.size,
                                        dialDevices.size,
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            report.error?.let { problem ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = problem,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        if (flowTargets.isEmpty() && flowHint != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text =
                                    stringResource(
                                        when (flowHint) {
                                            FlowCastHint.LINK -> R.string.cast_flow_setup
                                            FlowCastHint.NO_DEVICES -> R.string.cast_flow_none
                                        },
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (flowHint == FlowCastHint.NO_DEVICES) {
                                TextButton(onClick = onFlowLook) { Text(stringResource(R.string.cast_flow_look)) }
                            }
                        }
                        if (dialDevices.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            val tvAppOnly =
                                CastRoutePolicy.result(
                                    castCount = castDevices.size,
                                    dlnaCount = dlnaDevices.size,
                                    tvAppCount = dialDevices.size,
                                ) == CastFinderResult.TV_APP_ONLY
                            Text(
                                text =
                                    stringResource(
                                        if (tvAppOnly) R.string.cast_tv_app_only else R.string.cast_dial_hint,
                                    ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isCasting) {
                TextButton(onClick = onStopCasting) {
                    Text(stringResource(R.string.dlna_stop_casting))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun CastTargetRow(
    name: String,
    kind: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(text = name, style = MaterialTheme.typography.bodyMedium)
            Text(text = kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
