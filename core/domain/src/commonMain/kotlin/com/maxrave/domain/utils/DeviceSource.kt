package com.maxrave.domain.utils

/** IDs without a remote counterpart must never be resolved by a streaming service. */
fun String.requiresDeviceAudio() = startsWith("local:") || startsWith("spotify:track:")

enum class PlaybackRoute { DEVICE, UNAVAILABLE, ONLINE }

fun playbackRoute(id: String, hasBinding: Boolean, accessible: Boolean): PlaybackRoute =
    when {
        hasBinding && accessible -> PlaybackRoute.DEVICE
        hasBinding || id.requiresDeviceAudio() -> PlaybackRoute.UNAVAILABLE
        else -> PlaybackRoute.ONLINE
    }
