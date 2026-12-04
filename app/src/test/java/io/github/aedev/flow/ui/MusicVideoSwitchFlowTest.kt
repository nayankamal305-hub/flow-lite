package io.github.aedev.flow.ui

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.ui.components.layout.navigation.FlowTab
import org.junit.Test

class MusicVideoSwitchFlowTest {
    private fun video(id: String) =
        Video(id = id, title = id, channelName = "c", channelId = "c", thumbnailUrl = "", duration = 100, viewCount = 0, uploadDate = "")

    private fun miniFor(
        tab: FlowTab?,
        hasMusic: Boolean = true,
        hasVideo: Boolean = false,
    ) = resolveActiveMiniPlayer(
        hasVideo = hasVideo,
        videoVisible = false,
        videoInBackground = false,
        onShortsPlayer = false,
        hasMusic = hasMusic,
        musicSuppressed = isVideoSideTab(tab),
    )

    @Test
    fun `music playing then switching to the video side hides the music player`() {
        assertThat(miniFor(FlowTab.Music)).isEqualTo(ActiveMiniPlayer.Music)
        for (tab in listOf(FlowTab.Home, FlowTab.Shorts, FlowTab.Subscriptions, FlowTab.Explore)) {
            assertThat(miniFor(tab)).isEqualTo(ActiveMiniPlayer.None)
        }
        assertThat(miniFor(FlowTab.Library)).isEqualTo(ActiveMiniPlayer.Music)
        assertThat(miniFor(null)).isEqualTo(ActiveMiniPlayer.Music)
    }

    @Test
    fun `choosing a song while a video plays saves that video and music stop brings it back once`() {
        val resume = VideoResumeAfterMusic()
        resume.onMusicStarted(video("v1"))
        assertThat(resume.onMusicStopped(videoIsOpen = false)?.id).isEqualTo("v1")
        assertThat(resume.onMusicStopped(videoIsOpen = false)).isNull()
    }

    @Test
    fun `a video the user opens after the song is not replaced by the old one`() {
        val resume = VideoResumeAfterMusic()
        resume.onMusicStarted(video("v1"))
        resume.onVideoOpened()
        assertThat(resume.onMusicStopped(videoIsOpen = true)).isNull()
        assertThat(resume.saved).isNull()
    }

    @Test
    fun `music started with no video open restores nothing`() {
        val resume = VideoResumeAfterMusic()
        resume.onMusicStarted(null)
        assertThat(resume.onMusicStopped(videoIsOpen = false)).isNull()
    }

    @Test
    fun `a second song keeps the first saved video`() {
        val resume = VideoResumeAfterMusic()
        resume.onMusicStarted(video("v1"))
        resume.onMusicStarted(null)
        assertThat(resume.onMusicStopped(videoIsOpen = false)?.id).isEqualTo("v1")
    }

    @Test
    fun `a video in the background still wins the mini slot over hidden music`() {
        assertThat(
            resolveActiveMiniPlayer(true, false, true, false, true, isVideoSideTab(FlowTab.Home)),
        ).isEqualTo(ActiveMiniPlayer.VideoBar)
    }

    @Test
    fun `a video playing as a mini player stays out of the music tab and returns on the video side`() {
        fun mini(
            tab: FlowTab?,
            hasMusic: Boolean = false,
        ) = resolveActiveMiniPlayer(
            hasVideo = true,
            videoVisible = true,
            videoInBackground = false,
            onShortsPlayer = false,
            hasMusic = hasMusic,
            musicSuppressed = isVideoSideTab(tab),
            videoHidden = isMusicSideTab(tab),
        )
        assertThat(mini(FlowTab.Music)).isEqualTo(ActiveMiniPlayer.None)
        assertThat(mini(FlowTab.Music, hasMusic = true)).isEqualTo(ActiveMiniPlayer.Music)
        assertThat(mini(FlowTab.Home)).isEqualTo(ActiveMiniPlayer.Video)
        assertThat(mini(FlowTab.Subscriptions)).isEqualTo(ActiveMiniPlayer.Video)
        assertThat(mini(FlowTab.Library)).isEqualTo(ActiveMiniPlayer.Video)
    }

    @Test
    fun `a video dismissed from the mini player is gone on every tab`() {
        for (tab in FlowTab.entries) {
            val shown =
                resolveActiveMiniPlayer(false, false, false, false, false, isVideoSideTab(tab), videoHidden = isMusicSideTab(tab))
            assertThat(shown).isEqualTo(ActiveMiniPlayer.None)
        }
    }
}
