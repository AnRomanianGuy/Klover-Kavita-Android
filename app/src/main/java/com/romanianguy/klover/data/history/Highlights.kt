package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.text.Normalizer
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
    if (best >= 0) return best until best + (until - from).coerceAtMost(speech.length - best)
    return looselyAnchoredIn(speech, kept)
}

// the book's text may have changed a little (another edition: different spacing, quotes, a word or two): look for the words
// ignoring case, accents and the kind of space, and failing that for the start and the end of what was marked
private fun BookHighlight.looselyAnchoredIn(speech: String, kept: String): IntRange? {
    val book = looseOf(speech)
    val wanted = Loose(kept).text.trimEnd()
    if (wanted.length < MIN_LOOSE_TEXT) return null
    // only the start of a long highlight is kept, so it ends where the whole of it would have
    val cut = until - from > kept.length
    fun placed(start: Int, end: Int): IntRange {
        val found = book.range(start, end)
        return if (cut) found.first until (found.first + (until - from)).coerceAtMost(speech.length) else found
    }
    val whole = book.near(wanted, from, 1).firstOrNull()
    if (whole != null && (wanted.length >= SURE_LENGTH || abs(book.source(whole) - from) <= MAX_DRIFT)) {
        return placed(whole, whole + wanted.length)
    }
    if (wanted.length < MIN_ENDS_TEXT) return null
    val edge = minOf(ENDS_LENGTH, wanted.length / 3)
    val tail = wanted.takeLast(edge)
    for (head in book.near(wanted.take(edge), from, HEAD_TRIES)) {
        val reach = (wanted.length * 3 / 2 + ENDS_SLACK).coerceAtMost(book.text.length - head)
        val end = book.text.indexOf(tail, head + edge)
        if (end >= 0 && end + tail.length - head <= reach) return placed(head, end + tail.length)
    }
    return null
}

// the last book looked through, so the highlights of one section share one pass over its text
@Volatile
private var lastBook: Pair<String, Loose>? = null

private fun looseOf(speech: String): Loose {
    lastBook?.let { if (it.first === speech) return it.second }
    return Loose(speech).also { lastBook = speech to it }
}

private const val MIN_LOOSE_TEXT = 12
private const val SURE_LENGTH = 40
private const val MAX_DRIFT = 3000
private const val HEAD_TRIES = 8
private const val MIN_ENDS_TEXT = 40
private const val ENDS_LENGTH = 24
private const val ENDS_SLACK = 60

// capitals and accents taken off like the search does; Chinese, Japanese and Korean are left as they are
private fun likeLetter(c: Char): Char {
    if (c < '\u0080') return c.lowercaseChar()
    if (c >= '⺀') return c
    return Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
}

// text with capitals, accents and the kinds of space and quote made alike, each letter remembering where it came from
private class Loose(source: String) {
    val text: String
    private val origin: IntArray

    init {
        val out = StringBuilder(source.length)
        val at = IntArray(source.length + 1)
        var count = 0
        var space = true
        for (i in source.indices) {
            val c = source[i]
            val like = when {
                c.isWhitespace() || c == '\u00A0' || c == '\u202F' -> ' '
                c == '\u2018' || c == '\u2019' -> '\''
                c == '\u201C' || c == '\u201D' -> '"'
                else -> likeLetter(c)
            }
            if (like == ' ') {
                if (space) continue
                space = true
            } else {
                space = false
            }
            out.append(like)
            at[count++] = i
        }
        at[count] = source.length
        text = out.toString()
        origin = at.copyOf(count + 1)
    }

    // where [piece] stands in the text: up to [limit] places, the nearest to [near] (a place in the source) first
    fun near(piece: String, near: Int, limit: Int): List<Int> {
        val found = ArrayList<Int>()
        var i = text.indexOf(piece)
        while (i >= 0) {
            found += i
            i = text.indexOf(piece, i + 1)
        }
        return found.sortedBy { abs(origin[it] - near) }.take(limit)
    }

    // the place in the source of letter [i] of the text
    fun source(i: Int): Int = origin[i]

    // the stretch of the source for letters [from, until) of the text
    fun range(from: Int, until: Int): IntRange = origin[from] until origin[minOf(until, origin.size - 1)]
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
