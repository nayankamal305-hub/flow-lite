package io.github.aedev.flow.data.local

import android.app.Application
import androidx.room.Room
import io.github.aedev.flow.data.local.entity.WatchHistoryEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WatchHistoryClearTest {
    private fun row(
        id: String,
        music: Boolean,
        short: Boolean = false,
    ) = WatchHistoryEntity(
        videoId = id,
        position = 1000,
        duration = 5000,
        timestamp = 1L,
        title = id,
        thumbnailUrl = "",
        channelName = "c",
        channelId = "c",
        isMusic = music,
        isShort = short,
    )

    @Test
    fun `video clear all keeps music rows`() =
        runTest {
            val db =
                Room
                    .inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            val dao = db.watchHistoryDao()
            dao.upsertAll(listOf(row("video1", false), row("short1", false, true), row("song1", true)))

            dao.clearNonMusic()

            val left = dao.getProgressSince(0L).map { it.videoId }
            assertEquals(listOf("song1"), left)
            db.close()
        }
}
