package com.romanianguy.klover.ui.reader.book

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.Normalizer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

// one place in the book where the words searched for stand: the text around it is kept for the list of results
internal class BookHit(val section: Int, val from: Int, val until: Int, val before: String, val match: String, val after: String)

private const val MIN_QUERY = 2
private const val MAX_HITS = 2000
private const val CONTEXT_BEFORE = 36
private const val CONTEXT_AFTER = 64
private const val SCAN_AT_ONCE = 4
private val SPACES = Regex("\\s+")

// the same text with capitals and accents taken off, one letter for one letter, so a place found in it is a place in the
// original too. Chinese, Japanese and Korean are left as they are
internal fun folded(text: String): String {
    val out = CharArray(text.length)
    for (i in text.indices) out[i] = foldedChar(text[i])
    return String(out)
}

private fun foldedChar(c: Char): Char {
    if (c < '\u0080') return if (c in 'A'..'Z') c + 32 else c
    if (c >= '⺀') return c
    val first = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]
    return first.lowercaseChar()
}

// every place the words of the query stand next to each other, in any case or accent, with any kind of space or line
// break between them
internal fun findIn(speech: String, query: String, section: Int, limit: Int = MAX_HITS): List<BookHit> {
    val words = query.trim().split(SPACES).filter { it.isNotEmpty() }.map(::folded)
    if (words.isEmpty() || words.sumOf { it.length } < MIN_QUERY) return emptyList()
    val pattern = Regex(words.joinToString("[\\s\\u00A0\\u202F]+") { Regex.escape(it) })
    val hits = ArrayList<BookHit>()
    for (m in pattern.findAll(folded(speech))) {
        val from = m.range.first
        val until = m.range.last + 1
        hits += BookHit(
            section, from, until,
            before = speech.substring(maxOf(0, from - CONTEXT_BEFORE), from).tidy(),
            match = speech.substring(from, until).tidy(),
            after = speech.substring(until, minOf(speech.length, until + CONTEXT_AFTER)).tidy(),
        )
        if (hits.size >= limit) break
    }
    return hits
}

// line breaks and picture marks read as plain spaces in a list
private fun String.tidy() = replace('\n', ' ').replace(PICTURE_CHAR, ' ')

// The search through the whole book. The text of a section is fetched and read once, and kept while the reader is open
@Stable
internal class BookSearch(private val sections: Int, private val load: suspend (Int) -> String?) {
    var query by mutableStateOf("")
    val hits = mutableStateListOf<BookHit>()
    var running by mutableStateOf(false)
        private set
    var scanned by mutableIntStateOf(0)
        private set

    // sections that could not be read, and whether there were more matches than are listed
    var unread by mutableIntStateOf(0)
        private set
    var capped by mutableStateOf(false)
        private set

    // the match on show, -1 for none; the matches are marked on the page while this is 0 or more
    var current by mutableIntStateOf(-1)

    private val texts = HashMap<Int, String?>()

    suspend fun text(section: Int): String? {
        if (texts.containsKey(section)) return texts[section]
        return load(section).also { texts[section] = it }
    }

    fun hitsIn(section: Int): List<BookHit> = hits.filter { it.section == section }

    fun clear() {
        hits.clear()
        current = -1
        scanned = 0
        unread = 0
        capped = false
    }

    // the sections one after another, four at a time, the results added as they come in; a new search cancels this one
    suspend fun search(text: String) {
        clear()
        if (text.trim().length < MIN_QUERY) return
        running = true
        try {
            for (batch in (0 until sections).chunked(SCAN_AT_ONCE)) {
                val found = coroutineScope { batch.map { n -> async { n to text(n) } }.awaitAll() }
                currentCoroutineContext().ensureActive()
                for ((n, speech) in found) {
                    if (speech == null) {
                        unread++
                    } else if (!capped) {
                        // one more than fits, to know whether anything was left out
                        val room = MAX_HITS - hits.size
                        val found = findIn(speech, text, n, room + 1)
                        capped = found.size > room
                        hits += found.take(room)
                    }
                    scanned++
                }
            }
        } finally {
            running = false
        }
    }

    // the match to go to from the one on show: the next or the one before, round to the other end
    fun neighbour(step: Int): Int = if (hits.isEmpty()) -1 else (current + step).mod(hits.size)

    // the first match at or after a place, for opening the search from where the reader is
    fun firstFrom(section: Int, speech: Int): Int {
        val i = hits.indexOfFirst { it.section > section || (it.section == section && it.until > speech) }
        return if (i < 0) 0 else i
    }
}
