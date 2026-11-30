package com.romanianguy.klover.data.notify

import android.os.SystemClock
import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.model.SeriesDetailDto
import com.romanianguy.klover.data.model.SeriesDto
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.session.SessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlinx.serialization.Serializable

// what we knew about a series at the last check
@Serializable
data class SeenSeries(val pages: Int = 0, val added: String = "")

@Serializable
data class NewChapterState(
    // false until the shelf has been checked once, so series already there are not announced
    val checked: Boolean = false,
    val series: Map<Int, SeenSeries> = emptyMap(),
)

fun SeriesDto.seen() = SeenSeries(pages, lastChapterAddedUtc ?: lastChapterAdded.orEmpty())

// News means the series was on the shelf before and has gained pages or a newer chapter date. Fewer pages (a rescan,
// a removed chapter) is not news. Dates are ISO 8601 from one server, so comparing the strings compares the times
fun hasNewChapter(before: SeenSeries?, now: SeenSeries): Boolean {
    if (before == null) return false
    return now.pages > before.pages || (now.added.isNotEmpty() && now.added > before.added)
}

// The newest chapter (or the volume, when chapters have no number of their own) that has not been started: what a notice
// names. It is the newest unread one, which is the new one most of the time but not always; null when it cannot be told
class NewestUnread(val volume: Boolean, val value: String)

fun newestUnread(detail: SeriesDetailDto): NewestUnread? {
    val all = detail.volumes.flatMap { v -> v.chapters.filterNot { it.isSpecial }.map { it to v } } +
        detail.chapters.filterNot { it.isSpecial }.map { it to null }
    val (chapter, volume) = all.maxByOrNull { it.first.sortOrder } ?: return null
    if (chapter.pagesRead > 0) return null
    val number = chapter.number?.trim().orEmpty()
    // 0 is what older Kavita gives a chapter inside a volume, so it names nothing
    val numbered = number.toFloatOrNull()?.let { it > 0f && abs(it) < NO_NUMBER } ?: false
    return when {
        numbered -> NewestUnread(false, number)
        volume != null && volume.number > 0 -> NewestUnread(true, volume.number.toString())
        else -> null
    }
}

// Kavita writes a chapter that has no number as -100000
private const val NO_NUMBER = 99_999f

enum class CheckResult { Done, Skipped, Failed }

// checks the Want to read shelf for chapters added since the last check and posts a quiet notice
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

    // turning the setting off forgets the baseline, so turning it on again starts from the shelf as it is then
    fun forget() {
        store.set(NewChapterState())
        store.flush()
    }

    // The first check only records the shelf; later checks announce series that gained a chapter
    suspend fun check(): CheckResult {
        val signedIn = withTimeoutOrNull(SESSION_WAIT_MS) { sessions.state.first { it !is SessionState.Loading } }
        if (signedIn !is SessionState.SignedIn) return CheckResult.Skipped
        // right after process start the account key and its data lag behind the session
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
        // flush now: the process can die right after the job, before the store's delayed save
        store.flush()
        if (!before.checked) return CheckResult.Done

        val news = shelf.filter { hasNewChapter(before.series[it.id], now.getValue(it.id)) }
        if (news.isNotEmpty() && notifier.enabled) {
            val deadline = SystemClock.elapsedRealtime() + DETAILS_BUDGET_MS
            val notices = news.take(MAX_NOTICES).map { series ->
                // one budget for all the lookups, so a slow server cannot stretch this to every series' full wait
                val wait = minOf(DETAIL_WAIT_MS, deadline - SystemClock.elapsedRealtime())
                val newest = if (wait <= 0) {
                    null
                } else {
                    withTimeoutOrNull(wait) {
                        try {
                            repo.seriesDetail(series.id)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }?.let(::newestUnread)
                }
                NewChapterNotice(series.id, series.name ?: series.originalName.orEmpty(), covers.series(series.id, COVER_W, COVER_H), newest)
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
        const val DETAIL_WAIT_MS = 6_000L
        const val DETAILS_BUDGET_MS = 15_000L
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 5
        const val MAX_NOTICES = 8
        const val COVER_W = 192
        const val COVER_H = 288
    }
}
