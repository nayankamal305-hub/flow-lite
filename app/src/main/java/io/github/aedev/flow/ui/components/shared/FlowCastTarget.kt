package io.github.aedev.flow.ui.components.shared

/**
 * One of this group's other Flow devices, offered in the cast picker above the cast receivers: picking
 * it plays the video on that device, which fetches the stream itself, the way YouTube casting works.
 *
 * [ready] is whether this device can reach it now; [playing] is whether it is playing already.
 */
data class FlowCastTarget(
    val did: String,
    val name: String,
    /** `tv`, `tablet` or `phone`. */
    val kind: String,
    val ready: Boolean,
    val playing: Boolean,
)
