package com.romanianguy.klover.data.prefs

import com.romanianguy.klover.data.model.FileDimensionDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentDetectionTest {
    private val manga = 0
    private val comic = 1
    private val book = 2
    private val lightNovel = 4

    private fun page(w: Int, h: Int, n: Int = 0) = FileDimensionDto(width = w, height = h, pageNumber = n)

    private fun guess(
        library: Int,
        pages: List<FileDimensionDto>? = null,
        genres: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        language: String? = null,
    ) = detectContent(library, pages, genres, tags, language)

    @Test
    fun nothingToGoOnLeavesTheLibraryToDecide() {
        assertNull(guess(manga).direction)
        assertNull(guess(manga).style)
        assertNull(guess(comic, pages = listOf(page(900, 1300), page(900, 1300))).style)
    }

    @Test
    fun booksAreNeverGuessedAbout() {
        val tall = List(5) { page(800, 6000, it) }
        assertEquals(ContentGuess(), guess(book, pages = tall, tags = listOf("Webtoon")))
        assertEquals(ContentGuess(), guess(lightNovel, tags = listOf("manga")))
    }

    @Test
    fun tallPagesMakeAWebtoonLeftToRight() {
        val strips = List(6) { page(800, 5000 + it, it) }
        val g = guess(manga, pages = strips)
        assertEquals(ReadingStyle.Webtoon, g.style)
        assertEquals(ReadingDirection.LeftToRight, g.direction)
    }

    @Test
    fun aMostlyTallChapterWithAFewNormalPagesIsStillAStrip() {
        val pages = List(8) { page(800, 4000, it) } + List(2) { page(800, 1200, 8 + it) }
        assertEquals(ReadingStyle.Webtoon, guess(manga, pages = pages).style)
    }

    @Test
    fun aChapterOfOrdinaryPagesIsNotAStripEvenWithAFewTallOnes() {
        val pages = List(8) { page(900, 1350, it) } + List(2) { page(800, 4000, 8 + it) }
        assertNull(guess(manga, pages = pages).style)
    }

    @Test
    fun aSingleTallPageSaysNothing() {
        assertFalse(tallPages(listOf(page(800, 9000))))
        assertFalse(tallPages(null))
        assertFalse(tallPages(listOf(page(0, 0), page(0, 0))))
    }

    @Test
    fun theTagsNameAWebtoon() {
        assertEquals(ReadingStyle.Webtoon, guess(manga, tags = listOf("Webtoon")).style)
        assertEquals(ReadingStyle.Webtoon, guess(comic, genres = listOf("Long Strip")).style)
        assertEquals(ReadingStyle.Webtoon, guess(comic, tags = listOf("long-strip")).style)
    }

    @Test
    fun anExplicitDirectionTagWins() {
        assertEquals(ReadingDirection.RightToLeft, guess(comic, tags = listOf("Right to Left")).direction)
        assertEquals(ReadingDirection.RightToLeft, guess(comic, tags = listOf("RTL")).direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, tags = listOf("Left-to-Right")).direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, tags = listOf("LTR"), language = "ja").direction)
    }

    @Test
    fun theLanguageSaysHowItReads() {
        assertEquals(ReadingDirection.RightToLeft, guess(comic, language = "ja").direction)
        assertEquals(ReadingDirection.RightToLeft, guess(comic, language = "ja-JP").direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, language = "ko").direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, language = "zh-CN").direction)
        assertNull(guess(manga, language = "en").direction)
    }

    @Test
    fun mangaMeansRightToLeftUnlessItIsKoreanOrChineseOrWestern() {
        assertEquals(ReadingDirection.RightToLeft, guess(comic, genres = listOf("Manga")).direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, tags = listOf("Manhwa")).direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, tags = listOf("Manhua", "Manga")).direction)
        assertEquals(ReadingDirection.LeftToRight, guess(manga, tags = listOf("Western")).direction)
    }

    @Test
    fun aWordInsideAnotherWordIsNotAMatch() {
        assertNull(guess(comic, tags = listOf("Mangalore Diaries")).direction)
        assertNull(guess(comic, tags = listOf("Ultra")).direction)
        assertTrue(tallPages(List(3) { page(100, 300) }))
    }
}
