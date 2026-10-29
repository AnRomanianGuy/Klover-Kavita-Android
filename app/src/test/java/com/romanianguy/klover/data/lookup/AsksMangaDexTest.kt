package com.romanianguy.klover.data.lookup

import com.romanianguy.klover.data.model.LibraryKind
import org.junit.Assert.assertEquals
import org.junit.Test

class AsksMangaDexTest {
    @Test
    fun onlyMangaComicsAndLightNovelsAreAsked() {
        val asked = LibraryKind.entries.filter { asksMangaDex(it) }
        assertEquals(
            setOf(LibraryKind.Manga, LibraryKind.Comic, LibraryKind.ComicVine, LibraryKind.LightNovel),
            asked.toSet(),
        )
    }

    @Test
    fun anUnknownLibraryIsNotAsked() {
        assertEquals(false, asksMangaDex(null))
    }
}
