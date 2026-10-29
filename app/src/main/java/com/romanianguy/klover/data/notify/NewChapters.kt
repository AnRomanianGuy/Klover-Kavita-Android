package com.romanianguy.klover.data.notify

import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.model.SeriesDto
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.session.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

// what was known of a series the last time the shelf was looked at
@Serializable
data class SeenSeries(val pages: Int = 0, val added: String = "")

@Serializable
data class NewChapterState(
    // false until the shelf has been looked at once, so what is already there is not announced
    val checked: Boolean = false,
    val series: Map<Int, SeenSeries> = emptyMap(),
)

fun SeriesDto.seen() = SeenSeries(pages, lastChapterAddedUtc ?: lastChapterAdded.orEmpty())

// A series is new news when it was on the shelf before and has since gained pages or a newer chapter. Pages that shrink
// (a rescan, a chapter removed) say nothing. The dates are ISO 8601 from one server, so comparing the text compares time
fun hasNewChapter(before: SeenSeries?, now: SeenSeries): Boolean {
    if (before == null) return false
    return now.pages > before.pages || (now.added.isNotEmpty() && now.added > before.added)
}

enum class CheckResult { Done, Skipped, Failed }

// looks at the Want to read shelf for chapters that came in since the last look, and says so quietly
class NewChapters(
    private val sessions: SessionManager,
    private val repo: LibraryRepository,
    private val settings: SettingsStore,
    private val accounts: AccountStorage,
    private val covers: CoverBitmaps,
    private val notifier: Notifier,
    scope: CoroutineScope,
) {
    private val store = AccountStore(accounts, "new-chapters.json", NewChapterState.serializer(), NewChapterState(), scope)

    val needsBaseline: Boolean get() = !store.data.value.checked

    // silent: remember how the shelf looks now without announcing anything (the first look, or after turning it on)
    suspend fun check(silent: Boolean = false): CheckResult {
        val signedIn = withTimeoutOrNull(SESSION_WAIT_MS) { sessions.state.first { it !is SessionState.Loading } }
        if (signedIn !is SessionState.SignedIn) return CheckResult.Skipped
        if (!settings.settings.first().notifyNewChapters) return CheckResult.Skipped
        val account = accounts.key.value ?: return CheckResult.Skipped

        val shelf = try {
            loadShelf()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return CheckResult.Failed
        }
        val before = store.data.value
        val now = shelf.associate { it.id to it.seen() }
        store.set(NewChapterState(checked = true, series = now))
        if (silent || !before.checked) return CheckResult.Done

        val news = shelf.filter { hasNewChapter(before.series[it.id], now.getValue(it.id)) }
        if (news.isNotEmpty() && notifier.enabled) {
            val notices = news.take(MAX_NOTICES).map { series ->
                NewChapterNotice(series.id, series.name ?: series.originalName.orEmpty(), covers.series(series.id, COVER_W, COVER_H))
            }
            notifier.newChapters(notices, account)
        }
        return CheckResult.Done
    }

    private suspend fun loadShelf(): List<SeriesDto> {
        val all = ArrayList<SeriesDto>()
        for (page in 1..MAX_PAGES) {
            val result = repo.series(libraryId = null, page = page, pageSize = PAGE_SIZE, wantToRead = true)
            all += result.items
            if (!result.hasMore) break
        }
        return all
    }

    private companion object {
        const val SESSION_WAIT_MS = 10_000L
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 5
        const val MAX_NOTICES = 8
        const val COVER_W = 192
        const val COVER_H = 288
    }
}
