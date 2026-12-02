package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.model.ChapterDto
import com.romanianguy.klover.data.model.PagedResult
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.repo.ReaderRepository

class KavitaSource(
    override val profileKey: String,
    private val library: LibraryRepository,
    private val reader: ReaderRepository,
    private val urls: ServerUrls,
) : MediaSource {
    override val kind = ServerKind.Kavita

    override suspend fun libraries(): List<SourceLibrary> =
        library.libraries().map { SourceLibrary(it.id.toString(), it.name.orEmpty()) }

    override suspend fun series(
        libraryId: String?,
        query: String,
        page: Int,
        pageSize: Int,
        wantToRead: Boolean,
    ): PagedResult<SourceSeries> {
        val result = library.series(libraryId?.toIntOrNull(), query, page = page, pageSize = pageSize, wantToRead = wantToRead)
        return PagedResult(
            items = result.items.map {
                val title = it.name?.takeIf(String::isNotBlank) ?: it.localizedName.orEmpty()
                SourceSeries(
                    ref = SeriesRef(profileKey, it.id.toString()),
                    kind = kind,
                    title = title,
                    sortTitle = it.sortName?.takeIf(String::isNotBlank) ?: title,
                    cover = urls.seriesCover(it.id),
                    pages = it.pages,
                    pagesRead = it.pagesRead,
                )
            },
            currentPage = result.currentPage,
            totalPages = result.totalPages,
            totalItems = result.totalItems,
        )
    }

    override suspend fun setWantToRead(seriesId: String, add: Boolean) {
        library.setWantToRead(seriesId.toIntOrNull() ?: return, add)
    }

    override suspend fun chapters(seriesId: String): List<SourceChapter> {
        val id = seriesId.toIntOrNull() ?: return emptyList()
        val detail = library.seriesDetail(id)
        val libraryId = library.series(id).libraryId.toString()
        fun chapter(dto: ChapterDto, volume: Float?, parent: Int) = SourceChapter(
            id = dto.id.toString(),
            key = ChapterKey(volume, numbered(dto.minNumber)),
            title = dto.titleName?.takeIf { it.isNotBlank() } ?: dto.title.orEmpty(),
            pages = dto.pages,
            pagesRead = dto.pagesRead,
            parentId = parent.toString(),
            libraryId = libraryId,
        )
        return detail.volumes.flatMap { volume ->
            volume.chapters.filterNot { it.isSpecial }.map { chapter(it, numbered(volume.minNumber), volume.id) }
        } + (detail.chapters + detail.storylineChapters).filterNot { it.isSpecial }.map { chapter(it, null, it.volumeId) }
    }

    override suspend fun saveProgress(seriesId: String, chapter: SourceChapter, pagesRead: Int) {
        reader.saveProgress(
            seriesId = seriesId.toIntOrNull() ?: return,
            chapterId = chapter.id.toIntOrNull() ?: return,
            volumeId = chapter.parentId?.toIntOrNull() ?: return,
            libraryId = chapter.libraryId?.toIntOrNull() ?: return,
            page = pagesRead,
        )
    }

    // Kavita writes a number that is not there as -100000
    private fun numbered(value: Float): Float? = value.takeIf { it > NO_NUMBER }

    private companion object {
        const val NO_NUMBER = -1000f
    }
}
