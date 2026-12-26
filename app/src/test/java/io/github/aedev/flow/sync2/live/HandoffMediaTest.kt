package io.github.aedev.flow.sync2.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The address a handoff brings for a downloaded video (spec/live.md, Playing on another device). */
class HandoffMediaTest {
    private val address = "http://192.168.1.5:8080/l/a1b2c3d4.mp4"

    @Test
    fun `a handed-over address plays once`() {
        val media = HandoffMedia()
        media.remember("v", address, now = 1_000L)

        assertEquals(address, media.take("v", now = 2_000L))
        assertNull(media.take("v", now = 2_001L))
    }

    @Test
    fun `an address no load picked up is dropped`() {
        val media = HandoffMedia()
        media.remember("v", address, now = 1_000L)

        assertNull(media.take("v", now = 1_000L + HandoffMedia.TTL_MS))
    }

    @Test
    fun `a video nothing handed over has no address`() {
        assertNull(HandoffMedia().take("v"))
    }

    @Test
    fun `each video keeps its own address`() {
        val media = HandoffMedia()
        media.remember("a", address, now = 1_000L)
        media.remember("b", "http://192.168.1.5:8080/l/e5f6a7b8.mp4", now = 1_000L)

        assertEquals(address, media.take("a", now = 1_100L))
        assertEquals("http://192.168.1.5:8080/l/e5f6a7b8.mp4", media.take("b", now = 1_100L))
    }
}
