package io.github.aedev.flow.ui.components.home

import io.github.aedev.flow.data.local.VideoHistoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VideoLastPlayedCardTest {
    private fun e(id: String, ts: Long, music: Boolean = false, short: Boolean = false, local: Boolean = false) =
        VideoHistoryEntry(id, 5_000, 100_000, ts, id, "", isMusic = music, isShort = short, isLocal = local)

    @Test
    fun picksNewestRealVideo() {
        val list = listOf(e("old", 1), e("song", 9, music = true), e("short", 8, short = true), e("new", 5), e("file", 7, local = true))
        assertEquals("new", lastPlayedVideo(list)?.videoId)
    }

    @Test
    fun noneWhenOnlySongs() {
        assertNull(lastPlayedVideo(listOf(e("song", 9, music = true))))
    }

    @Test
    fun clock() {
        assertEquals("1:05", formatVideoClock(65_000))
        assertEquals("1:02:03", formatVideoClock(3_723_000))
    }

    @Test
    fun recentRowKeepsOnlyVideosNewestFirst() {
        val list = listOf(e("a", 1), e("song", 9, music = true), e("b", 5), e("short", 8, short = true))
        assertEquals(listOf("b", "a"), recentVideos(list).map { it.videoId })
    }
}
