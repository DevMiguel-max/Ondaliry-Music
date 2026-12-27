package com.maxrave.simpmusic.ui.screen.library

import androidx.compose.runtime.*
import com.maxrave.domain.data.entities.SongEntity
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID
import java.util.prefs.Preferences
import javax.sound.sampled.AudioSystem
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter

@Composable
internal actual fun rememberAudioAccess(
    linkId: String?,
    onFiles: (List<SongEntity>, Boolean) -> Unit,
    onError: (Boolean) -> Unit,
): AudioAccess {
    val prefs = remember { Preferences.userRoot().node("com/ondaliry/music/audio") }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    fun load(selected: List<File>?) {
        busy = true
        scope.launch {
            try {
                val songs = withContext(Dispatchers.IO) {
                    val known = prefs.keys().filter { it.startsWith("local:") }.associateBy { File(prefs.get(it, "")) }
                    val input = selected ?: known.keys.toList()
                    input.filter { it.isFile && it.canRead() }.map { file ->
                        val id = linkId?.takeIf { it.startsWith("local:") } ?: known[file] ?: "local:" + UUID.nameUUIDFromBytes(file.absolutePath.toByteArray())
                        val format = runCatching { AudioSystem.getAudioFileFormat(file) }.getOrNull()
                        val seconds = format?.let { (it.frameLength / it.format.frameRate).toInt().coerceAtLeast(0) } ?: 0
                        prefs.put(linkId ?: id, file.absolutePath)
                        SongEntity(videoId = id, title = format?.getProperty("title")?.toString() ?: file.nameWithoutExtension,
                            artistName = listOf(format?.getProperty("author")?.toString() ?: "—"), albumName = file.parentFile?.name,
                            durationSeconds = seconds, duration = "%d:%02d".format(seconds / 60, seconds % 60),
                            isAvailable = true, isExplicit = false, likeStatus = "", videoType = "MUSIC_VIDEO_TYPE_ATV",
                            category = "Local", resultType = "Song")
                    }.also { prefs.flush() }
                }
                if (selected != null && songs.isEmpty()) onError(false) else onFiles(songs, selected != null)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { onError(false) }
            finally { busy = false }
        }
    }
    fun choose(directory: Boolean) {
        val extensions = arrayOf("mp3", "wav", "flac", "m4a", "ogg", "aac", "opus", "aiff", "wma", "webm", "alac")
        SwingUtilities.invokeLater {
            val chooser = JFileChooser().apply {
                isMultiSelectionEnabled = !directory && linkId == null
                if (directory) fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                else fileFilter = FileNameExtensionFilter("Audio", *extensions)
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) scope.launch {
                val chosen = when {
                    directory -> withContext(Dispatchers.IO) {
                        chooser.selectedFile.listFiles().orEmpty().filter { it.extension.lowercase() in extensions }
                    }
                    linkId != null -> listOf(chooser.selectedFile)
                    else -> chooser.selectedFiles.toList()
                }
                load(chosen)
            }
        }
    }
    LaunchedEffect(Unit) { if (linkId == null) load(null) }
    return AudioAccess({ choose(false) }, { choose(true) }, { prefs.get(it, null) != null }, { prefs.remove(it) }, busy)
}
