package com.maxrave.simpmusic.utils

internal fun spotifyCookies(header: String): List<Pair<String, String>> =
    header.split(';').mapNotNull { part ->
        val separator = part.indexOf('=')
        if (separator <= 0) return@mapNotNull null
        val key = part.substring(0, separator).trim()
        if (key.isEmpty()) return@mapNotNull null
        key to part.substring(separator + 1).trim()
    }

internal fun spotifySession(header: String): String? =
    spotifyCookies(header).firstOrNull { (key, value) -> key == "sp_dc" && value.isNotBlank() }?.second
