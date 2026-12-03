package com.romanianguy.klover.data.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AniListApiTest {
    @Test
    fun theViewerIsRead() {
        assertEquals(TrackUser(7, "reader"), parseViewer("""{"data":{"Viewer":{"id":7,"name":"reader"}}}"""))
        assertNull(parseViewer("""{"data":{"Viewer":null}}"""))
        assertNull(parseViewer("not json"))
    }

    @Test
    fun aSearchGivesTitlesCoversAndCounts() {
        val json = """{"data":{"Page":{"media":[
            {"id":1,"title":{"romaji":"Ao no Hako","english":"Blue Box","native":"アオのハコ"},"synonyms":["Blue Box 2"],
             "coverImage":{"large":"https://x/c.jpg"},"chapters":null,"volumes":0,"format":"MANGA"},
            {"id":2,"title":{"romaji":null,"english":null,"native":null},"synonyms":[]}
        ]}}}"""
        val found = parseSearch(json)
        assertEquals(1, found.size)
        val media = found.single()
        assertEquals("Blue Box", media.title)
        assertEquals(setOf("Ao no Hako", "アオのハコ", "Blue Box 2"), media.synonyms.toSet())
        assertEquals("https://x/c.jpg", media.cover)
        assertNull(media.chapters)
        assertNull(media.volumes)
    }

    @Test
    fun anEntryComesWithItsMedia() {
        val json = """{"data":{"Media":{"id":9,"title":{"romaji":"Short One"},"synonyms":[],"chapters":10,"volumes":3,
            "mediaListEntry":{"id":55,"status":"PAUSED","progress":4,"progressVolumes":1,"score":85}}}}"""
        val tracked = parseTracked(json)!!
        assertEquals(10, tracked.media.chapters)
        assertEquals(TrackEntry(55, TrackStatus.Paused, 4, 1, 85), tracked.entry)
    }

    @Test
    fun aMediaNotOnTheListHasNoEntry() {
        val json = """{"data":{"Media":{"id":9,"title":{"romaji":"Short One"},"synonyms":[],"mediaListEntry":null}}}"""
        assertNull(parseTracked(json)!!.entry)
    }

    @Test
    fun theSavedEntryIsRead() {
        val json = """{"data":{"SaveMediaListEntry":{"id":3,"status":"CURRENT","progress":2,"progressVolumes":0,"score":0}}}"""
        assertEquals(TrackEntry(3, TrackStatus.Reading, 2, 0, 0), parseSaved(json))
        assertNull(parseSaved("""{"errors":[{"message":"x"}],"data":null}"""))
    }

    @Test
    fun aMutationAsksOnlyForWhatChanges() {
        val query = saveMutation(EntryChange(progress = 5))
        assertTrue("progress:\$p" in query)
        assertFalse("status:" in query.substringAfter("SaveMediaListEntry"))
        assertFalse("scoreRaw" in query)
        val full = saveMutation(EntryChange(TrackStatus.Completed, 10, 3, 80, FuzzyDate(2026, 1, 1), FuzzyDate(2026, 12, 3)))
        for (arg in listOf("status:\$st", "progress:\$p", "progressVolumes:\$pv", "scoreRaw:\$sc", "startedAt:\$sa", "completedAt:\$ca")) {
            assertTrue(arg, arg in full)
        }
    }

    @Test
    fun theTokenIsTakenFromTheRedirect() {
        assertEquals("abc.def", tokenFromRedirect("access_token=abc.def&token_type=Bearer&expires_in=31536000"))
        assertNull(tokenFromRedirect("error=access_denied"))
        assertNull(tokenFromRedirect(null))
        assertNull(tokenFromRedirect("access_token="))
    }

    @Test
    fun anInvalidTokenIsRecognised() {
        assertTrue(mentionsInvalidToken("""{"errors":[{"message":"Invalid token","status":400}]}"""))
        assertFalse(mentionsInvalidToken("""{"data":{}}"""))
    }
}
