package com.romanianguy.klover.data.prefs

import com.romanianguy.klover.data.model.FileDimensionDto
import com.romanianguy.klover.data.model.LibraryKind

// what a series is, from what Kavita says about it and what its pages look like. A null means there is no evidence,
// so the library's own default stays
data class ContentGuess(val direction: ReadingDirection? = null, val style: ReadingStyle? = null)

private val VERTICAL_PHRASES = listOf("webtoon", "long strip", "longstrip", "vertical scroll")
private val RIGHT_TO_LEFT = listOf("right to left", "rtl")
private val LEFT_TO_RIGHT = listOf("left to right", "ltr")

// read right to left only when it is Japanese made; Korean and Chinese comics and western ones go left to right
private val LEFT_TO_RIGHT_WORDS = setOf("manhwa", "manhua", "western")
private val LEFT_TO_RIGHT_LANGUAGES = listOf("ko", "zh")

// a page this much taller than it is wide belongs to a strip, not to a printed page
private const val STRIP_RATIO = 2f
private const val STRIP_SHARE = 0.6f

private fun normal(tag: String) = tag.lowercase().replace('-', ' ').replace('_', ' ').trim()

private fun words(tag: String) = normal(tag).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }

private fun List<String>.mention(phrases: List<String>): Boolean = any { tag ->
    val text = normal(tag)
    phrases.any { phrase -> if (' ' in phrase) phrase in text else phrase in words(tag) }
}

internal fun tallPages(pages: List<FileDimensionDto>?): Boolean {
    val sized = pages.orEmpty().filter { it.width > 0 && it.height > 0 }
    if (sized.size < 2) return false
    return sized.count { it.height >= STRIP_RATIO * it.width } >= STRIP_SHARE * sized.size
}

fun detectContent(
    libraryType: Int?,
    pages: List<FileDimensionDto>?,
    genres: List<String>,
    tags: List<String>,
    language: String?,
): ContentGuess {
    val kind = libraryType?.let(LibraryKind::from)
    if (kind == LibraryKind.Book || kind == LibraryKind.LightNovel) return ContentGuess()
    val labels = genres + tags
    val vertical = labels.mention(VERTICAL_PHRASES) || tallPages(pages)
    val lang = language.orEmpty().lowercase()
    val direction = when {
        labels.mention(RIGHT_TO_LEFT) -> ReadingDirection.RightToLeft
        labels.mention(LEFT_TO_RIGHT) -> ReadingDirection.LeftToRight
        vertical -> ReadingDirection.LeftToRight
        lang.startsWith("ja") -> ReadingDirection.RightToLeft
        LEFT_TO_RIGHT_LANGUAGES.any { lang.startsWith(it) } -> ReadingDirection.LeftToRight
        labels.mention(LEFT_TO_RIGHT_WORDS.toList()) -> ReadingDirection.LeftToRight
        labels.mention(listOf("manga")) -> ReadingDirection.RightToLeft
        else -> null
    }
    return ContentGuess(direction, if (vertical) ReadingStyle.Webtoon else null)
}
