package com.romanianguy.klover.ui.series

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.romanianguy.klover.data.tracking.EntryChange
import com.romanianguy.klover.data.tracking.FuzzyDate
import com.romanianguy.klover.data.tracking.TrackLink
import com.romanianguy.klover.data.tracking.TrackMedia
import com.romanianguy.klover.data.tracking.TrackStatus
import com.romanianguy.klover.data.tracking.TrackedMedia
import com.romanianguy.klover.data.tracking.Tracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TrackUiState(
    val connected: Boolean = false,
    val link: TrackLink? = null,
    // the entry as AniList has it; null while it is being asked for, or when the series is linked but not on the person's list
    val tracked: TrackedMedia? = null,
    val busy: Boolean = false,
    val query: String = "",
    val results: List<TrackMedia> = emptyList(),
    // the last request to AniList did not work
    val problem: Boolean = false,
)

// the "Track on AniList" sheet of one series: link it to an AniList entry, then set where the person is on that entry
class TrackViewModel(
    private val seriesId: Int,
    private val tracker: Tracker,
) : ViewModel() {
    private data class Local(
        val tracked: TrackedMedia? = null,
        val busy: Boolean = false,
        val query: String = "",
        val results: List<TrackMedia> = emptyList(),
        val problem: Boolean = false,
    )

    private val local = MutableStateFlow(Local())

    val state: StateFlow<TrackUiState> = combine(tracker.state, local) { account, l ->
        val link = account.links[seriesId]
        TrackUiState(
            connected = account.connected,
            link = link,
            tracked = l.tracked?.takeIf { link != null && it.media.id == link.mediaId },
            busy = l.busy,
            query = l.query,
            results = l.results,
            problem = l.problem,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrackUiState())

    // the sheet opened: a linked series gets its entry fetched. A series that is not linked shows the search, which looks
    // up its title itself
    fun start() {
        val account = tracker.state.value
        if (account.connected && account.links.containsKey(seriesId)) refresh()
    }

    fun refresh() = request { local.update { l -> l.copy(tracked = tracker.tracked(seriesId)) } }

    fun search(text: String) {
        val query = text.trim()
        local.update { it.copy(query = text) }
        if (query.isEmpty()) {
            local.update { it.copy(results = emptyList()) }
            return
        }
        request { local.update { it.copy(results = tracker.search(query)) } }
    }

    fun pick(media: TrackMedia) = request {
        val found = tracker.linkTo(seriesId, media)
        local.update { it.copy(tracked = found, results = emptyList()) }
    }

    // forgets the link on this phone; the entry on AniList stays
    fun unlink() {
        tracker.unlink(seriesId)
        local.update { Local(query = it.query) }
    }

    fun removeFromList() {
        val entry = local.value.tracked?.entry ?: return
        request {
            tracker.removeEntry(seriesId, entry.entryId)
            local.update { it.copy(tracked = it.tracked?.copy(entry = null)) }
        }
    }

    fun setStatus(status: TrackStatus) {
        val today = LocalDate.now().let { FuzzyDate(it.year, it.monthValue, it.dayOfMonth) }
        val isNew = state.value.tracked?.entry == null
        edit(
            EntryChange(
                status = status,
                startedAt = today.takeIf { isNew && status == TrackStatus.Reading },
                completedAt = today.takeIf { status == TrackStatus.Completed },
            ),
        )
    }

    fun setProgress(chapters: Int) = edit(EntryChange(progress = chapters.coerceAtLeast(0)))

    fun setVolumes(volumes: Int) = edit(EntryChange(progressVolumes = volumes.coerceAtLeast(0)))

    // whole points out of 10; 0 is no score
    fun setScore(points: Int) = edit(EntryChange(score = points.coerceIn(0, 10) * 10))

    private fun edit(change: EntryChange) {
        val shown = state.value.tracked ?: return
        request {
            val entry = tracker.edit(seriesId, change)
            if (entry != null) local.update { it.copy(tracked = shown.copy(entry = entry)) }
        }
    }

    // one request at a time shows as busy; a failure is shown instead of thrown (a token AniList refused signs out in
    // the Tracker, which the sheet sees as not connected any more)
    private fun request(block: suspend () -> Unit) {
        viewModelScope.launch {
            local.update { it.copy(busy = true, problem = false) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                local.update { it.copy(problem = true) }
            } finally {
                local.update { it.copy(busy = false) }
            }
        }
    }
}
