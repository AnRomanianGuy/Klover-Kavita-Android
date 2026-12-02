package com.romanianguy.klover.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.servers.Connections
import com.romanianguy.klover.data.servers.MediaSource
import com.romanianguy.klover.data.servers.MergeStore
import com.romanianguy.klover.data.servers.MergedLibraryPager
import com.romanianguy.klover.data.servers.MergedSeries
import com.romanianguy.klover.ui.LaunchRequests
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class MergedLibraryState(
    val query: String = "",
    val items: List<MergedSeries> = emptyList(),
    val loadingFirstPage: Boolean = true,
    val loadingMore: Boolean = false,
    val endReached: Boolean = false,
    val failed: Boolean = false,
    // the names of the profiles whose server could not be read
    val unreachable: List<String> = emptyList(),
)

// the Library of a merged profile: the series of every merged server in one list
@OptIn(FlowPreview::class)
class MergedLibraryViewModel(
    private val wantToRead: Boolean,
    private val merges: MergeStore,
    private val profiles: ProfileStore,
    private val connections: Connections,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val _state = MutableStateFlow(MergedLibraryState())
    val state: StateFlow<MergedLibraryState> = _state.asStateFlow()

    private var pager: MergedLibraryPager? = null
    private var job: Job? = null
    private var shown = false

    init {
        reload()
        viewModelScope.launch {
            _state.map { it.query }.distinctUntilChanged().drop(1).debounce(350).collect { reload() }
        }
    }

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    fun retry() = reload()

    // back from the reader: the same number of series again, so the progress shows without the grid jumping
    fun onShown() {
        if (!shown) {
            shown = true
            return
        }
        val s = _state.value
        if (s.loadingFirstPage || s.failed) return
        val count = s.items.size
        job?.cancel()
        job = viewModelScope.launch {
            val fresh = MergedLibraryPager(sources(), s.query, wantToRead = wantToRead)
            try {
                while (fresh.items.size < count && !fresh.finished) fresh.loadMore()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            pager = fresh
            publish(fresh)
        }
    }

    fun loadMore() {
        val s = _state.value
        val current = pager ?: return
        if (s.loadingFirstPage || s.loadingMore || s.endReached || s.failed) return
        _state.update { it.copy(loadingMore = true) }
        job = viewModelScope.launch { load(current) }
    }

    private fun reload() {
        job?.cancel()
        val fresh = MergedLibraryPager(sources(), _state.value.query, wantToRead = wantToRead)
        pager = fresh
        _state.update { it.copy(items = emptyList(), loadingFirstPage = true, loadingMore = false, endReached = false, failed = false) }
        job = viewModelScope.launch { load(fresh) }
    }

    private suspend fun load(target: MergedLibraryPager) {
        try {
            target.loadMore()
            publish(target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loadingFirstPage = false, loadingMore = false, failed = it.items.isEmpty()) }
        }
    }

    private fun publish(source: MergedLibraryPager) {
        val names = source.unreachable.map(::label)
        _state.update {
            it.copy(
                items = source.items,
                loadingFirstPage = false,
                loadingMore = false,
                endReached = source.finished,
                // nothing came out and a server could not be read: that is an error, not an empty library
                failed = source.items.isEmpty() && source.finished && names.isNotEmpty(),
                unreachable = names,
            )
        }
    }

    // the profile's name, and its server too when two merged profiles are called the same
    private fun label(key: String): String {
        val all = profiles.profiles.value
        val profile = all.firstOrNull { it.key == key } ?: return key
        val group = profiles.activeKey.value?.let { merges.groupOf(it)?.keys }.orEmpty()
        val clash = all.count { it.key in group && it.displayName == profile.displayName } > 1
        return if (clash) "${profile.displayName} (${profile.serverUrl.removePrefix("https://").removePrefix("http://")})" else profile.displayName
    }

    private fun sources(): List<MediaSource> {
        val active = profiles.activeKey.value ?: return emptyList()
        return connections.sources(merges.groupOf(active)?.keys ?: listOf(active))
    }

    // the copy read furthest opens; when that is on another server, that profile is signed in first, and the series is opened
    // once the app has started up as it
    fun open(card: MergedSeries, openHere: (Int) -> Unit) {
        val active = profiles.activeKey.value
        val target = card.primaryFor(active)
        val id = target.ref.id.toIntOrNull() ?: return
        val key = target.ref.profileKey
        if (key == active) {
            openHere(id)
            return
        }
        appScope.launch {
            if (!profiles.switchTo(key)) return@launch
            withTimeoutOrNull(SWITCH_WAIT_MS) { profiles.activeKey.first { it == key } }
            LaunchRequests.pending.value = LaunchRequests.OpenSeries(id, key)
        }
    }

    private companion object {
        const val SWITCH_WAIT_MS = 5_000L
    }
}
