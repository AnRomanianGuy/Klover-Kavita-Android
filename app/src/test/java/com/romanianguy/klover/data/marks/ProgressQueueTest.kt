package com.romanianguy.klover.data.marks

import com.romanianguy.klover.data.network.KavitaJson
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import com.romanianguy.klover.data.session.SingleFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.nio.file.Files

class ProgressQueueTest {
    private fun place(chapter: Int, page: Int, scroll: String? = null) = PendingProgress(chapter, 5, 1, 2, page, scroll)

    @Test
    fun onlyTheLatestPlaceOfAChapterIsKept() {
        val list = withProgress(listOf(place(11, 3), place(12, 1)), place(11, 7, "//body/p[2]"))
        assertEquals(listOf(place(12, 1), place(11, 7, "//body/p[2]")), list)
    }

    private fun http(code: Int) = HttpException(Response.error<Unit>(code, "".toResponseBody("text/plain".toMediaType())))

    private class Rig(var account: String? = "a") {
        val sent = ArrayList<PendingProgress>()
        var failWith: Exception? = null
        var failFor: Pair<Int, Exception>? = null
        var beforeSend: (suspend (PendingProgress) -> Unit)? = null
        val queue = ProgressQueue(
            store = AccountStore(
                SingleFile(Files.createTempFile("pending-progress", ".json").toFile()), "pending-progress.json",
                ListSerializer(PendingProgress.serializer()), emptyList(), CoroutineScope(Job() + Dispatchers.Unconfined),
            ),
            scope = CoroutineScope(Job() + Dispatchers.Default),
            accountKey = { account },
            send = { p ->
                beforeSend?.invoke(p)
                failWith?.let { throw it }
                failFor?.let { (chapter, error) -> if (p.chapterId == chapter) throw error }
                synchronized(sent) { sent += p }
            },
            backoff = { 30L },
        )

        suspend fun settle() = repeat(100) { if (queue.pending.value.isNotEmpty()) delay(20) }
    }

    @Test
    fun whenTheServerAnswersThePlaceIsJustSent() = runBlocking {
        val rig = Rig()
        assertTrue(rig.queue.save(place(11, 4)))
        assertEquals(listOf(4), rig.sent.map { it.page })
        assertTrue(rig.queue.pending.value.isEmpty())
    }

    @Test
    fun whenTheConnectionDropsThePlaceIsKeptAndSentWhenItIsBack() = runBlocking {
        val rig = Rig()
        rig.failWith = IOException("offline")
        assertFalse(rig.queue.save(place(11, 4)))
        assertEquals(4, rig.queue.pendingFor(11)?.page)
        rig.failWith = null
        rig.queue.nudge()
        rig.settle()
        assertTrue(rig.queue.pending.value.isEmpty())
        assertEquals(listOf(4), rig.sent.map { it.page })
    }

    @Test
    fun aPlaceSavedWhileAnotherWaitsReplacesIt() = runBlocking {
        val rig = Rig()
        rig.failWith = IOException("offline")
        rig.queue.save(place(11, 4))
        rig.queue.save(place(11, 9, "//body/p[3]"))
        assertEquals(1, rig.queue.pending.value.size)
        rig.failWith = null
        rig.queue.nudge()
        rig.settle()
        assertEquals(listOf(9), rig.sent.map { it.page })
        assertEquals("//body/p[3]", rig.sent.single().scrollId)
    }

    @Test
    fun aServerThatSaysNoIsNotWaitedFor() = runBlocking {
        val rig = Rig()
        rig.failWith = HttpException(Response.error<Unit>(404, "".toResponseBody("text/plain".toMediaType())))
        assertFalse(rig.queue.save(place(11, 4)))
        assertNull(rig.queue.pendingFor(11))
    }

    private class Storage(file: java.io.File, start: String?) : AccountStorage {
        override val key = MutableStateFlow(start)
        private val target = file
        override fun file(name: String, key: String) = target
        override fun legacy(name: String): java.io.File? = null
    }

    @Test
    fun placesKeptBeforeTheAccountIsKnownAreSentOnceItIs() = runBlocking {
        val file = Files.createTempFile("pending-progress", ".json").toFile()
        file.writeText(KavitaJson.encodeToString(ListSerializer(PendingProgress.serializer()), listOf(place(11, 6))))
        val storage = Storage(file, null)
        val sent = ArrayList<PendingProgress>()
        val queue = ProgressQueue(
            store = AccountStore(
                storage, "pending-progress.json", ListSerializer(PendingProgress.serializer()), emptyList(),
                CoroutineScope(Job() + Dispatchers.Unconfined),
            ),
            scope = CoroutineScope(Job() + Dispatchers.Default),
            accountKey = { storage.key.value },
            send = { p -> synchronized(sent) { sent += p } },
            backoff = { 30L },
        )
        assertTrue(queue.pending.value.isEmpty())
        storage.key.value = "a"
        repeat(100) { if (queue.pending.value.isNotEmpty() || sent.isEmpty()) delay(20) }
        assertEquals(listOf(6), sent.map { it.page })
        assertTrue(queue.pending.value.isEmpty())
    }

    @Test
    fun anOlderPlaceThatFailsLateDoesNotLandOverANewerOne() = runBlocking {
        val rig = Rig()
        rig.beforeSend = { p ->
            if (p.page == 3) {
                delay(100)
                throw IOException("offline")
            }
        }
        val older = async(Dispatchers.Default) { rig.queue.save(place(11, 3)) }
        delay(30)
        val newer = async(Dispatchers.Default) { rig.queue.save(place(11, 5)) }
        older.await()
        newer.await()
        rig.settle()
        assertTrue(rig.queue.pending.value.isEmpty())
        assertEquals(5, rig.sent.last().page)
    }

    @Test
    fun anExpiredSignInKeepsThePlaceUntilItWorksAgain() = runBlocking {
        val rig = Rig()
        rig.failWith = http(401)
        assertFalse(rig.queue.save(place(11, 4)))
        delay(100)
        assertEquals(4, rig.queue.pendingFor(11)?.page)
        rig.failWith = null
        rig.queue.nudge()
        rig.settle()
        assertEquals(listOf(4), rig.sent.map { it.page })
    }

    @Test
    fun aServerErrorOnOneChapterDoesNotHoldBackTheOthers() = runBlocking {
        val rig = Rig()
        rig.failWith = IOException("offline")
        rig.queue.save(place(11, 4))
        rig.queue.save(place(12, 2))
        rig.failFor = 11 to http(500)
        rig.failWith = null
        rig.queue.nudge()
        repeat(100) { if (rig.sent.none { it.chapterId == 12 }) delay(20) }
        assertEquals(listOf(12), rig.sent.map { it.chapterId })
        assertEquals(4, rig.queue.pendingFor(11)?.page)
        rig.failFor = null
        rig.settle()
        assertEquals(setOf(11, 12), rig.sent.map { it.chapterId }.toSet())
    }

    @Test
    fun aKeptPlaceIsForgottenWhenTheChapterSendsItsOwn() = runBlocking {
        val rig = Rig()
        rig.failWith = IOException("offline")
        rig.queue.save(place(11, 4))
        rig.queue.discard(11)
        assertNull(rig.queue.pendingFor(11))
        rig.failWith = null
        rig.queue.nudge()
        delay(100)
        assertTrue(rig.sent.isEmpty())
    }

    @Test
    fun aPlaceKeptAfterTheWorkerWentIdleStillGetsSent() = runBlocking {
        val rig = Rig()
        repeat(20) { n ->
            rig.failWith = IOException("offline")
            rig.queue.save(place(100 + n, 2))
            rig.failWith = null
            rig.settle()
            assertTrue(rig.queue.pending.value.isEmpty())
        }
        assertEquals(20, rig.sent.size)
    }

    @Test
    fun aPlaceDeliveredFromTheQueueIsAnnounced() = runBlocking {
        val rig = Rig()
        val told = ArrayList<PendingProgress>()
        rig.queue.onDelivered = { synchronized(told) { told += it } }
        rig.failWith = IOException("offline")
        rig.queue.save(place(11, 4, "//body/p[2]"))
        rig.failWith = null
        rig.settle()
        delay(50)
        assertEquals(listOf("//body/p[2]"), told.map { it.scrollId })
    }
}
