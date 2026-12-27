package com.maxrave.simpmusic.ui.screen.library

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.maxrave.domain.data.entities.SongEntity
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

private const val STORE = "ondaliry.audio"
private val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

private fun Context.readAudio(uri: Uri, id: String): SongEntity {
    require(uri.scheme == "content")
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(this, uri)
        fun tag(key: Int) = reader.extractMetadata(key)?.takeUnless { it.isBlank() || it == "<unknown>" }
        require(tag(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
        val title = tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0)?.substringBeforeLast('.') else null
            }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        val seconds = (tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.div(1000) ?: 0).toInt()
        val cover = runCatching {
            val bytes = reader.embeddedPicture ?: return@runCatching null
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            options.inJustDecodeBounds = false
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 768) options.inSampleSize *= 2
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return@runCatching null
            val art = File(cacheDir, "cover-${id.removePrefix("local:")}.jpg")
            art.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            bitmap.recycle()
            Uri.fromFile(art).toString()
        }.getOrNull()
        return SongEntity(videoId = id, title = title, artistName = listOf(tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "—"),
            albumName = tag(MediaMetadataRetriever.METADATA_KEY_ALBUM), durationSeconds = seconds,
            duration = "%d:%02d".format(seconds / 60, seconds % 60), isAvailable = true, isExplicit = false,
            thumbnails = cover, likeStatus = "", videoType = "MUSIC_VIDEO_TYPE_ATV", category = "Local", resultType = "Song")
    } finally {
        reader.release()
    }
}

@Composable
internal actual fun rememberAudioAccess(
    linkId: String?,
    onFiles: (List<SongEntity>, Boolean) -> Unit,
    onError: (Boolean) -> Unit,
): AudioAccess {
    val context = LocalContext.current.applicationContext
    val resolver = context.contentResolver
    val prefs = remember { context.getSharedPreferences(STORE, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val files by rememberUpdatedState(onFiles)
    val error by rememberUpdatedState(onError)
    // Retain metadata only for this browser session. Re-read changed or granted documents.
    val cached = remember { mutableMapOf<Uri, Pair<Long, SongEntity>>() }
    var browsing by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    fun allowed() = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
    fun load(picked: List<Uri>?, scan: Boolean) {
        if (busy || picked?.isEmpty() == true) return
        busy = true
        scope.launch {
            try {
                var failed = false
                val songs = withContext(Dispatchers.IO) {
                    val uris = linkedSetOf<Uri>()
                    val revisions = mutableMapOf<Uri, Long>()
                    val ids = mutableMapOf<Uri, String>()
                    if (picked != null) uris.addAll(picked)
                    else {
                        prefs.all.filterKeys { it.startsWith("picked:") }.forEach { (key, value) ->
                            val uri = Uri.parse(value.toString())
                            ids[uri] = key.removePrefix("picked:")
                            uris.add(uri)
                        }
                        if (scan) {
                            check(allowed())
                            resolver.query(collection, arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATE_MODIFIED), null, null, null)?.use { cursor ->
                                while (cursor.moveToNext()) {
                                    val uri = ContentUris.withAppendedId(collection, cursor.getLong(0))
                                    uris.add(uri)
                                    revisions[uri] = cursor.getLong(1)
                                }
                            }
                        }
                    }
                    if (scan) cached.keys.retainAll(uris)
                    val edit = prefs.edit()
                    val result = uris.mapNotNull { uri ->
                        ensureActive()
                        try {
                            val id = linkId?.takeIf { it.startsWith("local:") } ?: ids[uri] ?: "local:" + UUID.nameUUIDFromBytes(uri.toString().toByteArray())
                            val modified = revisions[uri]
                            val song = cached[uri]?.takeIf { it.first == modified && it.second.videoId == id }?.second
                                ?: context.readAudio(uri, id)
                            if (modified != null) cached[uri] = modified to song
                            if (picked != null) {
                                try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                                catch (denied: SecurityException) {
                                    if (linkId != null) throw denied
                                    failed = true
                                }
                                edit.putString("picked:$id", uri.toString())
                            }
                            if (!prefs.contains(id)) edit.putString(id, uri.toString())
                            else if (linkId == null && prefs.getString(id, null) != uri.toString()) return@mapNotNull null
                            if (linkId != null) edit.putString(linkId, uri.toString())
                            song
                        } catch (e: CancellationException) { throw e }
                        catch (_: Exception) { failed = true; null }
                    }
                    check(edit.commit())
                    result
                }
                if (picked != null && songs.isEmpty()) error(false)
                else {
                    if (failed) error(true)
                    files(songs, picked != null)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error(false) }
            finally { busy = false }
        }
    }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) load(listOf(uri), false) }
    val multiple = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { load(it, false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) { browsing = true; revision++ } else error(false)
    }
    LaunchedEffect(revision) {
        if (linkId == null) {
            if (revision > 0) delay(400)
            while (busy) delay(100)
            load(null, browsing)
        }
    }
    DisposableEffect(browsing) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { revision++ }
        }
        if (browsing) runCatching { resolver.registerContentObserver(collection, true, observer) }
        onDispose { if (browsing) resolver.unregisterContentObserver(observer) }
    }
    return AudioAccess(
        pick = {
            val types = arrayOf("audio/*", "application/ogg", "application/flac")
            try { if (linkId == null) multiple.launch(types) else one.launch(types) }
            catch (_: Exception) { error(false) }
        },
        browse = { if (allowed()) { browsing = true; revision++ } else ask.launch(permission) },
        linked = { prefs.contains(it) },
        unlink = { prefs.edit().remove(it).apply() },
        busy = busy,
    )
}
