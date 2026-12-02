package com.romanianguy.klover.data.servers

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

// What the Library shows for a merged profile: every merged server's series in name order, the same series on several servers
// as one card. Each server is read a page at a time, already in name order, and merged like sorted lists: a series is only
// handed out once no server can still have an earlier one. A server that cannot be reached is left out and reported
class MergedLibraryPager(
    private val sources: List<MediaSource>,
    private val query: String = "",
    private val pageSize: Int = PAGE,
    private val wantToRead: Boolean = false,
) {
    private class Feed(val source: MediaSource) {
        val buffer = ArrayDeque<SourceSeries>()
        var nextPage = 1
        var exhausted = false
        var failed = false

        val active: Boolean get() = !exhausted && !failed
    }

    private val feeds = sources.map(::Feed)
    private val cards = ArrayList<MergedSeries>()
    private val cardsOf = HashMap<String, MutableList<Int>>()

    val items: List<MergedSeries> get() = cards.toList()

    val finished: Boolean get() = feeds.none { it.active } && feeds.all { it.buffer.isEmpty() }

    // the servers that could not be read
    val unreachable: List<String> get() = feeds.filter { it.failed }.map { it.source.profileKey }

    // reads on until about pageSize more cards are out, or there is no more
    suspend fun loadMore(): List<MergedSeries> {
        val target = cards.size + pageSize
        while (cards.size < target && !finished) {
            fill()
            release(feeds.none { it.active })
        }
        return items
    }

    // every server that is not exhausted and has nothing waiting gets its next page, together. When all have something waiting
    // and none of it can be handed out yet, the server holding things back reads on
    private suspend fun fill() = coroutineScope {
        val empty = feeds.filter { it.active && it.buffer.isEmpty() }
        val holding = feeds.filter { it.active }.minWithOrNull(compareBy(String.CASE_INSENSITIVE_ORDER) { it.buffer.lastOrNull()?.sortTitle.orEmpty() })
        (empty.ifEmpty { listOfNotNull(holding) }).map { feed ->
            async {
                try {
                    val page = feed.source.series(null, query, feed.nextPage, pageSize, wantToRead)
                    feed.buffer.addAll(page.items)
                    feed.nextPage++
                    if (!page.hasMore || page.items.isEmpty()) feed.exhausted = true
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    feed.failed = true
                }
            }
        }.forEach { it.await() }
    }

    // a series earlier than everything a server can still send is final; the rest waits (nothing is held back at the end)
    private fun release(all: Boolean) {
        val frontier = feeds.filter { it.active }.mapNotNull { it.buffer.lastOrNull()?.sortTitle }
            .minWithOrNull(String.CASE_INSENSITIVE_ORDER)
        val ready = ArrayList<SourceSeries>()
        for (feed in feeds) {
            while (feed.buffer.isNotEmpty()) {
                val next = feed.buffer.first()
                if (!all && frontier != null && String.CASE_INSENSITIVE_ORDER.compare(next.sortTitle, frontier) >= 0) break
                ready += feed.buffer.removeFirst()
            }
        }
        // buffers hold servers' own order, which can differ a little from ours: sort what is handed out together
        ready.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.sortTitle }).forEach(::add)
    }

    // joins a series to a card that is already out when it has the same title on another server
    private fun add(series: SourceSeries) {
        val key = titleKey(series.title)
        val open = if (key.isEmpty()) null else cardsOf[key]?.firstOrNull { at ->
            cards[at].entries.none { it.ref.profileKey == series.ref.profileKey }
        }
        if (open != null) {
            cards[open] = cards[open].let { it.copy(entries = it.entries + series) }
        } else {
            cards += MergedSeries(series.title, listOf(series))
            if (key.isNotEmpty()) cardsOf.getOrPut(key) { ArrayList() } += cards.lastIndex
        }
    }

    private companion object {
        const val PAGE = 30
    }
}
