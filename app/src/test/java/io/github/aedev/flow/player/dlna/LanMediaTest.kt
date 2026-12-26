package io.github.aedev.flow.player.dlna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The address a TV is served a downloaded video at (spec/live.md, Playing on another device). */
class LanMediaTest {
    private fun address(
        name: String,
        ip: String,
        prefix: Int,
        up: Boolean = true,
        multicast: Boolean = true,
    ) = LocalIpv4(interfaceName = name, ip = ip, prefixLength = prefix, up = up, loopback = false, multicast = multicast)

    @Test
    fun `a phone sharing its hotspot serves on the hotspot address the tv can dial`() {
        // Mobile data, and the hotspot interface the TV behind it sits on. The data interface has
        // no renderer behind it, and the hotspot interface answers no multicast: neither matters here.
        val addresses =
            listOf(
                address("rmnet_data0", "10.12.4.9", 30, multicast = false),
                address("ap0", "192.168.43.1", 24, multicast = false),
            )

        assertEquals("192.168.43.1", CastNetwork.hostOnSubnetOf("192.168.43.57", addresses))
    }

    @Test
    fun `on the home wifi the address on the tv's subnet wins`() {
        val addresses =
            listOf(
                address("ap0", "192.168.43.1", 24, multicast = false),
                address("wlan0", "192.168.1.5", 24),
            )

        assertEquals("192.168.1.5", CastNetwork.hostOnSubnetOf("192.168.1.20", addresses))
    }

    @Test
    fun `a tv on a network this phone is not on gets no address`() {
        val addresses = listOf(address("wlan0", "192.168.1.5", 24))

        assertNull(CastNetwork.hostOnSubnetOf("192.168.43.57", addresses))
    }

    @Test
    fun `an interface that is down is never the address`() {
        val addresses = listOf(address("wlan0", "192.168.1.5", 24, up = false))

        assertNull(CastNetwork.hostOnSubnetOf("192.168.1.20", addresses))
    }

    @Test
    fun `a tv whose address this device never learned gets no address`() {
        val addresses = listOf(address("wlan0", "192.168.1.5", 24))

        assertNull(CastNetwork.hostOnSubnetOf(null, addresses))
    }
}
