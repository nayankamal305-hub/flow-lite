package io.github.aedev.flow.ui.screens.history

import io.github.aedev.flow.data.local.VideoHistoryEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicHistoryFilterTest {
    private fun e(music: Boolean, short: Boolean = false, local: Boolean = false) =
        VideoHistoryEntry("id", 5_000, 100_000, 1, "t", "", isMusic = music, isShort = short, isLocal = local)

    @Test
    fun musicFilterKeepsOnlySongs() {
        assertTrue(HistoryContentFilter.Music.matches(e(music = true)))
        assertFalse(HistoryContentFilter.Music.matches(e(music = false)))
        assertFalse(HistoryContentFilter.Music.matches(e(music = true, local = true)))
    }

    @Test
    fun videoFiltersNeverShowSongs() {
        listOf(HistoryContentFilter.All, HistoryContentFilter.Videos, HistoryContentFilter.Shorts, HistoryContentFilter.LocalVideos).forEach {
            assertFalse(it.name, it.matches(e(music = true)))
        }
    }
}
