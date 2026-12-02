package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.model.PagedResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MergedLibraryPagerTest {
    // a server that keeps its series in name order and hands them out a page at a time, like Kavita does
    private class Server(override val profileKey: String, titles: List<String>, var away: Boolean = false) : MediaSource {
        override val kind = ServerKind.Kavita
        private val all = titles.sortedWith(String.CASE_INSENSITIVE_ORDER).mapIndexed { i, t ->
            SourceSeries(SeriesRef(profileKey, "$i"), kind, t, t, null, 10, 0)
        }
        var asked = 0
        var wantToReadAsked = false

        override suspend fun libraries() = emptyList<SourceLibrary>()

        override suspend fun series(libraryId: String?, query: String, page: Int, pageSize: Int, wantToRead: Boolean): PagedResult<SourceSeries> {
            asked++
            if (wantToRead) wantToReadAsked = true
            if (away) error("unreachable")
            val matching = all.filter { it.title.contains(query, ignoreCase = true) }
            val items = matching.drop((page - 1) * pageSize).take(pageSize)
            return PagedResult(items, page, (matching.size + pageSize - 1) / pageSize, matching.size)
        }

        override suspend fun chapters(seriesId: String) = emptyList<SourceChapter>()

        override suspend fun saveProgress(seriesId: String, chapter: SourceChapter, pagesRead: Int) = Unit

        override suspend fun setWantToRead(seriesId: String, add: Boolean) = Unit
    }

    private suspend fun everything(pager: MergedLibraryPager): List<MergedSeries> {
        var guard = 0
        while (!pager.finished && guard++ < 50) pager.loadMore()
        return pager.items
    }

    @Test
    fun twoServersComeOutInOneNameOrderAcrossPages() = runTest {
        val a = Server("a", listOf("Akira", "Berserk", "Dorohedoro", "Gantz", "Naruto"))
        val b = Server("b", listOf("Bleach", "Claymore", "Fruits Basket", "Monster", "Zetman"))
        val pager = MergedLibraryPager(listOf(a, b), pageSize = 2)
        val titles = everything(pager).map { it.title }
        assertEquals(
            listOf("Akira", "Berserk", "Bleach", "Claymore", "Dorohedoro", "Fruits Basket", "Gantz", "Monster", "Naruto", "Zetman"),
            titles,
        )
    }

    @Test
    fun theSameSeriesOnBothServersIsOneCardEvenWhenItsCopiesArriveOnDifferentPages() = runTest {
        val a = Server("a", listOf("Akira", "Berserk", "Monster", "Naruto", "One Piece"))
        val b = Server("b", listOf("Zetman", "One Piece", "Monster", "Bleach"))
        val cards = everything(MergedLibraryPager(listOf(a, b), pageSize = 2))
        val shared = cards.filter { it.onSeveralServers }.map { it.title }
        assertEquals(listOf("Monster", "One Piece"), shared)
        assertEquals(7, cards.size)
    }

    @Test
    fun aServerThatCannotBeReachedIsLeftOutAndReported() = runTest {
        val a = Server("a", listOf("Akira", "Berserk"))
        val b = Server("b", listOf("Bleach"), away = true)
        val pager = MergedLibraryPager(listOf(a, b), pageSize = 5)
        assertEquals(listOf("Akira", "Berserk"), everything(pager).map { it.title })
        assertEquals(listOf("b"), pager.unreachable)
    }

    @Test
    fun theSearchGoesToEveryServer() = runTest {
        val a = Server("a", listOf("Akira", "One Piece"))
        val b = Server("b", listOf("One Punch Man", "Bleach"))
        val cards = everything(MergedLibraryPager(listOf(a, b), query = "one"))
        assertEquals(listOf("One Piece", "One Punch Man"), cards.map { it.title })
    }

    @Test
    fun aPageOfOneNameDoesNotStopTheReading() = runTest {
        val a = Server("a", List(6) { "Untitled" })
        val b = Server("b", List(6) { "Untitled" })
        val cards = everything(MergedLibraryPager(listOf(a, b), pageSize = 3))
        assertEquals(6, cards.size)
        assertTrue(cards.count { it.onSeveralServers } >= 1)
    }

    @Test
    fun theWantToReadShelvesOfBothServersAreMergedToo() = runTest {
        val a = Server("a", listOf("Akira"))
        val b = Server("b", listOf("Akira", "Bleach"))
        val pager = MergedLibraryPager(listOf(a, b), wantToRead = true)
        val cards = everything(pager)
        assertEquals(listOf("Akira", "Bleach"), cards.map { it.title })
        assertTrue(cards.first().onSeveralServers)
        assertTrue(a.wantToReadAsked && b.wantToReadAsked)
    }

    @Test
    fun anEmptyServerIsNotAProblem() = runTest {
        val pager = MergedLibraryPager(listOf(Server("a", emptyList()), Server("b", listOf("Akira"))), pageSize = 2)
        assertEquals(listOf("Akira"), everything(pager).map { it.title })
        assertTrue(pager.finished)
        assertFalse(pager.unreachable.isNotEmpty())
    }
}
