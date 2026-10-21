package com.romanianguy.klover.ui.reader.book

import androidx.compose.ui.graphics.Color
import org.jsoup.nodes.Element

internal val LIST_STYLES = setOf(
    "none", "disc", "circle", "square", "decimal", "decimal-leading-zero", "lower-alpha", "upper-alpha", "lower-latin",
    "upper-latin", "lower-roman", "upper-roman",
)

// the text a `content:` value stands for (strings, attr(), quotes); null for none/normal or
// anything that isn't plain text
internal fun cssContent(value: String, el: Element): String? {
    val v = value.trim()
    if (v.isEmpty() || v.equals("none", true) || v.equals("normal", true)) return null
    val out = StringBuilder()
    var i = 0
    while (i < v.length) {
        val c = v[i]
        when {
            c.isWhitespace() -> i++
            c == '"' || c == '\'' -> i = cssString(v, i, out)
            v.startsWith("attr(", i, ignoreCase = true) -> {
                val close = v.indexOf(')', i)
                if (close < 0) return null
                out.append(el.attr(v.substring(i + 5, close).trim()))
                i = close + 1
            }

            v.startsWith("open-quote", i, ignoreCase = true) -> {
                out.append('“')
                i += 10
            }

            v.startsWith("close-quote", i, ignoreCase = true) -> {
                out.append('”')
                i += 11
            }

            else -> return null
        }
    }
    return out.toString().takeIf { it.isNotEmpty() }
}

// reads a quoted CSS string starting at [start] into [out] and returns where it ended (handles \XXXX escapes)
private fun cssString(v: String, start: Int, out: StringBuilder): Int {
    val quote = v[start]
    var i = start + 1
    while (i < v.length) {
        val c = v[i]
        when {
            c == quote -> return i + 1
            c == '\\' && i + 1 < v.length -> {
                val next = v[i + 1]
                if (next.isHexDigit()) {
                    var j = i + 1
                    while (j < v.length && j < i + 7 && v[j].isHexDigit()) j++
                    val code = v.substring(i + 1, j).toInt(16)
                    out.appendCodePoint(if (code in 1..0x10FFFF && code !in 0xD800..0xDFFF) code else 0xFFFD)
                    // a space after the hex digits belongs to the escape
                    i = if (j < v.length && v[j].isWhitespace()) j + 1 else j
                } else if (next == '\n') {
                    i += 2
                } else {
                    out.append(next)
                    i += 2
                }
            }

            else -> {
                out.append(c)
                i++
            }
        }
    }
    return i
}

private fun Char.isHexDigit() = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

// a CSS length in em, for units we can convert (em, rem, px, pt, ...)
internal fun lengthEm(value: String): Float? {
    val v = value.trim().lowercase()
    if (v == "0") return 0f
    return when {
        v.endsWith("rem") -> v.dropLast(3).toFloatOrNull()
        v.endsWith("em") -> v.dropLast(2).toFloatOrNull()
        v.endsWith("ex") || v.endsWith("ch") -> v.dropLast(2).toFloatOrNull()?.div(2f)
        v.endsWith("px") -> v.dropLast(2).toFloatOrNull()?.div(16f)
        v.endsWith("pt") -> v.dropLast(2).toFloatOrNull()?.div(12f)
        v.endsWith("pc") -> v.dropLast(2).toFloatOrNull()
        v.endsWith("mm") -> v.dropLast(2).toFloatOrNull()?.times(0.2362f)
        v.endsWith("cm") -> v.dropLast(2).toFloatOrNull()?.times(2.362f)
        v.endsWith("in") -> v.dropLast(2).toFloatOrNull()?.times(6f)
        else -> null
    }
}

private val NAMED_COLORS = mapOf(
    "black" to 0xFF000000, "white" to 0xFFFFFFFF, "red" to 0xFFFF0000, "green" to 0xFF008000, "blue" to 0xFF0000FF,
    "gray" to 0xFF808080, "grey" to 0xFF808080, "silver" to 0xFFC0C0C0, "maroon" to 0xFF800000, "navy" to 0xFF000080,
    "olive" to 0xFF808000, "purple" to 0xFF800080, "teal" to 0xFF008080, "orange" to 0xFFFFA500, "brown" to 0xFFA52A2A,
    "yellow" to 0xFFFFFF00, "aqua" to 0xFF00FFFF, "cyan" to 0xFF00FFFF, "fuchsia" to 0xFFFF00FF, "magenta" to 0xFFFF00FF,
    "lime" to 0xFF00FF00, "darkred" to 0xFF8B0000, "darkgreen" to 0xFF006400, "darkblue" to 0xFF00008B, "crimson" to 0xFFDC143C,
    "gold" to 0xFFFFD700, "pink" to 0xFFFFC0CB, "dimgray" to 0xFF696969, "darkgray" to 0xFFA9A9A9,
)

// #rgb, #rrggbb, rgb(a) and common colour names; null for anything else
internal fun cssColor(value: String): Color? {
    val v = value.trim().lowercase()
    NAMED_COLORS[v]?.let { return Color(it) }
    if (v.startsWith("#")) {
        val hex = v.drop(1)
        return when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("").toLongOrNull(16)?.let { Color(0xFF000000 or it) }
            6 -> hex.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
            else -> null
        }
    }
    if (v.startsWith("rgb")) {
        val parts = v.substringAfter('(').substringBefore(')').split(',', '/', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        fun channel(s: String): Int? =
            if (s.endsWith("%")) s.dropLast(1).toFloatOrNull()?.times(2.55f)?.toInt() else s.toFloatOrNull()?.toInt()
        val r = channel(parts[0]) ?: return null
        val g = channel(parts[1]) ?: return null
        val b = channel(parts[2]) ?: return null
        return Color(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    }
    return null
}
