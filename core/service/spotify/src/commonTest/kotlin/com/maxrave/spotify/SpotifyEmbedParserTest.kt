package com.maxrave.spotify

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SpotifyEmbedParserTest {
    @Test
    fun readsMultilinePageWithExtraFields() {
        val html = """
            <script type="application/json" id = '__NEXT_DATA__'>
            {"props":{"pageProps":{"state":{"data":{"entity":{
                "type":"album", "title":"Test", "extra":true, "trackList":[null, {"title":"A"}]
            }}}}}}
            </script>
        """.trimIndent()
        val entity = parseSpotifyEmbed(html)
        assertEquals("Test", entity?.title)
        assertEquals("A", entity?.trackList?.last()?.title)
    }

    @Test
    fun missingOrUnterminatedPageReturnsNoEntity() {
        assertNull(parseSpotifyEmbed("<html></html>"))
        assertNull(parseSpotifyEmbed("""<script id="__NEXT_DATA__">{}"""))
        assertNull(parseSpotifyEmbed("""<script id="__NEXT_DATA__">{}</script>"""))
    }
}
