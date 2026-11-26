package com.romanianguy.klover.ui.reader.book

// the stretch of a section's text the reader has picked, from..until
internal fun wordAround(text: String, offset: Int): IntRange {
    if (text.isEmpty()) return 0 until 0
    val at = offset.coerceIn(0, text.length - 1)
    if (!text[at].isLetterOrDigit() && !(at > 0 && text[at - 1].isLetterOrDigit())) return at until at + 1
    var start = if (text[at].isLetterOrDigit()) at else at - 1
    var end = start
    while (start > 0 && isWordChar(text[start - 1])) start--
    while (end < text.length && isWordChar(text[end])) end++
    return start until end
}

private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '’' || c == '-'

// one paragraph of the speech text: blocks are told apart by line breaks
internal fun paragraphAround(text: String, offset: Int): IntRange {
    if (text.isEmpty()) return 0 until 0
    val at = offset.coerceIn(0, text.length - 1)
    var start = at
    while (start > 0 && text[start - 1] != '\n') start--
    var end = at
    while (end < text.length && text[end] != '\n') end++
    return start until end
}

// the next wider pick: the word, then its sentence, then its paragraph
internal fun widerThan(text: String, current: IntRange): IntRange {
    val sentence = sentenceAt(text, current.first)
    val coversSentence = current.first <= sentence.first && current.last >= sentence.last
    return if (coversSentence) paragraphAround(text, current.first) else sentence
}
