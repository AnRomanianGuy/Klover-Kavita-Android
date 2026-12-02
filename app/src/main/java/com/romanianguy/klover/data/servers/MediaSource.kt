package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.model.PagedResult

// a series on one profile's server. The id is text because not every server numbers its series
data class SeriesRef(val profileKey: String, val id: String)

data class SourceLibrary(val id: String, val name: String)

data class SourceSeries(
    val ref: SeriesRef,
    val kind: ServerKind,
    val title: String,
    val sortTitle: String,
    val cover: String?,
    val pages: Int,
    val pagesRead: Int,
)

// where a chapter sits in its series: the volume and the chapter number, either of which can be missing. Two servers that
// hold the same series are matched on this, because their ids and file layouts differ
data class ChapterKey(val volume: Float?, val number: Float?) {
    val usable: Boolean get() = volume != null || number != null
}

// a chapter (or the book of a volume) of a series. parentId and libraryId are what the server wants back when saving
data class SourceChapter(
    val id: String,
    val key: ChapterKey,
    val title: String,
    val pages: Int,
    val pagesRead: Int,
    val parentId: String? = null,
    val libraryId: String? = null,
)

// what a library listing and reading progress need from a server, so Kavita fills them today and another server later
interface MediaSource {
    val profileKey: String
    val kind: ServerKind

    suspend fun libraries(): List<SourceLibrary>

    // libraryId of null means all libraries; wantToRead lists the Want to read shelf instead
    suspend fun series(libraryId: String?, query: String, page: Int, pageSize: Int, wantToRead: Boolean = false): PagedResult<SourceSeries>

    // the chapters that can be matched with another server's; specials are left out
    suspend fun chapters(seriesId: String): List<SourceChapter>

    suspend fun setWantToRead(seriesId: String, add: Boolean)

    // pagesRead is how many pages are read, so the last page of a 20 page chapter is 20
    suspend fun saveProgress(seriesId: String, chapter: SourceChapter, pagesRead: Int)
}
