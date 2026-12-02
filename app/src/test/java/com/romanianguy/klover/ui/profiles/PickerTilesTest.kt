package com.romanianguy.klover.ui.profiles

import com.romanianguy.klover.data.profiles.SavedProfile
import com.romanianguy.klover.data.servers.MergeGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerTilesTest {
    private fun profile(key: String, used: Long = 0) = SavedProfile(key = key, serverUrl = "https://$key", username = key, sealed = "s", usedAt = used)

    @Test
    fun everyProfileOnEveryServerGetsATile() {
        val tiles = pickerTiles(listOf(profile("a"), profile("b"), profile("c")), emptyList())
        assertEquals(listOf("a", "b", "c"), tiles.map { it.profile.key })
        assertTrue(tiles.none { it.merged })
    }

    @Test
    fun mergedProfilesAreOneTileStandingForTheOneUsedLast() {
        val all = listOf(profile("a", used = 5), profile("b", used = 9), profile("c"))
        val tiles = pickerTiles(all, listOf(MergeGroup(listOf("a", "b"), "g")))
        assertEquals(2, tiles.size)
        val merged = tiles.first { it.merged }
        assertEquals("b", merged.profile.key)
        assertEquals(listOf("a", "b"), merged.members.map { it.key })
        assertTrue(merged.holds("a"))
        assertFalse(merged.holds("c"))
        assertFalse(merged.holds(null))
    }

    @Test
    fun aGroupWithAMissingProfileStillShowsTheOnesThatAreThere() {
        val tiles = pickerTiles(listOf(profile("a")), listOf(MergeGroup(listOf("a", "gone"), "g")))
        assertEquals(listOf("a"), tiles.map { it.profile.key })
    }
}
