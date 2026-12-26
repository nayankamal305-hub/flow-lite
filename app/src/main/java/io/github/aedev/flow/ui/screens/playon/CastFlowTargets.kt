package io.github.aedev.flow.ui.screens.playon

import io.github.aedev.flow.ui.components.shared.FlowCastTarget

/**
 * The group's other devices as the cast picker lists them, this device left out: a TV running Flow is
 * the one route that plays without a cast receiver inside the TV, so it goes above them in the picker.
 */
internal fun flowCastTargets(devices: List<PlayOnDevice>): List<FlowCastTarget> =
    devices
        .filterNot { it.thisDevice }
        .map { device ->
            FlowCastTarget(
                did = device.did,
                name = device.name,
                kind = device.kind,
                ready = device.group != PlayOnGroup.OFFLINE,
                playing = device.group == PlayOnGroup.PLAYING,
            )
        }
