package com.maxrave.spotify

import com.maxrave.spotify.model.response.spotify.SpotifyEmbedEntity
import com.maxrave.spotify.model.response.spotify.SpotifyEmbedNextData
import kotlinx.serialization.json.Json

private val embedJson =
    Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

private val nextDataTag =
    Regex("""<script\b[^>]*\sid\s*=\s*["']__NEXT_DATA__["'][^>]*>""", RegexOption.IGNORE_CASE)

internal fun parseSpotifyEmbed(html: String): SpotifyEmbedEntity? {
    val start = nextDataTag.find(html)?.range?.last?.plus(1) ?: return null
    val end = html.indexOf("</script>", start, ignoreCase = true)
    if (end < 0) return null
    val nextData = embedJson.decodeFromString<SpotifyEmbedNextData>(html.substring(start, end))
    return nextData.props?.pageProps?.state?.data?.entity
}
