package com.romanianguy.klover.ui.series

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.chapters.InnerChapter
import com.romanianguy.klover.data.chapters.InnerReadMarks
import com.romanianguy.klover.data.chapters.Whole
import com.romanianguy.klover.data.chapters.detectInnerChapters
import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.lookup.ChapterLookup
import com.romanianguy.klover.data.lookup.VolumeCovers
import com.romanianguy.klover.data.lookup.asksMangaDex
import com.romanianguy.klover.data.lookup.estimateInnerChapters
import com.romanianguy.klover.data.marks.MarkKind
import com.romanianguy.klover.data.marks.MarkQueue
import com.romanianguy.klover.data.marks.MarkResult
import com.romanianguy.klover.data.marks.PendingMark
import com.romanianguy.klover.data.marks.applyPending
import com.romanianguy.klover.data.model.ChapterDto
import com.romanianguy.klover.data.model.ContentFormat
import com.romanianguy.klover.data.model.LibraryKind
import com.romanianguy.klover.data.model.SeriesDetailDto
import com.romanianguy.klover.data.model.SeriesDto
import com.romanianguy.klover.data.model.SeriesMetadataDto
import com.romanianguy.klover.data.prefs.MangaDexCovers
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.repo.ReaderRepository
import com.romanianguy.klover.data.stats.ReadingPace
import com.romanianguy.klover.data.stats.estimatePace
import com.romanianguy.klover.data.stats.paceKey
import com.romanianguy.klover.data.stats.paceKindForSeries
import com.romanianguy.klover.ui.common.Loadable
import com.romanianguy.klover.ui.common.loadable
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

data class SeriesUiState(
    val series: Loadable<SeriesDto> = Loadable.Loading,
    val detail: Loadable<SeriesDetailDto> = Loadable.Loading,
    val resume: ChapterDto? = null,
    val metadata: SeriesMetadataDto? = null,
    val wantToRead: Boolean? = null,
)

class SeriesViewModel(
    private val seriesId: Int,
    private val repo: LibraryRepository,
    private val reader: ReaderRepository,
    private val lookup: ChapterLookup,
    private val settings: SettingsStore,
    private val marks: InnerReadMarks,
    private val pace: ReadingPace,
    private val marksQueue: MarkQueue,
    private val volumeCovers: VolumeCovers,
    private val covers: CoverBitmaps,
) : ViewModel() {
    val waitingToSync: StateFlow<Boolean> = marksQueue.pending
        .map { list -> list.any { it.seriesId == seriesId } }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val libraryKind = MutableStateFlow<LibraryKind?>(null)

    val innerMarks: StateFlow<Map<String, Boolean>> = marks.marks

    internal fun markInner(
        file: ChapterDto,
        chapters: List<InnerChapter>,
        chapter: InnerChapter,
        read: Boolean,
        pagesRead: Int,
        onFailed: () -> Unit,
    ): Int {
        val before = marks.snapshot()
        val whole = marks.mark(file.id, chapters, chapter, read, pagesRead)
        val failed = { marks.restore(before); onFailed() }
        return when {
            whole == Whole.Read && pagesRead < file.pages -> { markChapter(file.id, true, failed); file.pages }
            whole == Whole.Unread && pagesRead > 0 -> { markChapter(file.id, false, failed); 0 }
            whole == Whole.Read -> file.pages
            whole == Whole.Unread -> 0
            else -> pagesRead
        }
    }

    private val inner = HashMap<Int, List<InnerChapter>>()

    internal suspend fun innerChaptersOf(tile: Tile): List<InnerChapter> {
        val file = tile.chapters.singleOrNull() ?: return emptyList()
        val detected = innerChapters(file.id)
        if (detected.isNotEmpty()) return detected
        val volume = tile.volumeOrder.takeIf { it >= 1f && it == it.toInt().toFloat() }?.toInt() ?: return emptyList()
        val s = settings.settings.first()
        if (!s.chapterLookup || !libraryAsksMangaDex()) return emptyList()
        val series = (_state.value.series as? Loadable.Ready)?.value ?: return emptyList()
        val titles = listOfNotNull(series.name, series.originalName, series.localizedName)
        val found = lookup.volumeChapters(titles, volume, network = !s.incognito) ?: return emptyList()
        return estimateInnerChapters(found, file.pages)
    }

    suspend fun innerChapters(chapterId: Int): List<InnerChapter> {
        inner[chapterId]?.let { return it }
        val found = runCatching { detectInnerChapters(reader.chapterInfo(chapterId)) }.getOrDefault(emptyList())
        inner[chapterId] = found
        return found
    }

    private val _state = MutableStateFlow(SeriesUiState())
    val state: StateFlow<SeriesUiState> = _state.asStateFlow()

    val secondsPerPage: StateFlow<Float?> = combine(
        pace.samples,
        state.map { (it.series as? Loadable.Ready)?.value }.distinctUntilChanged(),
        libraryKind,
    ) { samples, series, library ->
        val kind = series?.let { paceKindForSeries(ContentFormat.from(it.format), library) } ?: return@combine null
        estimatePace(kind, samples[kind.key], samples[paceKey(kind, seriesId)], null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        load()
        viewModelScope.launch {
            val series = (state.first { it.series is Loadable.Ready }.series as Loadable.Ready).value
            libraryKind.value = runCatching { repo.libraries() }.getOrNull()
                ?.firstOrNull { it.id == series.libraryId }?.let { LibraryKind.from(it.type) }
        }
    }

    fun reload() {
        _state.value = SeriesUiState()
        load()
    }

    private var shown = false

    // the first time the initial load runs, later (back from the reader) data refreshes in place without a loading
    // flash
    fun onShown() {
        if (shown) load() else shown = true
    }

    fun setWantToRead(add: Boolean) {
        viewModelScope.launch {
            val before = _state.value.wantToRead
            _state.update { it.copy(wantToRead = add) }
            if (runCatching { repo.setWantToRead(seriesId, add) }.isFailure) _state.update { it.copy(wantToRead = before) }
        }
    }

    fun markSeries(read: Boolean) = mark(PendingMark(MarkKind.Series, seriesId, 0, read))

    fun markVolume(volumeId: Int, read: Boolean) = mark(PendingMark(MarkKind.Volume, seriesId, volumeId, read))

    fun markChapter(chapterId: Int, read: Boolean, onFailed: () -> Unit = {}) =
        mark(PendingMark(MarkKind.Chapter, seriesId, chapterId, read), onFailed)

    private fun mark(mark: PendingMark, onFailed: () -> Unit = {}) {
        viewModelScope.launch {
            if (marksQueue.mark(mark) == MarkResult.Failed) onFailed()
            load()
        }
    }

    // volume id -> the cover MangaDex has for it, for the volumes whose own cover is to be swapped
    private val _coverOverrides = MutableStateFlow<Map<Int, String>>(emptyMap())
    val coverOverrides: StateFlow<Map<Int, String>> = _coverOverrides.asStateFlow()

    private val pageVerdicts = HashMap<Int, Boolean>()

    // a long series has a hundred covers to look at; asking the server for all of them at once is rude
    private val pageChecks = Semaphore(6)

    private companion object {
        const val LIBRARY_WAIT_MS = 5_000L
    }

    init {
        viewModelScope.launch {
            combine(
                state.map { (it.series as? Loadable.Ready)?.value }.distinctUntilChanged { a, b -> a?.id == b?.id },
                state.map { s -> (s.detail as? Loadable.Ready)?.value?.volumes.orEmpty().map { it.id to it.minNumber } }
                    .distinctUntilChanged(),
                settings.settings.map { it.mangaDexCovers to it.dataSaver }.distinctUntilChanged(),
            ) { series, volumes, prefs -> Triple(series, volumes, prefs) }
                .collectLatest { (series, volumes, prefs) ->
                    _coverOverrides.value = coverOverridesFor(series, volumes, prefs.first, prefs.second)
                }
        }
    }

    // Only whole volume numbers can be told apart on MangaDex. Data saver fetches nothing it was not asked for, so neither
    // the lookup nor the look at the covers is made. Incognito is about reading, which leaves no trace; looking at a series
    // is not reading, so the covers still come
    private suspend fun coverOverridesFor(
        series: SeriesDto?,
        volumes: List<Pair<Int, Float>>,
        level: MangaDexCovers,
        dataSaver: Boolean,
    ): Map<Int, String> {
        if (series == null || level == MangaDexCovers.Off || dataSaver || !BuildConfig.CHAPTER_LOOKUP) return emptyMap()
        if (!libraryAsksMangaDex()) return emptyMap()
        val numbered = volumes.mapNotNull { (id, number) ->
            number.takeIf { it >= 1f && it == it.toInt().toFloat() }?.let { id to it.toInt() }
        }
        if (numbered.isEmpty()) return emptyMap()
        val titles = listOfNotNull(series.name, series.originalName, series.localizedName)
        val remote = volumeCovers.forSeries(titles, network = true) ?: return emptyMap()
        val wanted = numbered.filter { (_, number) -> number in remote }
        val swapped = coroutineScope {
            wanted.map { (id, number) ->
                async { if (level == MangaDexCovers.Always || pageChecks.withPermit { isPage(id) }) id to remote.getValue(number) else null }
            }.awaitAll()
        }
        return swapped.filterNotNull().toMap()
    }

    // a cover that cannot be had at all counts as a page: the volume has none of its own to keep
    private suspend fun isPage(volumeId: Int): Boolean {
        pageVerdicts[volumeId]?.let { return it }
        val verdict = covers.volumeIsBlackAndWhitePage(volumeId) ?: return true
        pageVerdicts[volumeId] = verdict
        return verdict
    }

    // MangaDex is only asked about the libraries it can know: manga, comics and light novels
    private suspend fun libraryAsksMangaDex(): Boolean =
        asksMangaDex(withTimeoutOrNull(LIBRARY_WAIT_MS) { libraryKind.filterNotNull().first() })

    private fun <T> keepIfFailed(old: Loadable<T>, new: Loadable<T>): Loadable<T> =
        if (new is Loadable.Failed && old is Loadable.Ready) old else new

    private var loadJob: Job? = null

    // a load still running when another starts is dropped, an older answer arriving last must not put old progress
    // back
    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val series = async {
                loadable { repo.series(seriesId) }.also { r -> _state.update { it.copy(series = keepIfFailed(it.series, r)) } }
            }
            val detail = async {
                loadable { applyPending(repo.seriesDetail(seriesId), seriesId, marksQueue.pending.value) }
                    .also { r -> _state.update { it.copy(detail = keepIfFailed(it.detail, r)) } }
            }
            val resume = async { runCatching { repo.continuePoint(seriesId) }.getOrNull() }
            val metadata = async { runCatching { repo.seriesMetadata(seriesId) }.getOrNull() }
            val shelf = async { runCatching { repo.isWantToRead(seriesId) }.getOrNull() }
            series.await(); detail.await()
            _state.update { it.copy(resume = resume.await(), metadata = metadata.await(), wantToRead = shelf.await()) }
        }
    }
}
