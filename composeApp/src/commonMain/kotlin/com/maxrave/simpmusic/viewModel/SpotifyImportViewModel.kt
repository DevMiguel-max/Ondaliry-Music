package com.maxrave.simpmusic.viewModel

import androidx.lifecycle.viewModelScope
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.model.spotify.SpotifyLibraryError
import com.maxrave.domain.data.model.spotify.SpotifyLibraryResult
import com.maxrave.domain.data.model.spotify.SpotifyPlaylistDetail
import com.maxrave.domain.data.model.spotify.SpotifyPlaylistInfo
import com.maxrave.domain.data.model.spotify.SpotifyTrackInfo
import com.maxrave.domain.data.model.spotify.SpotifyTracksPage
import com.maxrave.domain.data.model.spotify.SyncedSpotifyPlaylist
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.repository.SpotifyLibraryRepository
import com.maxrave.domain.utils.LocalResource
import com.maxrave.domain.utils.Resource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.utils.SpotifyTrackMatcher
import com.maxrave.simpmusic.viewModel.base.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json

internal val spotifyLibraryRevision = MutableStateFlow(0L)

/** What the screen shows. Everything is derived from this one object. */
data class SpotifyImportUiState(
    val loggedIn: Boolean = false,
    val loadingPlaylists: Boolean = false,
    val playlists: List<SpotifyPlaylistInfo> = emptyList(),
    val error: SpotifyLibraryError? = null,
    val progress: SpotifyImportProgress? = null,
    val report: SpotifyImportReport? = null,
)

data class SpotifyImportProgress(
    val name: String,
    val processed: Int,
    val total: Int,
)

data class SpotifyImportReport(
    val name: String,
    val total: Int,
    val added: Int,
    /** Already in the local playlist from an earlier import, so not added twice. */
    val alreadyThere: Int,
    /** Local files, podcast episodes and removed tracks: nothing exists to look up. */
    val skippedUnavailable: Int,
    /** No YT Music result agreed on title, artist and length. Shown so the user can add them by hand. */
    val unmatched: List<String>,
    /** The playlist could not be read at all (Spotify-made, or not allowed for this account). */
    val error: SpotifyLibraryError? = null,
    /** Set when the public page may have listed only the first tracks. */
    val truncatedAt: Int? = null,
)

class SpotifyImportViewModel(
    private val spotifyLibraryRepository: SpotifyLibraryRepository,
    private val searchRepository: SearchRepository,
    private val localPlaylistRepository: LocalPlaylistRepository,
    private val preferences: DataStoreManager,
) : BaseViewModel() {
    private val _state = MutableStateFlow(SpotifyImportUiState())
    val state: StateFlow<SpotifyImportUiState> = _state.asStateFlow()

    private var importJob: Job? = null

    private var refreshJob: Job? = null

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            try {
                loadPlaylists()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingPlaylists = false, error = SpotifyLibraryError.NETWORK) }
            }
        }
    }

    private suspend fun loadPlaylists() {
        val loggedIn = spotifyLibraryRepository.isLoggedIn()
        _state.update { it.copy(loggedIn = loggedIn, error = null) }
        if (!loggedIn) {
            _state.update { it.copy(error = SpotifyLibraryError.NOT_LOGGED_IN, playlists = emptyList(), loadingPlaylists = false) }
            return
        }
        _state.update { it.copy(loadingPlaylists = true) }
        when (val result = spotifyLibraryRepository.getPlaylists()) {
            is SpotifyLibraryResult.Success ->
                _state.update { it.copy(loadingPlaylists = false, playlists = result.data) }
            is SpotifyLibraryResult.Failure ->
                _state.update { it.copy(loadingPlaylists = false, error = result.error) }
        }
    }

    private data class Source(
        val id: String,
        val type: String,
        val title: String,
        val thumbnail: String?,
    )

    fun importPlaylist(playlist: SpotifyPlaylistInfo) =
        startImport(playlist.name) {
            val source = Source(playlist.id, "playlist", playlist.name, playlist.thumbnail)
            importLibraryPage(source, spotifyLibraryRepository.getPlaylistTracks(playlist.id))
        }

    fun importLikedSongs() =
        startImport(LIKED_SONGS_TITLE) {
            val source = Source("liked", "collection", LIKED_SONGS_TITLE, null)
            importLibraryPage(source, spotifyLibraryRepository.getLikedTracks())
        }

    private suspend fun importLibraryPage(
        source: Source,
        result: SpotifyLibraryResult<SpotifyTracksPage>,
    ): SpotifyImportReport =
        when (result) {
            is SpotifyLibraryResult.Success -> importTracks(source, result.data)
            is SpotifyLibraryResult.Failure -> {
                if (result.error != SpotifyLibraryError.NOT_ALLOWED) {
                    _state.update { it.copy(error = result.error) }
                }
                failure(source.title, result.error)
            }
        }

    fun importLink(input: String) =
        startImport("Spotify") {
            val detail =
                when (val link = spotifyLibraryRepository.getPlaylistFromLink(input)) {
                    is SpotifyLibraryResult.Failure -> return@startImport failure("Spotify", link.error)
                    is SpotifyLibraryResult.Success -> link.data
                }
            val source = Source(detail.id, detail.type, detail.title, detail.thumbnail)
            val (page, cap) = detail.importPage(spotifyLibraryRepository.isLoggedIn()) {
                spotifyLibraryRepository.getPlaylistTracks(detail.id)
            }
            importTracks(source, page).copy(truncatedAt = cap)
        }

    fun cancelImport() {
        importJob?.cancel()
        _state.update { it.copy(progress = null) }
    }

    fun dismissReport() {
        _state.update { it.copy(report = null) }
    }

    private fun failure(title: String, error: SpotifyLibraryError) =
        SpotifyImportReport(title, 0, 0, 0, 0, emptyList(), error)

    private fun startImport(title: String, run: suspend () -> SpotifyImportReport) {
        if (importJob?.isCompleted == false) return
        importJob =
            viewModelScope.launch {
                _state.update { it.copy(report = null, progress = SpotifyImportProgress(title, 0, 0)) }
                try {
                    val report = try { run() } finally { spotifyLibraryRevision.update { it + 1 } }
                    _state.update { it.copy(progress = null, report = report) }
                } catch (e: CancellationException) {
                    _state.update { it.copy(progress = null) }
                    throw e
                } catch (e: Exception) {
                    Logger.e("SpotifyImport", "Failed to read Spotify data")
                    _state.update { it.copy(progress = null, report = failure(title, SpotifyLibraryError.NETWORK)) }
                }
            }
    }

    private suspend fun importTracks(source: Source, page: SpotifyTracksPage): SpotifyImportReport =
        try {
            saveTracks(source, page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e("SpotifyImport", "Failed to save playlist")
            failure(source.title, SpotifyLibraryError.SAVE_FAILED)
        }

    private suspend fun saveTracks(source: Source, page: SpotifyTracksPage): SpotifyImportReport {
        val title = source.title
        val tracks = page.tracks
        if (tracks.isEmpty()) {
            return SpotifyImportReport(title, 0, 0, 0, page.skippedUnavailable, emptyList())
        }
        val playlistId = findOrCreateLocalPlaylist(source)
        val inPlaylist = localPlaylistRepository.getPlaylistRows(playlistId).map { it.songId }.toHashSet()

        val mappingKey = "ondaliry.spotify.tracks.$playlistId"
        val known = preferences.getString(mappingKey).first()?.takeIf { it.isNotBlank() }?.let {
            Json.decodeFromString<Map<String, String>>(it)
        }.orEmpty().toMutableMap()
        var added = 0
        var alreadyThere = 0
        val unmatched = ArrayList<String>()
        val gate = Semaphore(SEARCH_PARALLELISM)

        // Searches run in parallel, but writes happen one by one in Spotify's order afterwards: the
        // local playlist derives each new position from its current length, so concurrent adds would collide.
        for ((index, chunk) in tracks.chunked(CHUNK_SIZE).withIndex()) {
            val matches =
                coroutineScope {
                    chunk
                        .map { track -> async(Dispatchers.IO) { gate.withPermit {
                            if (known[track.id] in inPlaylist || "spotify:track:${track.id}" in inPlaylist) null
                            else findOnYtMusic(track)
                        } } }
                        .awaitAll()
                }
            for ((track, match) in chunk.zip(matches)) {
                if (known[track.id] in inPlaylist || "spotify:track:${track.id}" in inPlaylist) {
                    alreadyThere++
                    continue
                }
                if (match == null) {
                    unmatched += "${track.artists.firstOrNull().orEmpty()} - ${track.title}".trim(' ', '-')
                }
                val song = match?.toTrack()?.toSongEntity() ?: track.pendingLocalSong()
                if (song.videoId in inPlaylist) {
                    alreadyThere++
                    continue
                }
                localPlaylistRepository
                    .addTrackToLocalPlaylist(
                        id = playlistId,
                        song = song,
                        successMessage = "",
                        updatedYtMessage = "",
                        errorMessage = "",
                    ).first { it !is LocalResource.Loading }
                    .also { check(it is LocalResource.Success) }
                known[track.id] = song.videoId
                inPlaylist.add(song.videoId)
                added++
            }
            preferences.putString(mappingKey, Json.encodeToString(known))
            _state.update {
                it.copy(progress = SpotifyImportProgress(title, minOf((index + 1) * CHUNK_SIZE, tracks.size), tracks.size))
            }
        }
        return SpotifyImportReport(
            name = title,
            total = tracks.size,
            added = added,
            alreadyThere = alreadyThere,
            skippedUnavailable = page.skippedUnavailable,
            unmatched = unmatched,
        )
    }

    private suspend fun findOnYtMusic(track: SpotifyTrackInfo) =
        try {
            when (val result = searchRepository.searchSongsFirstPage(SpotifyTrackMatcher.searchQuery(track))) {
                is Resource.Success -> SpotifyTrackMatcher.bestMatch(track, result.data.orEmpty())
                is Resource.Error -> null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("SpotifyImport", "search failed for '${track.title}': ${e.message}")
            null
        }

    // Keep the source ID even if the user renames a playlist. A YouTube-linked destination
    // would also write each imported song to YouTube, so only reuse local playlists.
    private suspend fun findOrCreateLocalPlaylist(source: Source): Long {
        val links = Json.decodeFromString<List<SyncedSpotifyPlaylist>>(preferences.spotifySyncedPlaylists.first())
        val previous = links.firstOrNull { it.spotifyId == source.id && it.type == source.type }
        val playlists = localPlaylistRepository.getAllLocalPlaylists().first()
        val local = playlists.filter { it.youtubePlaylistId == null }
        local.firstOrNull { it.id == previous?.localPlaylistId }?.let { return it.id }

        val base = if (source.type == "collection") source.title else "${source.title} (Spotify)"
        // Older imports only had a title. Never claim a playlist mapped to another source.
        val legacy = local.firstOrNull { entry ->
            entry.title == base && links.none { it.localPlaylistId == entry.id }
        }
        val id = legacy?.id ?: run {
            val titles = playlists.map { it.title }.toSet()
            var title = base
            var suffix = 2
            while (title in titles) title = "$base (${suffix++})"
            localPlaylistRepository
                .insertLocalPlaylist(LocalPlaylistEntity(title = title, thumbnail = source.thumbnail), successMessage = "")
                .first { it !is LocalResource.Loading }
                .also { check(it is LocalResource.Success) }
            localPlaylistRepository.getAllLocalPlaylists().first().single {
                it.title == title && it.youtubePlaylistId == null
            }.id
        }
        val mapping = SyncedSpotifyPlaylist(source.id, source.type, source.title, id, thumbnail = source.thumbnail)
        preferences.setSpotifySyncedPlaylists(Json.encodeToString(links.filterNot { it == previous } + mapping))
        return id
    }

    private companion object {
        const val LIKED_SONGS_TITLE = "Spotify Liked Songs"
        const val CHUNK_SIZE = 8
        const val SEARCH_PARALLELISM = 4
    }
}

// A real playlist row keeps the Spotify position and original metadata until the user binds audio.
internal fun SpotifyTrackInfo.pendingLocalSong(): SongEntity {
    val seconds = (durationMs / 1000).toInt()
    return SongEntity(
        videoId = "spotify:track:$id", title = title, artistName = artists, albumName = albumName,
        durationSeconds = seconds, duration = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
        thumbnails = thumbnail, isAvailable = true, isExplicit = false, likeStatus = "",
        category = "Spotify", resultType = "Song", videoType = "MUSIC_VIDEO_TYPE_ATV",
    )
}

/** Keep the authorized page in its original order. Public pages can be capped. */
internal suspend fun SpotifyPlaylistDetail.importPage(
    signedIn: Boolean,
    fetch: suspend () -> SpotifyLibraryResult<SpotifyTracksPage>,
): Pair<SpotifyTracksPage, Int?> {
    if (type == "playlist" && signedIn) {
        val full = fetch()
        if (full is SpotifyLibraryResult.Success && full.data.tracks.size >= tracks.size) {
            return full.data to null
        }
    }
    val cap = listedCount.takeIf { type == "playlist" && (it == 50 || it == 100) }
    return SpotifyTracksPage(tracks, skippedUnavailable) to cap
}
