package io.github.aedev.flow.ui.screens.music

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicHistoryTextTest {
    @Test
    fun clock() {
        assertEquals("1:05", formatClock(65_000))
        assertEquals("1:02:03", formatClock(3_723_000))
    }

    @Test
    fun stoppedAt() {
        assertEquals("Stopped at 1:05 of 3:40", stoppedAtText(65_000, 220_000))
        assertEquals("Length 3:40", stoppedAtText(0, 220_000))
        assertEquals("Played to the end (3:40)", stoppedAtText(220_000, 220_000))
    }

    @Test
    fun resumeStart() {
        assertEquals(65_000L, resumeStartMs(65_000, 220_000))
        assertEquals(0L, resumeStartMs(0, 220_000))
        assertEquals(0L, resumeStartMs(220_000, 220_000))
    }
}
