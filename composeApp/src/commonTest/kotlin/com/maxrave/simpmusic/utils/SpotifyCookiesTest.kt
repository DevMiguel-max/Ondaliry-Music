package com.maxrave.simpmusic.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyCookiesTest {
    @Test
    fun readsValuesWithPaddingAndSkipsInvalidParts() {
        assertEquals("sample==", spotifySession("other=1;invalid;sp_dc=sample==; another=2"))
        assertNull(spotifySession("malformed; sp_dc= ;other=2"))
        assertNull(spotifySession("other=value"))
    }
}
