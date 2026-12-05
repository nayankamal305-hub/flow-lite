package io.github.aedev.flow.data.recommendation.music

import com.google.common.truth.Truth.assertThat
import io.github.aedev.flow.data.music.model.MusicArtist
import io.github.aedev.flow.data.music.model.MusicTrack
import org.junit.Test

class MusicLanguageFilterTest {
    private fun track(
        title: String,
        artist: String = "Someone",
        id: String = title,
        channelId: String = "",
        artists: List<MusicArtist> = emptyList(),
    ) = MusicTrack(id, title, artist, "", 200, channelId = channelId, artists = artists)

    @Test
    fun `script decides the language`() {
        assertThat(MusicLanguageFilter.detect(track("तेरी मेरी"))).isEqualTo("hi")
        assertThat(MusicLanguageFilter.detect(track("ਪੰਜਾਬੀ ਗੀਤ"))).isEqualTo("pa")
        assertThat(MusicLanguageFilter.detect(track("காதல் பாடல்"))).isEqualTo("ta")
        assertThat(MusicLanguageFilter.detect(track("ప్రేమ"))).isEqualTo("te")
    }

    @Test
    fun `latin title with no hint is unknown`() {
        assertThat(MusicLanguageFilter.detect(track("Blinding Lights", "The Weeknd"))).isNull()
    }

    @Test
    fun `no chosen language admits everything`() {
        assertThat(MusicLanguageFilter.admits(track("காதல் பாடல்"), emptySet())).isTrue()
    }

    @Test
    fun `chosen languages hide the others but keep unknown songs`() {
        val chosen = setOf("hi", "pa")
        val tracks = listOf(track("तेरी मेरी"), track("காதல் பாடல்"), track("Blinding Lights"), track("ਪੰਜਾਬੀ ਗੀਤ"))
        val kept = MusicLanguageFilter.filter(tracks, chosen).map { it.title }
        assertThat(kept).containsExactly("तेरी मेरी", "Blinding Lights", "ਪੰਜਾਬੀ ਗੀਤ").inOrder()
    }

    @Test
    fun `favourite artists come two to one`() {
        val fav = MusicFavourites(ids = setOf("UCfav"))
        val tracks =
            listOf("a", "b", "c", "d", "e").map { track(it) } +
                listOf("x", "y", "z").map { track(it, channelId = "UCfav") }
        val out = MusicFavourites.interleave(tracks, fav).map { it.title }
        assertThat(out).containsExactly("x", "y", "a", "z", "b", "c", "d", "e").inOrder()
    }
}
