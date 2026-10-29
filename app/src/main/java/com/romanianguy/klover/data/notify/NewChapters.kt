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
import kotlinx.coroutines.flow.filterNotNull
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

    // turned off: the next time it is turned on starts from how the shelf is then, not from how it was
    fun forget() {
        store.set(NewChapterState())
        store.flush()
    }

    // The first look at a shelf only remembers it. After that, a series that gained a chapter is announced
    suspend fun check(): CheckResult {
        val signedIn = withTimeoutOrNull(SESSION_WAIT_MS) { sessions.state.first { it !is SessionState.Loading } }
        if (signedIn !is SessionState.SignedIn) return CheckResult.Skipped
        // the account key and its data trail the session when the process has only just started
        val account = withTimeoutOrNull(SESSION_WAIT_MS) { accounts.key.filterNotNull().first() } ?: return CheckResult.Skipped
        store.sync()
        if (!settings.settings.first().notifyNewChapters) return CheckResult.Skipped

        val shelf = try {
            loadShelf()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return CheckResult.Failed
        }
        val before = store.data.value
        val now = shelf.associate { it.id to it.seen() }
        store.set(NewChapterState(checked = true, series = now))
        // the process can be gone as soon as the job ends, before the store's delayed save
        store.flush()
        if (!before.checked) return CheckResult.Done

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
