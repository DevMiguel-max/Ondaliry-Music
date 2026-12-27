package com.maxrave.data.repository

import com.maxrave.domain.data.model.spotify.SpotifyPlaylistDetail
import com.maxrave.domain.data.model.spotify.SpotifyTrackInfo
import com.maxrave.spotify.model.response.spotify.SpotifyEmbedEntity

private val spotifyId = Regex("[A-Za-z0-9]{22}")
private val webLink =
    Regex(
        """(?:https?://)?open\.spotify\.com/(?:intl-[a-z-]+/)?(?:embed/)?(playlist|album)/([a-z0-9]{22})/?(?:[?#]\S*)?""",
        RegexOption.IGNORE_CASE,
    )
private val spotifyUri = Regex("""spotify:(playlist|album):([a-zA-Z0-9]{22})""")

internal data class SpotifyLink(val type: String, val id: String)

internal fun parseSpotifyLink(input: String): SpotifyLink? {
    val text = input.trim()
    if (spotifyId.matches(text)) return SpotifyLink("playlist", text)
    val match = webLink.matchEntire(text) ?: spotifyUri.matchEntire(text) ?: return null
    return SpotifyLink(match.groupValues[1].lowercase(), match.groupValues[2])
}

internal fun SpotifyEmbedEntity.toDetail(link: SpotifyLink): SpotifyPlaylistDetail {
    val cover = visualIdentity?.image?.filter { it.url.isNotBlank() }?.maxByOrNull { it.maxWidth ?: 0 }?.url
    val collectionName = name.ifBlank { title.orEmpty() }.ifBlank { "Spotify ${link.type}" }
    val seen = mutableSetOf<String>()
    var skipped = 0
    val tracks =
        trackList.mapNotNull { item ->
            val uri = item?.uri.orEmpty()
            val trackId = uri.removePrefix("spotify:track:")
            val trackTitle = item?.title.orEmpty().trim()
            if (!uri.startsWith("spotify:track:") || !spotifyId.matches(trackId) || trackTitle.isEmpty() || item == null) {
                skipped++
                return@mapNotNull null
            }
            if (!seen.add(trackId)) return@mapNotNull null
            SpotifyTrackInfo(
                id = trackId,
                title = trackTitle,
                artists = item.subtitle.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() },
                durationMs = item.duration ?: 0L,
                albumName = collectionName.takeIf { link.type == "album" },
                thumbnail = cover,
            )
        }
    return SpotifyPlaylistDetail(
        id = link.id,
        type = link.type,
        title = collectionName,
        author = subtitle,
        thumbnail = cover,
        tracks = tracks,
        skippedUnavailable = skipped,
        listedCount = trackList.size,
    )
}
