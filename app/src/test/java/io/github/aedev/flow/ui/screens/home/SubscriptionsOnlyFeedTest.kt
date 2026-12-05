package io.github.aedev.flow.ui.screens.home

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.model.Video
import org.junit.Test

class SubscriptionsOnlyFeedTest {
    private fun video(
        id: String,
        timestamp: Long,
        short: Boolean = false,
        upcoming: Boolean = false,
        duration: Int = 600,
    ) = Video(id, "T $id", "C", "ch", "", duration, 1, uploadDate = "", timestamp = timestamp, isShort = short, isUpcoming = upcoming)

    @Test
    fun `newest first without shorts, premieres and watched videos`() {
        val feed =
            listOf(
                video("old", 1),
                video("new", 3),
                video("short", 5, short = true),
                video("soon", 6, upcoming = true),
                video("seen", 4),
                video("mid", 2),
            ).subscriptionsOnlyFeed(setOf("seen"))
        assertThat(feed.map { it.id }).containsExactly("new", "mid", "old").inOrder()
    }
}
