package io.github.aedev.flow.data.local

import android.app.Application
import androidx.room.Room
import io.github.aedev.flow.data.local.entity.WatchHistoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class MusicHistorySeparationTest {
    private fun row(
        id: String,
        music: Boolean,
    ) = WatchHistoryEntity(
        videoId = id,
        position = 1000,
        duration = 5000,
        timestamp = System.currentTimeMillis(),
        title = id,
        thumbnailUrl = "",
        channelName = "c",
        channelId = "c",
        isMusic = music,
    )

    @Test
    fun `library history shelf and count leave music out`() =
        runTest {
            val db =
                Room
                    .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            val dao = db.watchHistoryDao()
            dao.upsertAll(listOf(row("video1", false), row("song1", true)))

            assertEquals(listOf("video1"), dao.getRecentLibraryHistory(10).first().map { it.videoId })
            assertEquals(1, dao.getLibraryHistoryCount().first())
            assertEquals(true, dao.isMusicEntry("song1"))
            assertEquals(false, dao.isMusicEntry("video1"))
            assertNull(dao.isMusicEntry("missing"))
            db.close()
        }

    @Test
    fun `a song written again by the video player stays in music history`() =
        runTest {
            val history = ViewHistory.getInstance(RuntimeEnvironment.getApplication())
            history.touchMusicEntry("songX", 200_000L, "Song", "", "Artist", "ch")
            // the video player opens the same id and writes it as a video
            history.touchHistoryEntry(videoId = "songX", title = "Song", channelName = "Artist", isMusic = false)
            history.savePlaybackPosition("songX", 5_000L, 200_000L, "Song", "", "Artist", isMusic = false)

            val music = history.getMusicHistoryFlow().first().map { it.videoId }
            val video = history.getVideoHistoryFlow().first().map { it.videoId }
            assertTrue("songX" in music)
            assertTrue("songX" !in video)
        }

    @Test
    fun `a music video opened in the video player is stored as music`() =
        runTest {
            val history = ViewHistory.getInstance(RuntimeEnvironment.getApplication())
            history.touchHistoryEntry(videoId = "songY", title = "Song Y", isMusic = true)
            assertTrue("songY" in history.getMusicHistoryFlow().first().map { it.videoId })
            assertTrue("songY" !in history.getVideoHistoryFlow().first().map { it.videoId })
        }
}
