package io.github.aedev.flow.ui.screens.player.dialogs

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.cast.CastFailure
import io.github.aedev.flow.player.cast.ChromecastManager
import io.github.aedev.flow.player.cast.ChromecastSource
import io.github.aedev.flow.player.cast.DialCastManager
import io.github.aedev.flow.player.cast.ScreenMirroring
import io.github.aedev.flow.player.dlna.DlnaCastManager
import io.github.aedev.flow.player.state.EnhancedPlayerState
import io.github.aedev.flow.ui.components.shared.CastProblemDialog
import io.github.aedev.flow.ui.components.shared.CastTargetPickerDialog
import io.github.aedev.flow.ui.components.shared.MirroringHelpDialog
import io.github.aedev.flow.ui.screens.player.VideoPlayerViewModel
import io.github.aedev.flow.ui.screens.player.state.PlayerScreenState
import io.github.aedev.flow.ui.screens.player.state.PlayerSheet
import io.github.aedev.flow.ui.screens.player.state.VideoPlayerPreferencesState
import io.github.aedev.flow.ui.screens.player.state.VideoPlayerUiState
import io.github.aedev.flow.ui.screens.playon.LocalPlayOn
import io.github.aedev.flow.ui.screens.playon.PlayOnDevice
import io.github.aedev.flow.ui.screens.playon.flowCastHint
import io.github.aedev.flow.ui.screens.playon.flowCastTargets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PlayerDialogsContainer(
    screenState: PlayerScreenState,
    playerState: EnhancedPlayerState,
    uiState: VideoPlayerUiState,
    video: Video,
    viewModel: VideoPlayerViewModel,
    prefs: VideoPlayerPreferencesState,
    hostedInSidePanel: Boolean = false,
    mediaSheetExpandedHeight: Dp? = null,
    mediaSheetCollapsedHeight: Dp = 0.dp,
    onMediaSheetProgressChange: (Float) -> Unit = {},
) {
    val playerPreferences = prefs.preferences
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    // What the TV did when the video did not start, and the mirroring route that plays on a TV with
    // no receiver of its own. Both outlive the cast sheet, which closes on every pick.
    var castProblem by remember { mutableStateOf<CastFailure?>(null) }
    var showMirroringHelp by remember { mutableStateOf(false) }

    if (screenState.activeSheet == PlayerSheet.Download && !hostedInSidePanel) {
        PlayerDownloadSheetHost(
            video = video,
            uiState = uiState,
            playerState = playerState,
            asSidePanel = false,
            expandedHeight = mediaSheetExpandedHeight,
            collapsedHeight = mediaSheetCollapsedHeight,
            onSheetProgressChange = onMediaSheetProgressChange,
            onDismiss = { screenState.closeSheet() },
        )
    }

    if (screenState.isSettingsOpen && !hostedInSidePanel) {
        PlayerSettingsSheetHost(
            screenState = screenState,
            playerState = playerState,
            uiState = uiState,
            viewModel = viewModel,
            playerPreferences = playerPreferences,
            scope = coroutineScope,
            rememberPlaybackSpeed = prefs.rememberPlaybackSpeed,
            ambientModeEnabled = prefs.ambientModeEnabled,
            ambientGlowEnabled = prefs.ambientGlowEnabled,
            groupedQualitySelectorEnabled = prefs.groupedQualitySelectorEnabled,
            rememberSubtitleLanguage = { language ->
                coroutineScope.launch { playerPreferences.setPreferredSubtitleLanguage(language) }
            },
            asSidePanel = false,
            expandedHeight = mediaSheetExpandedHeight,
            collapsedHeight = mediaSheetCollapsedHeight,
            pipAspectRatio = null,
            onSheetProgressChange = onMediaSheetProgressChange,
            onDismiss = { screenState.closeSheet() },
        )
    }

    if (screenState.activeSheet == PlayerSheet.Dlna) {
        val dlnaDevices by DlnaCastManager.devices.collectAsStateWithLifecycle()
        val isDlnaDiscovering by DlnaCastManager.isDiscovering.collectAsStateWithLifecycle()
        val dlnaDeviceName by DlnaCastManager.currentDevice.collectAsStateWithLifecycle()
        val castDevices by ChromecastManager.devices.collectAsStateWithLifecycle()
        val isCastScanning by ChromecastManager.isScanning.collectAsStateWithLifecycle()
        val castDeviceName by ChromecastManager.connectedName.collectAsStateWithLifecycle()
        val castDiagnostics by ChromecastManager.diagnostics.collectAsStateWithLifecycle()
        val dialDevices by DialCastManager.devices.collectAsStateWithLifecycle()
        val isDialSearching by DialCastManager.isSearching.collectAsStateWithLifecycle()
        // The group's other Flow devices, which play the video themselves: the route a TV running Flow
        // uses, and the only one that works on a TV with no cast receiver in it.
        val playOn = LocalPlayOn.current
        val playOnDevices by remember(playOn) {
            playOn?.devices ?: MutableStateFlow(emptyList<PlayOnDevice>())
        }.collectAsStateWithLifecycle()
        val playOnLinked by remember(playOn) {
            playOn?.linked ?: MutableStateFlow(false)
        }.collectAsStateWithLifecycle()
        val playOnTargets = flowCastTargets(playOnDevices)
        // A hotspot drops multicast between the phone and the TV, so the TV is asked for by the address
        // it was linked at as soon as the picker opens, and again whenever the viewer asks.
        LaunchedEffect(playOn) { playOn?.look() }
        // Both searches run while the picker is open: SSDP for DLNA renderers, Google Cast for
        // Chromecast and the TVs that have it built in.
        LaunchedEffect(Unit) {
            ChromecastManager.startScan(context)
            DialCastManager.startSearch(context)
        }
        DisposableEffect(Unit) {
            onDispose {
                ChromecastManager.stopScan()
                DialCastManager.stopSearch()
            }
        }
        CastTargetPickerDialog(
            castDevices = castDevices,
            dlnaDevices = dlnaDevices,
            dialDevices = dialDevices,
            diagnostics = castDiagnostics,
            flowTargets = playOnTargets,
            flowHint = flowCastHint(playOnLinked, playOnTargets),
            onFlowLook = { playOn?.look() },
            onFlowTarget = { target ->
                if (!target.ready) {
                    // Not met on this network yet: look again and leave the picker open, so its row turns
                    // ready here instead of the tap closing the sheet and failing somewhere else.
                    playOn?.look()
                } else {
                    playOnDevices.firstOrNull { it.did == target.did }?.let { device ->
                        ChromecastManager.stopScan()
                        DialCastManager.stopSearch()
                        DlnaCastManager.stopDiscovery()
                        screenState.closeSheet()
                        playOn?.let { sheet ->
                            sheet.open.value = true
                            sheet.playOn(device)
                        }
                    }
                }
            },
            isSearching = isDlnaDiscovering || isCastScanning || isDialSearching,
            isCasting = ChromecastManager.isCasting || DlnaCastManager.isCasting,
            castingTo = castDeviceName ?: dlnaDeviceName?.friendlyName,
            title = video.title,
            onCastDeviceSelected = { target ->
                screenState.closeSheet()
                coroutineScope.launch {
                    val playerManager = EnhancedPlayerManager.getInstance()
                    val currentPlayerUrl =
                        playerManager
                            .getPlayer()
                            ?.currentMediaItem
                            ?.localConfiguration
                            ?.uri
                            ?.toString()
                    val (videoOnlyStreams, muxedStreams) = playerManager.getCastVideoStreams().partition { it.isVideoOnly }
                    // Everything the player is asked is read here, on the main thread: ExoPlayer
                    // throws "Player is accessed on the wrong thread" when a worker reads it, which
                    // is what crashed the cast picker in nightly.40.
                    val audioStreams = playerManager.getCastAudioStreams()
                    val durationSeconds = playerManager.getDuration() / 1000
                    // Registering the playlists probes the stream, so it stays off the main thread.
                    val sources =
                        withContext(Dispatchers.IO) {
                            ChromecastSource.build(
                                currentPlayerUrl = currentPlayerUrl,
                                videoOnlyStreams = videoOnlyStreams,
                                audioStreams = audioStreams,
                                muxedStreams = muxedStreams,
                                durationSeconds = durationSeconds,
                            )
                        }
                    val started =
                        sources.isNotEmpty() &&
                            ChromecastManager.cast(
                                context = context,
                                target = target,
                                sources = sources,
                                title = video.title,
                                // The phone keeps playing until the TV actually starts.
                                onStarted = { playerManager.pause() },
                                // A toast left the viewer with a paused phone and a TV on its Cast
                                // logo, and no idea which of the two had gone wrong.
                                onFailed = { failure -> castProblem = failure },
                            )
                    if (!started) {
                        Toast.makeText(context, R.string.dlna_cast_no_stream, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDlnaDeviceSelected = { device ->
                val playerManager = EnhancedPlayerManager.getInstance()
                val currentPlayerUrl =
                    playerManager
                        .getPlayer()
                        ?.currentMediaItem
                        ?.localConfiguration
                        ?.uri
                        ?.toString()
                val (videoOnlyStreams, muxedStreams) = playerManager.getCastVideoStreams().partition { it.isVideoOnly }
                val casting =
                    DlnaCastManager.castStreamInfo(
                        device = device,
                        title = video.title,
                        currentPlayerUrl = currentPlayerUrl,
                        videoOnlyStreams = videoOnlyStreams,
                        audioStreams = playerManager.getCastAudioStreams(),
                        muxedStreams = muxedStreams,
                        durationSeconds = playerManager.getDuration() / 1000,
                    )
                if (casting) {
                    playerManager.pause()
                } else {
                    Toast.makeText(context, R.string.dlna_cast_no_stream, Toast.LENGTH_SHORT).show()
                }
                screenState.closeSheet()
            },
            onDialDeviceSelected = { target ->
                screenState.closeSheet()
                DialCastManager.stopSearch()
                coroutineScope.launch {
                    // The launch is a plain HTTP request to the TV, so it stays off the main thread.
                    val launched = withContext(Dispatchers.IO) { DialCastManager.play(video.id, target) }
                    if (launched) {
                        // The TV's own app opens without the video: this phone cannot hand a video to
                        // a YouTube TV app, so it keeps playing and the viewer is told where the
                        // mirroring route is instead of being left with a dead screen.
                        Toast.makeText(context, R.string.cast_dial_opened, Toast.LENGTH_LONG).show()
                    } else {
                        Toast.makeText(context, R.string.cast_dial_failed, Toast.LENGTH_LONG).show()
                    }
                }
            },
            onMirrorSelected = {
                screenState.closeSheet()
                ChromecastManager.stopScan()
                DialCastManager.stopSearch()
                DlnaCastManager.stopDiscovery()
                showMirroringHelp = true
            },
            onStopCasting = {
                ChromecastManager.stop()
                DlnaCastManager.disconnect()
                screenState.closeSheet()
            },
            onDismiss = {
                ChromecastManager.stopScan()
                DialCastManager.stopSearch()
                DlnaCastManager.stopDiscovery()
                screenState.closeSheet()
            },
        )
    }

    castProblem?.let { failure ->
        CastProblemDialog(
            failure = failure,
            onMirror = {
                castProblem = null
                showMirroringHelp = true
            },
            onDismiss = { castProblem = null },
        )
    }

    if (showMirroringHelp) {
        MirroringHelpDialog(
            settingsAvailable = ScreenMirroring.available(context),
            onOpenSettings = {
                if (!ScreenMirroring.open(context)) {
                    Toast.makeText(context, R.string.mirror_help_no_settings, Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { showMirroringHelp = false },
        )
    }
}
