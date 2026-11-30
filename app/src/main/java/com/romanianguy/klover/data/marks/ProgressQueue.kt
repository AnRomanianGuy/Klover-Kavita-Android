package com.romanianguy.klover.data.marks

import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.util.concurrent.atomic.AtomicLong

@Serializable
data class PendingProgress(
    val chapterId: Int,
    val volumeId: Int,
    val seriesId: Int,
    val libraryId: Int,
    val page: Int,
    val scrollId: String? = null,
)

// only the latest place of a chapter is worth sending
fun withProgress(pending: List<PendingProgress>, progress: PendingProgress): List<PendingProgress> =
    (pending.filterNot { it.chapterId == progress.chapterId } + progress).takeLast(MAX_PENDING_PROGRESS)

private const val MAX_PENDING_PROGRESS = 100

// Reading progress that the server could not take (the connection dropped as a chapter closed), kept per account and sent
// again with growing delays and when the network returns
class ProgressQueue(
    private val store: AccountStore<List<PendingProgress>>,
    private val scope: CoroutineScope,
    private val accountKey: () -> String?,
    private val send: suspend (PendingProgress) -> Unit,
    private val backoff: (failures: Int) -> Long = { n -> minOf(300_000L, 20_000L shl minOf(n, 4)) },
) {
    private val nudges = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private var worker: Job? = null

    // saves go one at a time, and a place that was asked for before one already handled is dropped
    private val saving = Mutex()
    private val tickets = AtomicLong()
    private val newest = HashMap<Int, Long>()

    val pending: StateFlow<List<PendingProgress>> = store.data

    // called when the worker got a kept place to the server, so the reader can note it as sent
    @Volatile
    var onDelivered: ((PendingProgress) -> Unit)? = null

    init {
        // the saved list can load after construction (the account is known a moment later), so watch it
        scope.launch { store.data.collect { if (it.isNotEmpty()) start() } }
    }

    fun pendingFor(chapterId: Int): PendingProgress? = store.data.value.firstOrNull { it.chapterId == chapterId }

    // true when the server took it; false when it was kept for later or refused
    suspend fun save(progress: PendingProgress): Boolean {
        val ticket = tickets.incrementAndGet()
        return saving.withLock {
            if ((newest[progress.chapterId] ?: 0L) > ticket) return@withLock false
            newest[progress.chapterId] = ticket
            // an older place waiting for this chapter is replaced, and the new one goes out through the same line
            if (pendingFor(progress.chapterId) == null) {
                try {
                    send(progress)
                    return@withLock true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (!isQueueable(e) && !isAuthExpired(e)) return@withLock false
                }
            }
            store.update { withProgress(it, progress) }
            start()
            false
        }
    }

    // for a chapter that sends its own places: a kept one is older and must not land over them later
    suspend fun discard(chapterId: Int) {
        val ticket = tickets.incrementAndGet()
        saving.withLock {
            if ((newest[chapterId] ?: 0L) > ticket) return@withLock
            newest[chapterId] = ticket
            if (pendingFor(chapterId) != null) store.update { list -> list.filterNot { it.chapterId == chapterId } }
        }
    }

    fun nudge() {
        if (store.data.value.isNotEmpty()) {
            start()
            nudges.trySend(Unit)
        }
    }

    private fun start() {
        synchronized(lock) {
            if (worker != null) return
            val job = scope.launch(start = CoroutineStart.LAZY) { drain() }
            worker = job
            job.start()
        }
    }

    // the worker lets go under the same lock start() takes, so a place added meanwhile is never left without one
    private fun idle(): Boolean = synchronized(lock) {
        if (accountKey() == null || store.data.value.isEmpty()) {
            worker = null
            true
        } else {
            false
        }
    }

    private suspend fun drain() {
        val me = currentCoroutineContext()[Job]
        try {
            var failures = 0
            // chapters whose place failed on the server in this round, left alone so the others can go on
            val skipped = HashSet<Int>()
            while (true) {
                val key = accountKey()
                // the store can still hold the previous account's list for a moment after the switch
                if (key != null) store.sync()
                val list = store.data.value
                if (key == null || list.isEmpty()) {
                    if (idle()) return else continue
                }
                val first = list.firstOrNull { it.chapterId !in skipped }
                if (first == null) {
                    withTimeoutOrNull(backoff(failures++)) { nudges.receive() }
                    skipped.clear()
                    continue
                }
                if (accountKey() != key) continue
                try {
                    send(first)
                    failures = 0
                    if (removeIfSame(key, first)) runCatching { onDelivered?.invoke(first) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    when {
                        isServerError(e) -> skipped += first.chapterId
                        // still away or signed out: wait (or a nudge), then the same one again
                        isQueueable(e) || isAuthExpired(e) -> withTimeoutOrNull(backoff(failures++)) { nudges.receive() }
                        // refused (the chapter is gone, say): it will never go through
                        else -> removeIfSame(key, first)
                    }
                }
            }
        } finally {
            synchronized(lock) { if (worker === me) worker = null }
        }
    }

    // false when the place was not there any more: a newer one replaced it, or another account is in
    private fun removeIfSame(key: String, progress: PendingProgress): Boolean {
        if (accountKey() != key || progress !in store.data.value) return false
        store.update { list -> list - progress }
        return true
    }
}
