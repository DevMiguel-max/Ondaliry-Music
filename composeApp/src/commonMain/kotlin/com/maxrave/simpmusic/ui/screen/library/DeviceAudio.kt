package com.maxrave.simpmusic.ui.screen.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import com.maxrave.common.Config
import com.maxrave.domain.data.entities.LocalPlaylistEntity
import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.repository.LocalPlaylistRepository
import com.maxrave.domain.repository.SearchRepository
import com.maxrave.domain.utils.LocalResource
import com.maxrave.domain.utils.Resource
import com.maxrave.domain.utils.toSongEntity
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import simpmusic.composeapp.generated.resources.*

internal data class AudioAccess(
    val pick: () -> Unit,
    val browse: () -> Unit,
    val linked: (String) -> Boolean,
    val unlink: (String) -> Unit,
    val busy: Boolean,
)

@Composable
internal expect fun rememberAudioAccess(
    linkId: String?,
    onFiles: (List<SongEntity>, Boolean) -> Unit,
    onError: (Boolean) -> Unit,
): AudioAccess

internal fun audioRows(rows: List<SongEntity>, query: String, order: Int): List<SongEntity> =
    rows.distinctBy { it.videoId }.filter { song ->
        listOf(song.title, song.artistName.orEmpty().joinToString(), song.albumName.orEmpty())
            .any { it.contains(query.trim(), ignoreCase = true) }
    }.sortedBy {
        when (order) {
            1 -> it.artistName?.firstOrNull()
            2 -> it.albumName
            else -> it.title
        }?.lowercase()
    }

internal fun pendingSongs(rows: List<SongEntity>, existing: Set<String>) =
    rows.distinctBy { it.videoId }.filterNot { it.videoId in existing }

internal suspend fun LocalPlaylistRepository.saveSelection(id: Long?, name: String, songs: List<SongEntity>): Int {
    val target = id ?: run {
        val title = name.trim()
        require(title.isNotBlank() && getAllLocalPlaylists().first().none { it.title == title })
        check(insertLocalPlaylist(LocalPlaylistEntity(title = title), "").first { it !is LocalResource.Loading } is LocalResource.Success)
        getAllLocalPlaylists().first().single { it.title == title }.id
    }
    val playlist = getLocalPlaylist(target).first { it !is LocalResource.Loading }.data
    check(playlist != null && playlist.youtubePlaylistId == null)
    val fresh = pendingSongs(songs, getPlaylistRows(target).map { it.songId }.toSet())
    for (song in fresh) {
        val result = addTrackToLocalPlaylist(target, song, "", "", "").first { it !is LocalResource.Loading }
        check(result is LocalResource.Success)
    }
    return fresh.size
}

@Composable
internal fun DeviceAction(link: Boolean = false, action: () -> Unit) {
    TextButton(onClick = action, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (link) Res.string.device_link else Res.string.device_add))
    }
}

@Composable
internal fun DeviceAudioDialog(playlist: Long? = null, link: SongEntity? = null, onClose: () -> Unit) {
    val repo: LocalPlaylistRepository = koinInject()
    val search: SearchRepository = koinInject()
    val player: SharedViewModel = koinInject()
    val scope = rememberCoroutineScope()
    var files by remember { mutableStateOf(emptyList<SongEntity>()) }
    var online by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf(emptyList<SongEntity>()) }
    var selected by remember { mutableStateOf(emptyMap<String, SongEntity>()) }
    var query by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var order by remember { mutableStateOf(0) }
    var destinations by remember { mutableStateOf<List<LocalPlaylistEntity>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf(false) }
    val access = rememberAudioAccess(link?.videoId, { incoming, picked ->
        if (link != null) {
            onClose()
        } else {
            files = if (picked) (incoming + files).distinctBy { it.videoId } else incoming
            if (picked) {
                online = false
                query = ""
                selected = selected + incoming.associateBy { it.videoId }
            }
        }
    }, { partial = it; error = !it })
    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try { block() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = true }
            finally { busy = false }
        }
    }
    val added = stringResource(Res.string.device_added)
    fun save(id: Long?) = runAction {
        val count = repo.saveSelection(id, name, selected.values.toList())
        player.makeToast("$added · $count")
        onClose()
    }
    val localTitle = stringResource(Res.string.device_library)
    val rows = remember(files, query, order, online, results) {
        if (online) results else audioRows(files, query, order)
    }
    Dialog(onDismissRequest = { if (!busy) onClose() }) {
        Surface(shape = MaterialTheme.shapes.extraLarge) {
            Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(link?.title ?: if (destinations != null) stringResource(Res.string.device_destination)
                    else if (playlist == null) localTitle else stringResource(Res.string.device_add),
                    style = MaterialTheme.typography.titleLarge, maxLines = 2)
                if (error || partial) Text(stringResource(if (error) Res.string.device_error else Res.string.device_partial),
                    color = MaterialTheme.colorScheme.error)
                if (busy || access.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (link != null) {
                    val linked = access.linked(link.videoId)
                    Button(onClick = access.pick, enabled = !access.busy) {
                        Text(stringResource(if (linked) Res.string.device_relink else Res.string.device_link))
                    }
                    if (linked && !link.videoId.startsWith("local:")) {
                        TextButton(onClick = { access.unlink(link.videoId); onClose() }) { Text(stringResource(Res.string.device_unlink)) }
                    }
                } else if (destinations != null) {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(Res.string.device_create)) })
                    Button(onClick = { save(null) }, enabled = name.isNotBlank() && !busy) { Text(stringResource(Res.string.device_create)) }
                    LazyColumn(Modifier.weight(1f)) {
                        items(destinations.orEmpty(), key = { it.id }) { item ->
                            TextButton(onClick = { save(item.id) }, enabled = !busy) { Text(item.title) }
                        }
                    }
                } else {
                    Row {
                        TextButton(onClick = access.pick, enabled = !access.busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.device_pick))
                        }
                        TextButton(onClick = { online = false; error = false; access.browse() }, enabled = !access.busy, modifier = Modifier.weight(1f)) {
                            Text(stringResource(if (files.isEmpty()) Res.string.device_browse else Res.string.device_retry))
                        }
                    }
                    OutlinedTextField(query, { query = it; online = false }, singleLine = true, label = { Text(stringResource(Res.string.search)) })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { order = (order + 1) % 3; online = false }) {
                            Text(stringResource(listOf(Res.string.device_title, Res.string.device_artist, Res.string.device_album)[order]) + " ↕")
                        }
                        if (playlist != null) TextButton(enabled = query.isNotBlank() && !busy, onClick = {
                            val text = query.trim()
                            runAction {
                                val response = search.searchSongsFirstPage(text)
                                check(response is Resource.Success)
                                if (text == query.trim()) {
                                    results = response.data.orEmpty().distinctBy { it.videoId }.map { it.toTrack().toSongEntity() }
                                    online = true
                                }
                            }
                        }) { Text(stringResource(Res.string.device_online)) }
                    }
                    LazyColumn(Modifier.weight(1f)) {
                        if (rows.isEmpty()) item { Text(stringResource(if (online || query.isNotBlank()) Res.string.no_results_found else Res.string.device_empty)) }
                        items(rows, key = { it.videoId }) { song ->
                            val checked = song.videoId in selected
                            Row(Modifier.fillMaxWidth().clickable {
                                selected = if (checked) selected - song.videoId else selected + (song.videoId to song)
                            }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked, null)
                                AsyncImage(song.thumbnails, null, Modifier.padding(horizontal = 6.dp).size(36.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(song.title, maxLines = 2)
                                    Text(listOfNotNull(song.artistName?.joinToString(), song.albumName, song.duration).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall, maxLines = 2)
                                }
                                TextButton(onClick = {
                                    player.setQueueData(QueueData.Data(listTracks = rows.map { it.toTrack() },
                                        firstPlayedTrack = song.toTrack(), playlistName = localTitle))
                                    player.loadMediaItem(song, Config.PLAYLIST_CLICK, rows.indexOf(song))
                                    onClose()
                                }) { Text("▶") }
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (destinations != null) destinations = null else onClose() }, enabled = !busy) {
                        Text(stringResource(Res.string.cancel))
                    }
                    if (link == null && destinations == null) Button(enabled = selected.isNotEmpty() && !busy && !access.busy,
                        onClick = {
                            if (playlist != null) save(playlist)
                            else runAction { destinations = repo.getAllLocalPlaylists().first().filter { it.youtubePlaylistId == null } }
                        }) { Text(stringResource(Res.string.device_add) + " (${selected.size})") }
                }
            }
        }
    }
}
