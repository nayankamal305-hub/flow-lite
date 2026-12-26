package io.github.aedev.flow.ui.screens.playon

import io.github.aedev.flow.ui.components.shared.FlowCastHint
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

/**
 * What the cast picker says when it has no device of the group to list: where to link a TV when this
 * device is in no group, and that a linked group's devices are still being looked for otherwise. An
 * empty section with nothing said about it is what made a linked TV look like it did not exist.
 */
internal fun flowCastHint(
    linked: Boolean,
    targets: List<FlowCastTarget>,
): FlowCastHint? =
    when {
        targets.isNotEmpty() -> null
        linked -> FlowCastHint.NO_DEVICES
        else -> FlowCastHint.LINK
    }
