package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.model.PagedResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressMirrorTest {
    private fun chapter(id: String, volume: Float?, number: Float?, pages: Int, read: Int = 0) =
        SourceChapter(id, ChapterKey(volume, number), "", pages, read, parentId = "v$id", libraryId = "1")

    // a server with one series and its chapters, remembering every place it was given
    private class FakeSource(
        override val profileKey: String,
        val title: String,
        val chapters: MutableList<SourceChapter>,
        override val kind: ServerKind = ServerKind.Kavita,
        val seriesCount: Int = 1,
    ) : MediaSource {
        val saved = ArrayList<Pair<String, Int>>()
        val wanted = ArrayList<Pair<String, Boolean>>()
        var away = false

        override suspend fun libraries() = emptyList<SourceLibrary>()

        override suspend fun series(libraryId: String?, query: String, page: Int, pageSize: Int, wantToRead: Boolean): PagedResult<SourceSeries> {
            if (away) error("unreachable")
            val items = (1..seriesCount).map {
                SourceSeries(SeriesRef(profileKey, "s$it"), kind, title, title, null, 0, 0)
            }
            return PagedResult(items, 1, 1, items.size)
        }

        override suspend fun chapters(seriesId: String): List<SourceChapter> {
            if (away) error("unreachable")
            return chapters.toList()
        }

        override suspend fun setWantToRead(seriesId: String, add: Boolean) {
            if (away) error("unreachable")
            wanted += seriesId to add
        }

        override suspend fun saveProgress(seriesId: String, chapter: SourceChapter, pagesRead: Int) {
            if (away) error("unreachable")
            saved += chapter.id to pagesRead
            val at = chapters.indexOfFirst { it.id == chapter.id }
            chapters[at] = chapters[at].copy(pagesRead = pagesRead)
        }
    }

    private class Rig(
        scope: CoroutineScope,
        val kavita: FakeSource,
        val komga: FakeSource,
        merged: Boolean = true,
        val queue: MirrorQueue = MirrorQueue(),
        backoff: (Int) -> Long = { 30_000L },
    ) {
        var clock = 0L
        val mirror = ProgressMirror(
            scope = scope,
            activeKey = { "kavita" },
            mergedWith = { if (merged && it == "kavita") listOf("komga") else emptyList() },
            source = { mapOf("kavita" to kavita, "komga" to komga)[it] },
            queue = queue,
            quietMs = 1_000,
            now = { clock },
            backoff = backoff,
        )
    }

    private fun servers(komgaPages: Int = 20, komgaRead: Int = 0, komgaSeries: Int = 1): Pair<FakeSource, FakeSource> {
        val kavita = FakeSource("kavita", "One Piece", mutableListOf(chapter("k1", 1f, null, 20), chapter("k2", 2f, null, 20)))
        val komga = FakeSource(
            "komga", "one piece", mutableListOf(chapter("m1", 1f, null, komgaPages, komgaRead), chapter("m2", 2f, null, 20)),
            ServerKind.Komga, komgaSeries,
        )
        return kavita to komga
    }

    private fun TestScope.rig(
        komgaPages: Int = 20,
        komgaRead: Int = 0,
        merged: Boolean = true,
        komgaSeries: Int = 1,
    ): Rig {
        val (kavita, komga) = servers(komgaPages, komgaRead, komgaSeries)
        return Rig(this, kavita, komga, merged)
    }

    @Test
    fun readingAMergedSeriesMovesTheOtherServerToTheSamePage() = runTest {
        val rig = rig()
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceUntilIdle()
        assertEquals(listOf("m1" to 7), rig.komga.saved)
        assertTrue("the server being read is never written by the mirror", rig.kavita.saved.isEmpty())
    }

    @Test
    fun finishingAChapterFinishesTheOtherCopyAtOnce() = runTest {
        val rig = rig(komgaPages = 24)
        rig.mirror.note("s1", "One Piece", "k1", 20, finished = true)
        advanceTimeBy(1)
        assertEquals(listOf("m1" to 24), rig.komga.saved)
    }

    @Test
    fun differentPageCountsKeepTheShareOfTheChapter() = runTest {
        val rig = rig(komgaPages = 40)
        rig.mirror.note("s1", "One Piece", "k1", 10, finished = false)
        advanceUntilIdle()
        assertEquals(listOf("m1" to 20), rig.komga.saved)
    }

    @Test
    fun aServerThatIsFurtherAlongIsNotTakenBack() = runTest {
        val rig = rig(komgaRead = 15)
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceUntilIdle()
        assertTrue(rig.komga.saved.isEmpty())
    }

    @Test
    fun fastPageTurnsSendOneWriteWithTheLastPage() = runTest {
        val rig = rig()
        for (page in 1..5) {
            rig.mirror.note("s1", "One Piece", "k1", page, finished = false)
            advanceTimeBy(200)
        }
        advanceUntilIdle()
        assertEquals(listOf("m1" to 5), rig.komga.saved)
    }

    @Test
    fun nothingHappensWhenTheProfileIsNotMerged() = runTest {
        val rig = rig(merged = false)
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceUntilIdle()
        assertTrue(rig.komga.saved.isEmpty())
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun twoSeriesWithTheNameOnTheOtherServerAreLeftAlone() = runTest {
        val rig = rig(komgaSeries = 2)
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceUntilIdle()
        assertTrue(rig.komga.saved.isEmpty())
        assertTrue("nothing to wait for: it will never match", rig.queue.isEmpty())
    }

    @Test
    fun aChapterTheOtherServerLacksIsSkipped() = runTest {
        val rig = rig()
        rig.komga.chapters.removeAll { it.id == "m2" }
        rig.mirror.note("s1", "One Piece", "k2", 5, finished = false)
        advanceUntilIdle()
        assertTrue(rig.komga.saved.isEmpty())
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun theOtherServersPlaceIsAskedAgainAfterAWhile() = runTest {
        val rig = rig()
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceUntilIdle()
        // another device moved the Komga place on, and the listing has gone stale
        rig.komga.chapters[0] = rig.komga.chapters[0].copy(pagesRead = 19)
        rig.clock = 120_000
        rig.mirror.note("s1", "One Piece", "k1", 9, finished = false)
        advanceUntilIdle()
        assertEquals(listOf("m1" to 7), rig.komga.saved)
    }

    @Test
    fun aWriteTheServerCouldNotTakeIsKeptAndSentWhenItIsBack() = runTest {
        val (kavita, komga) = servers()
        val rig = Rig(backgroundScope, kavita, komga)
        komga.away = true
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = false)
        advanceTimeBy(1_500)
        assertTrue(komga.saved.isEmpty())
        assertEquals("it is waiting", 1, rig.queue.snapshot().size)

        komga.away = false
        advanceTimeBy(60_000)
        assertEquals(listOf("m1" to 7), komga.saved)
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun theNetworkComingBackSendsWhatWaitsAtOnce() = runTest {
        val (kavita, komga) = servers()
        // a long wait, so only the nudge can be what sends it
        val rig = Rig(backgroundScope, kavita, komga, backoff = { 3_600_000L })
        komga.away = true
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = true)
        advanceTimeBy(100)
        assertTrue(komga.saved.isEmpty())

        komga.away = false
        rig.mirror.nudge()
        advanceTimeBy(100)
        assertEquals(listOf("m1" to 7), komga.saved)
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun whatWaitsSurvivesTheAppBeingClosed() = runTest {
        val file = File(Files.createTempDirectory("mirror").toFile(), "pending.json")
        val (kavita, komga) = servers()
        komga.away = true
        val first = Rig(backgroundScope, kavita, komga, queue = MirrorQueue(file))
        first.mirror.note("s1", "One Piece", "k1", 7, finished = true)
        advanceTimeBy(100)
        assertTrue(file.isFile)

        // a new start, with the server back: it sends from the file by itself
        komga.away = false
        val second = Rig(backgroundScope, kavita, komga, queue = MirrorQueue(file))
        advanceTimeBy(100)
        assertEquals(listOf("m1" to 7), komga.saved)
        assertTrue(second.queue.isEmpty())
    }

    @Test
    fun aPlaceThatCouldNotBeSentForDaysIsGivenUp() = runTest {
        val (kavita, komga) = servers()
        val rig = Rig(backgroundScope, kavita, komga)
        komga.away = true
        rig.mirror.note("s1", "One Piece", "k1", 7, finished = true)
        advanceTimeBy(100)
        rig.clock = 4L * 24 * 60 * 60 * 1000
        komga.away = false
        rig.mirror.nudge()
        advanceTimeBy(100)
        assertTrue("too old to send", komga.saved.isEmpty())
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun addingToWantToReadGoesToTheOtherServerToo() = runTest {
        val rig = rig()
        rig.mirror.noteWantToRead("s1", "One Piece", add = true)
        advanceUntilIdle()
        assertEquals(listOf("s1" to true), rig.komga.wanted)
        rig.mirror.noteWantToRead("s1", "One Piece", add = false)
        advanceUntilIdle()
        assertEquals(listOf("s1" to true, "s1" to false), rig.komga.wanted)
    }

    @Test
    fun aWantToReadChangeTheServerMissedIsSentLater() = runTest {
        val (kavita, komga) = servers()
        val rig = Rig(backgroundScope, kavita, komga)
        komga.away = true
        rig.mirror.noteWantToRead("s1", "One Piece", add = true)
        advanceTimeBy(100)
        assertTrue(komga.wanted.isEmpty())
        komga.away = false
        advanceTimeBy(60_000)
        assertEquals(listOf("s1" to true), komga.wanted)
        assertTrue(rig.queue.isEmpty())
    }

    @Test
    fun theQueueKeepsTheFurtherPlaceOfOneChapter() {
        val queue = MirrorQueue()
        val far = PendingMirror(MirrorOp.Progress, "a", "s", "T", "c", pages = 15, at = 1)
        queue.add(far)
        queue.add(far.copy(pages = 4, at = 2))
        assertEquals(15, queue.snapshot().single().pages)
        queue.add(PendingMirror(MirrorOp.WantToRead, "a", "s", "T", add = true))
        assertEquals(2, queue.snapshot().size)
    }

    @Test
    fun theMatchingRulesAreForwardOnlyAndNeedAPlaceInTheSeries() {
        val reading = chapter("a", 1f, null, 20)
        assertEquals(20, mirroredPages(reading, 20, chapter("b", 1f, null, 20, 3)))
        assertNull(mirroredPages(reading, 20, chapter("b", 1f, null, 20, 20)))
        assertNull(mirroredPages(reading, 0, chapter("b", 1f, null, 20)))
        assertNull(matchingChapter(ChapterKey(null, null), listOf(chapter("x", null, null, 5))))
        assertNull(
            "two chapters with one number are not guessed",
            matchingChapter(ChapterKey(1f, null), listOf(chapter("x", 1f, null, 5), chapter("y", 1f, null, 5))),
        )
        // one page short of the end never rounds up to finished on a longer copy
        assertEquals(39, mirroredPages(chapter("a", 1f, null, 20), 20 - 1, chapter("b", 1f, null, 41)))
        assertFalse(mirroredPages(reading, 5, chapter("c", 1f, null, 20)) == null)
    }
}
