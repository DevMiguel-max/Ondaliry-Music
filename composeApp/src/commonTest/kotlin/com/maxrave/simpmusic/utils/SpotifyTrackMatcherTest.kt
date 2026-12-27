package com.maxrave.simpmusic.utils

import com.maxrave.domain.data.model.searchResult.songs.Artist
import com.maxrave.domain.data.model.searchResult.songs.SongsResult
import com.maxrave.domain.data.model.spotify.SpotifyTrackInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyTrackMatcherTest {
    private fun track(title: String, artist: String = "Legião Urbana", seconds: Int = 200) =
        SpotifyTrackInfo("id", title, listOf(artist), seconds * 1000L, null, null)

    private fun song(id: String, title: String, artist: String = "Legião Urbana", seconds: Int = 200) =
        SongsResult(
            album = null, artists = listOf(Artist(id = null, name = artist)), category = null, duration = null,
            durationSeconds = seconds, feedbackTokens = null, isExplicit = false, resultType = null,
            thumbnails = null, title = title, videoId = id, videoType = null, year = "",
        )

    private fun match(track: SpotifyTrackInfo, vararg songs: SongsResult) =
        SpotifyTrackMatcher.bestMatch(track, songs.toList())?.videoId

    @Test
    fun accentsAndRemasterSuffixDoNotBlockAMatch() {
        assertEquals("a", match(track("Índios - Remastered"), song("a", "Indios", "Legiao Urbana")))
    }

    @Test
    fun wrongDurationIsRejected() {
        assertNull(match(track("Será"), song("a", "Será", seconds = 540)))
    }

    @Test
    fun liveVersionIsRejectedUnlessAsked() {
        assertNull(match(track("Será"), song("a", "Será (Ao Vivo)")))
        assertEquals("a", match(track("Será - Ao Vivo"), song("a", "Será (Ao Vivo)")))
    }

    @Test
    fun otherArtistIsRejected() {
        assertNull(match(track("Será"), song("a", "Será", "Banda Cover")))
    }

    @Test
    fun closestDurationWins() {
        assertEquals("b", match(track("Será"), song("a", "Será", seconds = 206), song("b", "Será", seconds = 201)))
    }

    @Test
    fun rejectsBlankArtistOrVideoAndPartialNames() {
        assertNull(match(track("Será"), song("a", "Será", " ")))
        assertNull(match(track("Será"), song("", "Será")))
        assertNull(match(track("Será", "Ana"), song("a", "Será", "Ananda")))
        assertNull(match(track("Sol"), song("a", "Solidão")))
    }
}
