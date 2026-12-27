package com.maxrave.simpmusic.ui.screen.library

import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.PairSongLocalPlaylist
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.spotify.*
import com.maxrave.simpmusic.viewModel.importPage
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.utils.*
import com.maxrave.simpmusic.viewModel.pendingLocalSong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.lang.reflect.Proxy
import kotlin.test.*

class DeviceAudioTest {
    private val pending = SpotifyTrackInfo("123", "Canção", listOf("Duo"), 123456, "Disco", null).pendingLocalSong()
    private val file = pending.copy(videoId = "local:abc", title = "Azul", albumName = "Verde", artistName = listOf("Zoe"))
    private val remote = file.copy(videoId = "yt123")

    private val metadata = SpotifyTrackInfo("a", "Song", listOf("A"), 123000, null, null)
    private val detail = SpotifyPlaylistDetail("p", "playlist", "List", null, null, listOf(metadata), listedCount = 50)

    @Test fun authorizedPageKeepsOrder() = runBlocking {
        val full = SpotifyTracksPage(listOf(metadata, metadata.copy(id = "b"), metadata), 1)
        val (page, cap) = detail.importPage(true) { SpotifyLibraryResult.Success(full) }
        assertEquals(full, page)
        assertNull(cap)
    }

    @Test fun publicFallbackAndCancellation() {
        runBlocking {
            assertEquals(50, detail.importPage(false) { error("Guest must not call library") }.second)
            val fallback = detail.importPage(true) { SpotifyLibraryResult.Failure(SpotifyLibraryError.NOT_ALLOWED) }
            assertEquals(detail.tracks, fallback.first.tracks)
        }
        assertFailsWith<CancellationException> { runBlocking { detail.importPage(true) { throw CancellationException() } } }
    }

    @Test fun metadataOnly() {
        assertEquals("spotify:track:123", pending.videoId)
        assertEquals("2:03", pending.duration)
        assertEquals("Disco", pending.albumName)
        assertEquals(listOf("Duo"), pending.artistName)
        assertEquals(PlaybackRoute.UNAVAILABLE, playbackRoute(pending.videoId, false, false))
    }

    @Test fun mixedQueueRoundTrip() {
        val input = listOf(remote, file, pending, remote).map { it.toTrack() }
        val saved = Json.encodeToString(input)
        assertEquals(input, Json.decodeFromString<List<Track>>(saved))
    }

    @Test fun searchSortAndDistinct() {
        val rows = listOf(pending, file, pending)
        for (query in listOf(" azUL ", "zoe", "verde")) assertEquals(listOf(file), audioRows(rows, query, 0))
        assertEquals(listOf(file, pending), audioRows(rows, "", 0))
        assertEquals(listOf(pending, file), audioRows(rows, "", 1))
        assertEquals(listOf(pending, file), audioRows(rows, "", 2))
    }

    @Test fun localPlaybackAndRevokedAccess() {
        assertEquals(PlaybackRoute.DEVICE, playbackRoute(file.videoId, true, true))
        assertEquals(PlaybackRoute.UNAVAILABLE, playbackRoute(file.videoId, true, false))
        assertEquals(PlaybackRoute.UNAVAILABLE, playbackRoute(file.videoId, false, false))
        assertEquals(PlaybackRoute.UNAVAILABLE, playbackRoute(remote.videoId, true, false))
        assertEquals(PlaybackRoute.ONLINE, playbackRoute(remote.videoId, false, false))
    }

    @Test fun bindReplaceAndUnlinkWithoutChangingQueue() {
        val map = mutableMapOf<String, String>()
        for (uri in listOf("content://a", "content://b")) {
            map[remote.videoId] = uri
            val restored = Json.decodeFromString<Map<String, String>>(Json.encodeToString(map))
            assertEquals(uri, restored[remote.videoId])
            assertEquals(PlaybackRoute.DEVICE, playbackRoute(remote.videoId, remote.videoId in restored, true))
            assertFalse(file.videoId in restored)
        }
        map.remove(remote.videoId)
        assertEquals(PlaybackRoute.ONLINE, playbackRoute(remote.videoId, remote.videoId in map, false))
    }

    private val playlists = mutableListOf<LocalPlaylistEntity>()
    private val saved = mutableListOf<SongEntity>()
    private fun repository(failure: Throwable? = null): LocalPlaylistRepository {
        val type = LocalPlaylistRepository::class.java
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, args ->
            when (method.name) {
                "getAllLocalPlaylists" -> flowOf(playlists.toList())
                "insertLocalPlaylist" -> {
                    playlists += (args[0] as LocalPlaylistEntity).copy(id = 22)
                    flowOf(LocalResource.Success(""))
                }
                "getLocalPlaylist" -> flowOf(LocalResource.Success(playlists.single { it.id == args[0] }))
                "getPlaylistRows" -> saved.map { PairSongLocalPlaylist(playlistId = 22, songId = it.videoId) }
                "addTrackToLocalPlaylist" -> {
                    if (failure != null) throw failure
                    saved += args[1] as SongEntity
                    flowOf(LocalResource.Success(""))
                }
                else -> error(method.name)
            }
        } as LocalPlaylistRepository
    }

    @Test fun createThenAddSingleAndMultipleInOrder() = runBlocking {
        val repo = repository()
        assertEquals(1, repo.saveSelection(null, "  Mix ", listOf(remote)))
        assertEquals("Mix", playlists.single().title)
        assertEquals(2, repo.saveSelection(22, "", listOf(file, remote, pending, file)))
        assertEquals(listOf(remote, file, pending), saved)
        assertEquals(0, repo.saveSelection(22, "", listOf(file)))
    }

    @Test fun failedAndCancelledWritesAreNotReportedAsSuccess() {
        playlists += LocalPlaylistEntity(id = 22, title = "Mix")
        assertFailsWith<CancellationException> { runBlocking { repository(CancellationException()).saveSelection(22, "", listOf(file)) } }
        assertFailsWith<IllegalStateException> { runBlocking { repository(IllegalStateException()).saveSelection(22, "", listOf(file)) } }
        assertTrue(saved.isEmpty())
    }
}
