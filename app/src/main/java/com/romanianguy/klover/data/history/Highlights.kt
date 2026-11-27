package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.math.abs

// A stretch of an EPUB section the reader marked, with an optional note. from..until are positions in the section's text
// (the text the voice reads), which stay put when the font or the screen changes; the words themselves are kept as well, so
// the mark can be found again if the book's text moves a little
@Serializable
data class BookHighlight(
    val id: Long,
    val chapterId: Int,
    val seriesId: Int,
    val seriesName: String,
    val title: String,
    val section: Int,
    val from: Int,
    val until: Int,
    val text: String,
    val color: Int = 0,
    val note: String = "",
    val at: Long = 0,
)

private const val MAX_HIGHLIGHTS = 3000
private const val MAX_KEPT_TEXT = 600
private const val MAX_NOTE = 600

fun shortened(text: String) = text.take(MAX_KEPT_TEXT)

// the id is the time it was made, so one made in the same millisecond as another takes the next free number
fun added(list: List<BookHighlight>, item: BookHighlight): List<BookHighlight> {
    var id = item.id
    while (list.any { it.id == id }) id++
    return (list + item.copy(id = id)).takeLast(MAX_HIGHLIGHTS)
}

// where the highlight stands in the text now: the place it was made at if the words are still there, else the nearest place
// where they are, else nowhere
fun BookHighlight.anchoredIn(speech: String): IntRange? {
    val kept = text.take(MAX_KEPT_TEXT)
    if (kept.isEmpty() || until <= from) return null
    val length = minOf(until - from, kept.length)
    if (from >= 0 && from + length <= speech.length && speech.regionMatches(from, kept, 0, length)) {
        return from until from + (until - from).coerceAtMost(speech.length - from)
    }
    var best = -1
    var at = speech.indexOf(kept)
    while (at >= 0) {
        if (best < 0 || abs(at - from) < abs(best - from)) best = at
        at = speech.indexOf(kept, at + 1)
    }
    return if (best < 0) null else best until best + (until - from).coerceAtMost(speech.length - best)
}

class Highlights(storage: AccountStorage, scope: CoroutineScope) {
    private val store = AccountStore(
        storage,
        "highlights.json",
        ListSerializer(BookHighlight.serializer()),
        emptyList(),
        scope,
    )

    val items: StateFlow<List<BookHighlight>> = store.data

    // the highlight as kept, whose id may differ from the one given
    fun add(item: BookHighlight): BookHighlight {
        var kept = item
        store.update { list ->
            val next = added(list, item)
            kept = next.last()
            next
        }
        return kept
    }

    fun recolor(id: Long, color: Int) = store.update { list -> list.map { if (it.id == id) it.copy(color = color) else it } }

    fun setNote(id: Long, note: String) = store.update { list -> list.map { if (it.id == id) it.copy(note = note.take(MAX_NOTE)) else it } }

    fun remove(id: Long) = store.update { list -> list.filterNot { it.id == id } }

    fun flush() = store.flush()
}
