package com.romanianguy.klover.data.history

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

// where an EPUB was left inside its section, as a share of the section's screens. Kavita only keeps the section.
// speech is the position in the section's text, which stays right when the font or the screen size changes; -1 when unknown
@Serializable
data class BookPlace(val chapterId: Int, val section: Int, val fraction: Float, val speech: Int = -1)

private const val MAX_PLACES = 200

fun placed(places: List<BookPlace>, place: BookPlace): List<BookPlace> =
    (places.filterNot { it.chapterId == place.chapterId } + place).takeLast(MAX_PLACES)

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

    fun flush() = store.flush()
}
