package com.romanianguy.klover.data.servers

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

// the place to take on another server's copy of a chapter, or null when there is nothing to do. It only moves forward, so
// reading an old chapter again never takes a server back from where it already is. A finished chapter finishes the other
// copy; otherwise the same page is taken, or the same share of the chapter when the two copies have different page counts
internal fun mirroredPages(reading: SourceChapter, pagesRead: Int, copy: SourceChapter): Int? {
    if (copy.pages <= 0 || reading.pages <= 0 || pagesRead <= 0) return null
    val target = when {
        pagesRead >= reading.pages -> copy.pages
        reading.pages == copy.pages -> pagesRead
        else -> (pagesRead.toFloat() / reading.pages * copy.pages).roundToInt().coerceIn(1, maxOf(1, copy.pages - 1))
    }
    return target.takeIf { it > copy.pagesRead }
}

// the copy of a chapter in another list: same volume and chapter number, and only when that is one chapter, not several
internal fun matchingChapter(key: ChapterKey, chapters: List<SourceChapter>): SourceChapter? =
    if (!key.usable) null else chapters.filter { it.key == key }.singleOrNull()

// When a merged series is read on the signed-in profile, the same chapter on the other merged servers is brought to the same
// place, so every copy says where the reader is; adding a series to Want to read goes the same way. The server being read
// always has the real place. What a server could not take (it is away, or the phone is offline) is kept and tried again with
// growing waits, when the network is back, and when the app starts
class ProgressMirror(
    private val scope: CoroutineScope,
    private val activeKey: () -> String?,
    // the other profiles merged with this one; empty when it is not merged
    private val mergedWith: (String) -> List<String>,
    private val source: (String) -> MediaSource?,
    private val twins: Twins = Twins(source),
    private val queue: MirrorQueue = MirrorQueue(),
    private val quietMs: Long = QUIET_MS,
    private val now: () -> Long = System::currentTimeMillis,
    private val backoff: (failures: Int) -> Long = { n -> minOf(300_000L, 20_000L shl minOf(n, 4)) },
) {
    private val pending = HashMap<String, Job>()
    private val nudges = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private var worker: Job? = null

    // a chapter list and when it was asked for. A copy's list is kept up to date as pages are mirrored, and asked for again
    // after a while, because another device may have moved that server's place and a forward-only rule needs the real one
    private class Listing(val at: Long, val chapters: MutableList<SourceChapter>)

    private val listings = HashMap<Pair<String, String>, Listing>()

    init {
        if (!queue.isEmpty()) start()
    }

    // called after the reader saved pagesRead pages of a chapter. Pages that follow each other quickly send one write
    fun note(seriesId: String, seriesTitle: String, chapterId: String, pagesRead: Int, finished: Boolean) {
        val from = activeKey() ?: return
        if (mergedWith(from).isEmpty()) return
        val item = PendingMirror(MirrorOp.Progress, from, seriesId, seriesTitle, chapterId, pagesRead, at = now())
        synchronized(pending) {
            pending.remove(item.slot)?.cancel()
            pending[item.slot] = scope.launch {
                if (!finished) delay(quietMs)
                attempt(item)
            }
        }
    }

    // called after a series was added to or taken off the Want to read shelf of the signed-in profile
    fun noteWantToRead(seriesId: String, seriesTitle: String, add: Boolean) {
        val from = activeKey() ?: return
        if (mergedWith(from).isEmpty()) return
        val item = PendingMirror(MirrorOp.WantToRead, from, seriesId, seriesTitle, add = add, at = now())
        synchronized(pending) {
            pending.remove(item.slot)?.cancel()
            pending[item.slot] = scope.launch { attempt(item) }
        }
    }

    // the network is back: what is kept goes out now
    fun nudge() {
        if (!queue.isEmpty()) {
            start()
            nudges.trySend(Unit)
        }
    }

    private suspend fun attempt(item: PendingMirror) {
        val done = try {
            perform(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (done) {
            queue.clearSlot(item.slot)
        } else {
            queue.add(item)
            start()
        }
    }

    private fun start() {
        synchronized(lock) {
            if (worker != null) return
            worker = scope.launch { drain() }
        }
    }

    private suspend fun drain() {
        var failures = 0
        while (true) {
            val items = queue.snapshot()
            if (items.isEmpty()) {
                // let go under the lock add() takes through start(), so nothing is left without a worker
                synchronized(lock) {
                    if (queue.isEmpty()) {
                        worker = null
                        return
                    }
                }
                continue
            }
            var waiting = false
            for (item in items) {
                val done = try {
                    now() - item.at > GIVE_UP_MS || perform(item)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    false
                }
                if (done) queue.remove(item) else waiting = true
            }
            if (waiting) {
                withTimeoutOrNull(backoff(failures++)) { nudges.receive() }
            } else {
                failures = 0
            }
        }
    }

    // true when every other server has it (or has nothing to take); false when one could not be reached
    private suspend fun perform(item: PendingMirror): Boolean {
        val others = mergedWith(item.from)
        if (others.isEmpty()) return true
        return when (item.op) {
            MirrorOp.Progress -> mirrorProgress(item, others)
            MirrorOp.WantToRead -> mirrorWantToRead(item, others)
        }
    }

    private suspend fun mirrorProgress(item: PendingMirror, others: List<String>): Boolean {
        val here = source(item.from) ?: return true
        val reading = chaptersOf(here, item.seriesId).firstOrNull { it.id == item.chapterId } ?: return true
        var all = true
        for (key in others) {
            val there = source(key) ?: continue
            try {
                val twin = twins.find(key, item.title) ?: continue
                val chapters = chaptersOf(there, twin)
                val chapter = matchingChapter(reading.key, chapters) ?: continue
                val pages = mirroredPages(reading, item.pages, chapter) ?: continue
                there.saveProgress(twin, chapter, pages)
                chapters[chapters.indexOf(chapter)] = chapter.copy(pagesRead = pages)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // one server being away must not stop the others
                forget(key)
                all = false
            }
        }
        return all
    }

    private suspend fun mirrorWantToRead(item: PendingMirror, others: List<String>): Boolean {
        var all = true
        for (key in others) {
            val there = source(key) ?: continue
            try {
                val twin = twins.find(key, item.title) ?: continue
                there.setWantToRead(twin, item.add)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                forget(key)
                all = false
            }
        }
        return all
    }

    private suspend fun chaptersOf(source: MediaSource, seriesId: String): MutableList<SourceChapter> {
        val id = source.profileKey to seriesId
        synchronized(listings) {
            listings[id]?.takeIf { now() - it.at < LIST_FRESH_MS }?.let { return it.chapters }
        }
        val fresh = Listing(now(), source.chapters(seriesId).toMutableList())
        synchronized(listings) { listings[id] = fresh }
        return fresh.chapters
    }

    private fun forget(key: String) {
        twins.forget(key)
        synchronized(listings) { listings.keys.removeAll { it.first == key } }
    }

    private companion object {
        const val QUIET_MS = 4_000L
        const val LIST_FRESH_MS = 60_000L

        // a place that still cannot be sent after this long is no longer worth sending
        const val GIVE_UP_MS = 3L * 24 * 60 * 60 * 1000
    }
}
