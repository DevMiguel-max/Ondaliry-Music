package com.maxrave.data.repository

import com.maxrave.spotify.model.response.spotify.SpotifyEmbedEntity
import com.maxrave.spotify.model.response.spotify.SpotifyEmbedTrackItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyLinkTest {
    private val id = "37i9dQZF1DXcBWIGoYBM5M"

    @Test
    fun acceptsSharedLinksUrisAndPlaylistIds() {
        val playlist = SpotifyLink("playlist", id)
        assertEquals(playlist, parseSpotifyLink(" https://open.spotify.com/intl-pt/playlist/$id?si=abc "))
        assertEquals(playlist, parseSpotifyLink(id))
        assertEquals(playlist, parseSpotifyLink("spotify:playlist:$id"))
        assertEquals(SpotifyLink("album", id), parseSpotifyLink("open.spotify.com/embed/album/$id/"))
        assertEquals(SpotifyLink("album", id), parseSpotifyLink("spotify:album:$id"))
    }

    @Test
    fun rejectsInvalidIdsOtherSitesAndTracks() {
        assertNull(parseSpotifyLink("https://fakeopen.spotify.com/playlist/$id"))
        assertNull(parseSpotifyLink("https://open.spotify.com/playlist/${id}XYZ"))
        assertNull(parseSpotifyLink("spotify:album:123"))
        assertNull(parseSpotifyLink("https://open.spotify.com/track/$id"))
        assertNull(parseSpotifyLink("https://open.spotify.com/album/$id/extra"))
    }

    @Test
    fun skipsUnavailableTracksAndKeepsOriginalPageSize() {
        val song = SpotifyEmbedTrackItem(uri = "spotify:track:$id", title = "Music", subtitle = "A, B")
        val entity = SpotifyEmbedEntity(
            name = "Test",
            trackList = listOf(song, null, song.copy(uri = "spotify:episode:$id"), song.copy(title = " "), song),
        )
        val detail = entity.toDetail(SpotifyLink("album", id))
        assertEquals(5, detail.listedCount)
        assertEquals(3, detail.skippedUnavailable)
        assertEquals(listOf("A", "B"), detail.tracks.single().artists)
        assertEquals("Test", detail.tracks.single().albumName)
    }
}
