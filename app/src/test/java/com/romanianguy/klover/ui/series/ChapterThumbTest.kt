package com.romanianguy.klover.ui.series

import com.romanianguy.klover.data.model.ChapterDto
import com.romanianguy.klover.data.model.MangaFileDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterThumbTest {
    private fun chapter(format: Int?) = ChapterDto(id = 7, files = if (format == null) emptyList() else listOf(MangaFileDto(format = format)))

    @Test
    fun a_file_of_its_own_uses_its_cover_whatever_it_is() {
        for (format in 0..4) assertEquals(THUMB_COVER, thumbnailPage(chapter(format), -1))
    }

    @Test
    fun a_part_of_a_comic_file_uses_the_page_it_starts_at() {
        assertEquals(42, thumbnailPage(chapter(format = 0), 42))
        assertEquals(42, thumbnailPage(chapter(format = 1), 42))
    }

    @Test
    fun a_part_of_a_book_or_pdf_has_no_picture() {
        assertNull(thumbnailPage(chapter(format = 3), 5))
        assertNull(thumbnailPage(chapter(format = 4), 5))
    }

    @Test
    fun a_file_that_says_nothing_is_taken_for_pages() {
        assertEquals(0, thumbnailPage(chapter(format = null), 0))
    }
}
