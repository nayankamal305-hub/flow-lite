package io.github.aedev.flow.data.recommendation.music

import io.github.aedev.flow.data.music.model.MusicTrack

/** Channel ids and lower-cased names of the artists the viewer likes songs by or follows. */
data class MusicFavourites(
    val ids: Set<String> = emptySet(),
    val names: Set<String> = emptySet(),
) {
    fun isEmpty() = ids.isEmpty() && names.isEmpty()

    fun matches(track: MusicTrack): Boolean =
        track.channelId in ids ||
            track.artists.any { it.id != null && it.id in ids || it.name.trim().lowercase() in names } ||
            track.artist.trim().lowercase() in names

    companion object {
        /** [tracks] with favourites two for every other song; the order inside each group is kept. */
        fun interleave(
            tracks: List<MusicTrack>,
            favourites: MusicFavourites,
        ): List<MusicTrack> {
            val (liked, rest) = tracks.partition { favourites.matches(it) }
            if (liked.isEmpty() || rest.isEmpty()) return liked + rest
            val out = ArrayList<MusicTrack>(tracks.size)
            val likedIt = liked.iterator()
            val restIt = rest.iterator()
            while (likedIt.hasNext() || restIt.hasNext()) {
                repeat(2) { if (likedIt.hasNext()) out.add(likedIt.next()) }
                if (restIt.hasNext()) out.add(restIt.next())
                if (!likedIt.hasNext()) restIt.forEachRemaining { out.add(it) }
            }
            return out
        }
    }
}
