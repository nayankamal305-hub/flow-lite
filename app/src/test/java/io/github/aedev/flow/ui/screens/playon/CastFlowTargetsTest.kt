package io.github.aedev.flow.ui.screens.playon

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.ui.components.shared.FlowCastHint
import org.junit.Test

/**
 * The cast picker lists the group's other Flow devices above the cast receivers, because a TV running
 * Flow plays the video itself: no receiver to fail in it, and no ad in the way. The phone is never
 * offered, and a device that cannot be reached is still listed, so the picker says why instead of
 * looking empty.
 */
class CastFlowTargetsTest {
    private fun device(
        did: String,
        name: String,
        group: PlayOnGroup,
        thisDevice: Boolean = false,
    ) = PlayOnDevice(
        did = did,
        name = name,
        kind = "tv",
        thisDevice = thisDevice,
        group = group,
        now = null,
        seenAt = null,
    )

    @Test
    fun `the phone itself is never a target`() {
        val targets = flowCastTargets(listOf(device("me", "This phone", PlayOnGroup.AVAILABLE, thisDevice = true)))
        assertThat(targets).isEmpty()
    }

    @Test
    fun `a reachable TV is offered and ready`() {
        val targets = flowCastTargets(listOf(device("tv", "Mi TV 4A", PlayOnGroup.AVAILABLE)))
        assertThat(targets.map { it.name }).containsExactly("Mi TV 4A")
        assertThat(targets.single().ready).isTrue()
        assertThat(targets.single().playing).isFalse()
    }

    @Test
    fun `a TV that is playing there says so`() {
        val target = flowCastTargets(listOf(device("tv", "Mi TV 4A", PlayOnGroup.PLAYING))).single()
        assertThat(target.playing).isTrue()
        assertThat(target.ready).isTrue()
    }

    @Test
    fun `an unreachable TV is still listed, but not ready`() {
        val target = flowCastTargets(listOf(device("tv", "Mi TV 4A", PlayOnGroup.OFFLINE))).single()
        assertThat(target.ready).isFalse()
        assertThat(target.playing).isFalse()
    }

    @Test
    fun `a device in no group is pointed at linking a TV`() {
        assertThat(flowCastHint(linked = false, targets = emptyList())).isEqualTo(FlowCastHint.LINK)
    }

    @Test
    fun `a linked group with nothing listed says so instead of showing nothing`() {
        assertThat(flowCastHint(linked = true, targets = emptyList())).isEqualTo(FlowCastHint.NO_DEVICES)
    }

    @Test
    fun `a listed device needs no hint, reachable or not`() {
        val offline = flowCastTargets(listOf(device("tv", "Mi TV 4A", PlayOnGroup.OFFLINE)))
        assertThat(flowCastHint(linked = true, targets = offline)).isNull()
        val ready = flowCastTargets(listOf(device("tv", "Mi TV 4A", PlayOnGroup.AVAILABLE)))
        assertThat(flowCastHint(linked = true, targets = ready)).isNull()
    }
}
