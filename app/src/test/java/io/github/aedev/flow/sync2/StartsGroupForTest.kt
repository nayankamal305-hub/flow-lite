package io.github.aedev.flow.sync2

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.sync.crypto.SyncBytes
import io.github.aedev.flow.sync2.linking.Code
import io.github.aedev.flow.sync2.linking.readCode
import io.github.aedev.flow.sync2.linking.startsGroupFor
import org.junit.Test

/**
 * Which way round a first pairing goes. A new device's code, like the one a TV without a camera shows,
 * can only be answered by a device that is already in a group, so a device with no group that scans one
 * has to start the group itself instead of failing with "scan it from a device that's already in the group".
 */
class StartsGroupForTest {
    private val token = SyncBytes.b64urlEncode(ByteArray(16) { it.toByte() })
    private val lan = """[{"a":"192.168.43.5","p":43210}]"""

    /** A code a device with no group shows, waiting for a member to answer it. */
    private fun newDeviceCode() = readCode("""{"v":2,"t":"$token","c":"commitment","r":"n","d":"Mi TV","l":$lan}""")

    /** A code a device in a group shows, which a device with no group joins. */
    private fun memberCode() =
        readCode("""{"v":2,"t":"$token","c":"commitment","r":"m","d":"Phone","s":{"k":"lan"},"l":$lan}""")

    @Test
    fun `a new device's code starts the group on a device that has none`() {
        val scanned = newDeviceCode()
        assertThat(scanned).isInstanceOf(Code.New::class.java)
        assertThat(startsGroupFor(scanned, linked = false)).isTrue()
    }

    @Test
    fun `a new device's code is only added by a device already in the group`() {
        assertThat(startsGroupFor(newDeviceCode(), linked = true)).isFalse()
    }

    @Test
    fun `a member's code is joined, never started`() {
        val scanned = memberCode()
        assertThat(scanned).isInstanceOf(Code.Member::class.java)
        assertThat(startsGroupFor(scanned, linked = false)).isFalse()
        assertThat(startsGroupFor(scanned, linked = true)).isFalse()
    }
}
