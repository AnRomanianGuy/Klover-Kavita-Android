package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

// where an EPUB was left inside its section, as a share of the section's screens. Kavita only keeps the section.
// speech is the position in the section's text, which stays right when the font or the screen size changes; -1 when unknown.
// pushed is the place in the page that was last sent to the server (bookScrollId), to tell if another device moved it since
@Serializable
data class BookPlace(val chapterId: Int, val section: Int, val fraction: Float, val speech: Int = -1, val pushed: String = "")

private const val MAX_PLACES = 200

// the place that was sent to the server stays with the chapter while it is read in the same section
fun placed(places: List<BookPlace>, place: BookPlace): List<BookPlace> {
    val before = places.firstOrNull { it.chapterId == place.chapterId }
    val pushed = if (place.pushed.isEmpty() && before?.section == place.section) before.pushed else place.pushed
    return (places.filterNot { it.chapterId == place.chapterId } + place.copy(pushed = pushed)).takeLast(MAX_PLACES)
}

class BookPlaces(storage: AccountStorage, scope: CoroutineScope) {
    private val store = AccountStore(
        storage,
        "book-places.json",
        ListSerializer(BookPlace.serializer()),
        emptyList(),
        scope,
    )

    // 0 (the top of the section) when the saved place is in another section, e.g. after reading on another device
    fun fraction(chapterId: Int, section: Int): Float =
        store.data.value.firstOrNull { it.chapterId == chapterId && it.section == section }?.fraction?.coerceIn(0f, 1f) ?: 0f

    fun speech(chapterId: Int, section: Int): Int =
        store.data.value.firstOrNull { it.chapterId == chapterId && it.section == section }?.speech ?: -1

    fun set(chapterId: Int, section: Int, fraction: Float, speech: Int = -1) =
        store.update { placed(it, BookPlace(chapterId, section, fraction, speech)) }

    // what was last sent to the server for this section, empty when nothing was
    fun pushed(chapterId: Int, section: Int): String =
        store.data.value.firstOrNull { it.chapterId == chapterId && it.section == section }?.pushed.orEmpty()

    fun markPushed(chapterId: Int, section: Int, id: String) = store.update { list ->
        val at = list.indexOfFirst { it.chapterId == chapterId }
        if (at < 0) {
            list
        } else {
            list.toMutableList().also { it[at] = it[at].copy(section = section, pushed = id) }
        }
    }

    fun flush() = store.flush()
}
