package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.network.KavitaJson
import com.romanianguy.klover.data.profiles.SavedProfile
import com.romanianguy.klover.data.session.Session
import com.romanianguy.klover.data.session.accountKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ServersTest {
    private fun series(profile: String, id: String, title: String, read: Int = 0, kind: ServerKind = ServerKind.Kavita) =
        SourceSeries(SeriesRef(profile, id), kind, title, title, null, 100, read)

    private class Rig {
        val keys = MutableStateFlow(setOf("a", "b", "c"))
        val file = File(Files.createTempDirectory("merges").toFile(), "merges.json")
        fun store() = MergeStore(file, CoroutineScope(Job() + Dispatchers.Unconfined), keys)
    }

    @Test
    fun aProfileSavedBeforeServerKindsExistedIsKavita() {
        val old = """{"key":"k","serverUrl":"https://x","username":"sam","sealed":"s"}"""
        assertEquals(ServerKind.Kavita, KavitaJson.decodeFromString(SavedProfile.serializer(), old).kind)
    }

    @Test
    fun aKavitaAccountKeepsItsKeyAndAnotherKindNeverSharesIt() {
        val kavita = Session("https://x", "t", null, "k", "sam", 2)
        // stored stats are filed under this key, so it must never change
        assertEquals("7845f024aa86429a", accountKey(kavita))
        assertFalse(accountKey(kavita) == accountKey(kavita.copy(kind = ServerKind.Komga)))
    }

    @Test
    fun mergingNeedsTwoProfilesAndOneGroupHoldsThem() {
        val store = Rig().store()
        assertFalse(store.merge(listOf("a")))
        assertFalse(store.merge(listOf("a", "a")))
        assertTrue(store.groups.value.isEmpty())
        assertFalse(store.showsBadges("a"))

        assertTrue(store.merge(listOf("a", "b")))
        assertEquals(listOf("a", "b"), store.groupOf("a")?.keys)
        assertTrue(store.showsBadges("b"))
        assertFalse(store.showsBadges("c"))
    }

    @Test
    fun mergingAProfileThatIsAlreadyMergedJoinsItsGroup() {
        val store = Rig().store()
        store.merge(listOf("a", "b"))
        store.merge(listOf("b", "c"))
        assertEquals(1, store.groups.value.size)
        assertEquals(listOf("a", "b", "c"), store.groups.value.single().keys)
    }

    @Test
    fun aGroupEndsWhenOneProfileIsLeft() {
        val store = Rig().store()
        store.merge(listOf("a", "b", "c"))
        store.unmerge("c")
        assertEquals(listOf("a", "b"), store.groupOf("a")?.keys)
        store.unmerge("a")
        assertTrue(store.groups.value.isEmpty())
        assertFalse(store.showsBadges("b"))
    }

    @Test
    fun aRemovedProfileLeavesItsGroup() {
        val rig = Rig()
        val store = rig.store()
        store.merge(listOf("a", "b"))
        rig.keys.value = setOf("a", "c")
        assertTrue(store.groups.value.isEmpty())
    }

    @Test
    fun mergesComeBackAfterARestart() {
        val rig = Rig()
        rig.store().merge(listOf("a", "c"))
        assertEquals(listOf("a", "c"), rig.store().groupOf("c")?.keys)
    }

    @Test
    fun theSameSeriesOnTwoServersIsOneCardWithBothCopies() {
        val merged = mergeListings(
            listOf(
                listOf(series("a", "1", "One Piece", read = 10), series("a", "2", "Berserk")),
                listOf(series("b", "x", "one  piece!", read = 40, kind = ServerKind.Komga)),
            ),
        )
        assertEquals(2, merged.size)
        val onePiece = merged.single { it.title == "One Piece" }
        assertTrue(onePiece.onSeveralServers)
        assertEquals(listOf("a", "b"), onePiece.entries.map { it.ref.profileKey })
        assertEquals("the copy read furthest opens", "b", onePiece.primary.ref.profileKey)
        assertFalse(merged.single { it.title == "Berserk" }.onSeveralServers)
    }

    @Test
    fun aTieOpensTheFirstMergedCopy() {
        val merged = mergeListings(listOf(listOf(series("a", "1", "Akira")), listOf(series("b", "1", "Akira"))))
        assertEquals("a", merged.single().primary.ref.profileKey)
    }

    @Test
    fun twoSeriesWithOneNameOnTheSameServerStayTwoCards() {
        val merged = mergeListings(
            listOf(
                listOf(series("a", "1", "Dragon Ball"), series("a", "2", "Dragon Ball")),
                listOf(series("b", "9", "Dragon Ball")),
            ),
        )
        assertEquals(2, merged.size)
        assertEquals(listOf(2, 1), merged.map { it.entries.size })
    }

    @Test
    fun accentsDoNotKeepTwoCopiesApart() {
        val merged = mergeListings(listOf(listOf(series("a", "1", "Pokémon")), listOf(series("b", "1", "POKEMON"))))
        assertEquals(1, merged.size)
    }

    @Test
    fun aTitleWithNothingToCompareIsNeverJoined() {
        val merged = mergeListings(listOf(listOf(series("a", "1", "!!!")), listOf(series("b", "1", "???"))))
        assertEquals(2, merged.size)
    }

    @Test
    fun theMergedLibraryIsInNameOrder() {
        val merged = mergeListings(
            listOf(listOf(series("a", "1", "Naruto"), series("a", "2", "akira")), listOf(series("b", "1", "Berserk"))),
        )
        assertEquals(listOf("akira", "Berserk", "Naruto"), merged.map { it.title })
    }

    @Test
    fun theListenerIsToldBeforeTheGroupIsPublished() {
        val store = Rig().store()
        var seenInGroups: List<MergeGroup>? = null
        val told = ArrayList<String>()
        store.listener = object : MergeListener {
            override fun joined(group: MergeGroup, joined: List<String>) {
                seenInGroups = store.groups.value
                told += "joined ${group.keys} $joined"
            }

            override fun left(groupId: String, key: String, groupEnded: Boolean) {
                told += "left $key ended=$groupEnded"
            }
        }
        store.merge(listOf("a", "b"))
        assertTrue("shared data is gathered before anything can read it", seenInGroups!!.isEmpty())
        store.merge(listOf("c", "a"))
        store.unmerge("c")
        store.unmerge("a")
        assertEquals(
            listOf(
                "joined [a, b] [a, b]",
                "joined [a, b, c] [c]",
                "left c ended=false",
                "left a ended=true",
                "left b ended=true",
            ),
            told,
        )
    }

    @Test
    fun aGroupKeepsItsIdWhileItGrowsAndShrinks() {
        var next = 0
        val rig = Rig()
        val store = MergeStore(rig.file, CoroutineScope(Job() + Dispatchers.Unconfined), rig.keys, newId = { "id${next++}" })
        store.merge(listOf("a", "b"))
        store.merge(listOf("b", "c"))
        store.unmerge("c")
        assertEquals("id0", store.groupOf("a")?.id)
    }

    @Test
    fun theCopyReadFurthestOpensAndATieGoesToTheSignedInProfile() {
        val behind = series("a", "1", "Akira", read = 20)
        val ahead = series("b", "1", "Akira", read = 80)
        val card = MergedSeries("Akira", listOf(behind, ahead))
        assertEquals("b", card.primaryFor("a").ref.profileKey)
        val tied = MergedSeries("Akira", listOf(series("a", "1", "Akira", read = 30), series("b", "1", "Akira", read = 30)))
        assertEquals("b", tied.primaryFor("b").ref.profileKey)
        assertEquals("a", tied.primaryFor(null).ref.profileKey)
    }

    @Test
    fun anUnmergedProfileKeepsReadingItsStatsFromItsOwnFolder() {
        val groups = listOf(MergeGroup(listOf("a", "b"), "g1"))
        assertEquals("c", com.romanianguy.klover.data.session.sharedKey("c", groups))
        assertEquals("a", com.romanianguy.klover.data.session.sharedKey("a", emptyList()))
        assertNull(com.romanianguy.klover.data.session.sharedKey(null, groups))
        // both merged accounts read one folder
        assertEquals("shared-g1", com.romanianguy.klover.data.session.sharedKey("a", groups))
        assertEquals("shared-g1", com.romanianguy.klover.data.session.sharedKey("b", groups))
        // a group that has no id yet (from a build before ids) shares nothing
        assertEquals("a", com.romanianguy.klover.data.session.sharedKey("a", listOf(MergeGroup(listOf("a", "b")))))
    }
}
