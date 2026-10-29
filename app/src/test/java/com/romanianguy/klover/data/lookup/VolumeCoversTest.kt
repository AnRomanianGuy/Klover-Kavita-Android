package com.romanianguy.klover.data.lookup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeCoversTest {
    private fun cover(volume: String?, file: String, locale: String? = null): String {
        val v = if (volume == null) "null" else "\"$volume\""
        val l = if (locale == null) "null" else "\"$locale\""
        return """{"id":"c","type":"cover_art","attributes":{"volume":$v,"fileName":"$file","locale":$l}}"""
    }

    private fun body(vararg items: String) = """{"result":"ok","data":[${items.joinToString(",")}]}"""

    @Test
    fun eachVolumeGetsItsPicture() {
        val found = parseCovers(body(cover("1", "a.jpg", "ja"), cover("2", "b.png", "ja")), "m1")
        assertEquals(
            mapOf(
                1 to "https://uploads.mangadex.org/covers/m1/a.jpg.512.jpg",
                2 to "https://uploads.mangadex.org/covers/m1/b.png.512.jpg",
            ),
            found,
        )
    }

    @Test
    fun theJapaneseCoverComesBeforeTheEnglishOneAndAnyOtherLast() {
        val found = parseCovers(body(cover("1", "other.jpg", "fr"), cover("1", "en.jpg", "en"), cover("1", "ja.jpg", "ja")), "m")
        assertEquals("https://uploads.mangadex.org/covers/m/ja.jpg.512.jpg", found[1])
        val noJapanese = parseCovers(body(cover("1", "other.jpg", "fr"), cover("1", "en.jpg", "en")), "m")
        assertEquals("https://uploads.mangadex.org/covers/m/en.jpg.512.jpg", noJapanese[1])
    }

    @Test
    fun aCoverWithoutAWholeVolumeNumberIsLeftOut() {
        val found = parseCovers(body(cover(null, "x.jpg"), cover("", "y.jpg"), cover("1.5", "z.jpg"), cover("0", "w.jpg")), "m")
        assertTrue(found.isEmpty())
    }

    @Test
    fun aFileNameThatIsAPathIsNotTrusted() {
        assertTrue(parseCovers(body(cover("1", "../../evil.jpg")), "m").isEmpty())
    }

    @Test
    fun anythingElseGivesNothing() {
        assertTrue(parseCovers("not json", "m").isEmpty())
        assertTrue(parseCovers("""{"data":[]}""", "m").isEmpty())
    }
}
