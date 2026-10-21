package com.romanianguy.klover.ui.reader.book

import java.util.IdentityHashMap
import org.jsoup.nodes.Element

internal class Decl(val value: String, val important: Boolean)

// the book's CSS, matched to a section's elements with jsoup selectors
internal class BookCss private constructor(private val rules: List<Rule>, val fonts: List<EmbeddedFont> = emptyList()) {
    // pseudo is before, after or first-letter for rules about that part of an element
    private class Rule(val selector: String, val specificity: Int, val order: Int, val decl: Map<String, Decl>, val pseudo: String? = null)

    // cascade: later and more specific rules win, !important beats the rest, the style attribute beats rules
    class Cascade(
        private val normal: Map<Element, Map<String, String>>,
        private val important: Map<Element, Map<String, String>>,
        // rules for each pseudo-element: normal and !important
        private val pseudo: Map<String, Pair<Map<Element, Map<String, String>>, Map<Element, Map<String, String>>>> = emptyMap(),
    ) {
        // what the CSS says about an element's ::before, ::after or ::first-letter, if anything
        fun resolvePseudo(el: Element, name: String): Map<String, String>? {
            val (rules, strong) = pseudo[name] ?: return null
            val a = rules[el]
            val b = strong[el]
            if (a == null && b == null) return null
            val out = HashMap<String, String>()
            a?.let(out::putAll)
            b?.let(out::putAll)
            return out
        }

        fun resolve(el: Element): Map<String, String> {
            val rules = normal[el]
            val strong = important[el]
            val inline = el.attr("style").takeIf { it.isNotBlank() }?.let(::parseDeclarations)
            if (rules == null && strong == null && inline == null) return emptyMap()
            val out = HashMap<String, String>()
            rules?.let(out::putAll)
            inline?.forEach { (k, d) -> if (!d.important) out[k] = d.value }
            strong?.let(out::putAll)
            inline?.forEach { (k, d) -> if (d.important) out[k] = d.value }
            return out
        }
    }

    fun cascade(root: Element): Cascade {
        if (rules.isEmpty()) return Cascade(emptyMap(), emptyMap())
        // elements each rule reaches, pseudo-elements kept apart
        val hits = HashMap<String?, IdentityHashMap<Element, ArrayList<Rule>>>()
        for (rule in rules) {
            val found = try {
                root.select(rule.selector)
            } catch (e: Exception) {
                continue // a selector jsoup does not know: the rule is left out
            }
            val bucket = hits.getOrPut(rule.pseudo) { IdentityHashMap() }
            for (el in found) bucket.getOrPut(el) { ArrayList() }.add(rule)
        }

        fun fold(bucket: Map<Element, ArrayList<Rule>>): Pair<Map<Element, Map<String, String>>, Map<Element, Map<String, String>>> {
            val normal = IdentityHashMap<Element, Map<String, String>>()
            val important = IdentityHashMap<Element, Map<String, String>>()
            for ((el, list) in bucket) {
                list.sortWith(compareBy<Rule>({ it.specificity }, { it.order }))
                val n = HashMap<String, String>()
                val i = HashMap<String, String>()
                for (r in list) for ((k, d) in r.decl) (if (d.important) i else n)[k] = d.value
                normal[el] = n
                if (i.isNotEmpty()) important[el] = i
            }
            return normal to important
        }

        val (normal, important) = fold(hits[null].orEmpty())
        val pseudo = HashMap<String, Pair<Map<Element, Map<String, String>>, Map<Element, Map<String, String>>>>()
        for ((name, bucket) in hits) if (name != null) pseudo[name] = fold(bucket)
        return Cascade(normal, important, pseudo)
    }

    companion object {
        val Empty = BookCss(emptyList())

        private const val MAX_FONTS = 8
        private val FONT_URL = Regex(
            "url\\(\\s*(['\"]?)(.*?)\\1\\s*\\)" + "(?:\\s*format\\(\\s*['\"]?([^'\")]*)['\"]?\\s*\\))?",
            RegexOption.IGNORE_CASE,
        )

        private const val MAX_RULES = 4000
        private val COMMENT = Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL)
        private val AT_STATEMENT = Regex("@[a-zA-Z-]+[^;{}]*;")

        // Kavita puts these in front of every selector (they stand for the section's container)
        private val SCOPE = Regex(
            "^(?:\\.reading-section|\\.book-content|body|html)(?:\\.(?:reading-section|book-content))*" +
                "(?![\\w-])\\s*(?:>\\s*)?",
        )

        // the parts of an element a rule can be about: text before and after it, its first letter
        private val PSEUDO_ELEMENT = Regex("::?(before|after|first-letter)\\s*$", RegexOption.IGNORE_CASE)

        // pseudo-elements and states a page can't have
        private val UNMATCHABLE = Regex(
            "::|:(?:before|after|first-line|first-letter|selection|hover|active|focus|visited|link|any-link|target|" +
                "checked|disabled|enabled|focus-within|focus-visible|lang|dir)\\b",
        )

        fun parse(text: String): BookCss {
            if (text.isBlank()) return Empty
            val rules = ArrayList<Rule>()
            val fonts = ArrayList<EmbeddedFont>()
            parseSheet(text.replace(COMMENT, ""), rules, intArrayOf(0), fonts)
            return if (rules.isEmpty() && fonts.isEmpty()) Empty else BookCss(rules.take(MAX_RULES), fonts.take(MAX_FONTS))
        }

        // @font-face: first source Android can read (TTF/OTF, not WOFF), with weight and slant
        private fun fontFace(body: String): EmbeddedFont? {
            val decl = parseDeclarations(body)
            val family = decl["font-family"]?.value?.split(',')?.firstOrNull()?.trim()?.trim('"', '\'')?.lowercase()
                ?.takeIf { it.isNotEmpty() } ?: return null
            val src = decl["src"]?.value ?: return null
            val url = FONT_URL.findAll(src).firstNotNullOfOrNull { m ->
                val format = m.groupValues[3].lowercase()
                val link = m.groupValues[2].trim()
                val path = link.substringBefore('?').lowercase()
                val lower = link.lowercase()
                val readable = format in setOf("truetype", "opentype", "ttf", "otf") ||
                    (format.isEmpty() && (path.endsWith(".ttf") || path.endsWith(".otf") || ".ttf" in lower || ".otf" in lower))
                if (readable && link.isNotEmpty() && !link.startsWith("data:")) link else null
            } ?: return null
            val weight = decl["font-weight"]?.value?.lowercase().orEmpty()
            val bold = weight == "bold" || weight == "bolder" || (weight.toIntOrNull() ?: 0) >= 600
            val style = decl["font-style"]?.value?.lowercase().orEmpty()
            return EmbeddedFont(family, url, bold, style == "italic" || style == "oblique")
        }

        private fun parseSheet(css: String, out: MutableList<Rule>, order: IntArray, fonts: MutableList<EmbeddedFont>) {
            var i = 0
            while (i < css.length) {
                val open = css.indexOf('{', i)
                if (open < 0) break
                val prelude = css.substring(i, open).replace(AT_STATEMENT, "").trim()
                val close = closingBrace(css, open)
                val body = css.substring(open + 1, close)
                i = close + 1
                if (prelude.startsWith("@")) {
                    // only screen media counts, other at-rules are ignored
                    if (prelude.startsWith("@media") && appliesToScreen(prelude.removePrefix("@media").trim())) {
                        parseSheet(body, out, order, fonts)
                    }
                    if (prelude.startsWith("@font-face")) fontFace(body)?.let(fonts::add)
                    continue
                }
                val decl = parseDeclarations(body)
                if (decl.isEmpty()) continue
                for (selector in splitSelectors(prelude)) {
                    // ::before, ::after and ::first-letter style a part of the element the selector names
                    val part = PSEUDO_ELEMENT.find(selector)
                    val own = if (part != null) selector.substring(0, part.range.first).trim() else selector
                    if (part != null && (own.isEmpty() || own.last() in "> +~")) continue
                    val scoped = scoped(own) ?: continue
                    out += Rule(scoped, specificity(scoped), order[0]++, decl, part?.groupValues?.get(1)?.lowercase())
                }
            }
        }

        private fun closingBrace(css: String, open: Int): Int {
            var depth = 0
            var quote = 0.toChar()
            for (k in open until css.length) {
                val c = css[k]
                if (quote != 0.toChar()) {
                    if (c == quote) quote = 0.toChar()
                    continue
                }
                when (c) {
                    '"', '\'' -> quote = c
                    '{' -> depth++
                    '}' -> if (--depth == 0) return k
                }
            }
            return css.length
        }

        private fun appliesToScreen(query: String): Boolean {
            val q = query.lowercase().trim()
            if (q.isEmpty() || q == "all" || q == "screen") return true
            // sizes and other features aren't guessed at; print, speech and e-ink rules are skipped
            return false
        }

        // split on commas, except inside brackets and parentheses
        private fun splitSelectors(text: String): List<String> {
            val out = ArrayList<String>()
            var depth = 0
            var start = 0
            for ((k, c) in text.withIndex()) {
                when (c) {
                    '(', '[' -> depth++
                    ')', ']' -> depth--
                    ',' -> if (depth == 0) {
                        out += text.substring(start, k)
                        start = k + 1
                    }
                }
            }
            out += text.substring(start)
            return out.map { it.trim() }.filter { it.isNotEmpty() }
        }

        private fun scoped(selector: String): String? {
            if (UNMATCHABLE.containsMatchIn(selector)) return null
            var s = selector.trim()
            var stripped = false
            while (true) {
                val m = SCOPE.find(s) ?: break
                s = s.substring(m.value.length)
                stripped = true
            }
            if (s.isEmpty()) return if (stripped) "body" else null
            return s
        }

        // ids, then classes/attributes/pseudo-classes, then tags, like CSS weighs them
        private fun specificity(selector: String): Int {
            val noStrings = selector.replace(QUOTED, "")
            val ids = ID_PART.findAll(noStrings).count()
            val classes = CLASS_PART.findAll(noStrings).count()
            val bare = noStrings.replace(SIMPLE_PARTS, " ")
            val tags = TAG_PART.findAll(bare).count()
            return ids * 10_000 + classes * 100 + tags
        }

        fun parseDeclarations(text: String): Map<String, Decl> {
            val out = HashMap<String, Decl>()
            for (part in splitDeclarations(text)) {
                val i = part.indexOf(':')
                if (i <= 0) continue
                val name = part.substring(0, i).trim().lowercase()
                var value = part.substring(i + 1).trim()
                val important = value.contains("!important", ignoreCase = true)
                value = value.replace("!important", "", ignoreCase = true).trim()
                if (value.isEmpty() || name.isEmpty()) continue
                // content text and font addresses keep their case
                expand(name, if (name == "content" || name == "src") value else value.lowercase(), important, out)
            }
            return out
        }

        // split on semicolons, except inside quotes and parentheses (data: urls)
        private fun splitDeclarations(text: String): List<String> {
            val out = ArrayList<String>()
            var depth = 0
            var quote = 0.toChar()
            var start = 0
            for ((k, c) in text.withIndex()) {
                if (quote != 0.toChar()) {
                    if (c == quote) quote = 0.toChar()
                    continue
                }
                when (c) {
                    '"', '\'' -> quote = c
                    '(' -> depth++
                    ')' -> depth--
                    ';' -> if (depth == 0) {
                        out += text.substring(start, k)
                        start = k + 1
                    }
                }
            }
            out += text.substring(start)
            return out
        }

        private val SIZE = Regex(
            "^(?:\\d*\\.?\\d+(?:px|pt|em|rem|%|ex|ch)?|x-small|small|medium|large|x-large|xx-large|smaller|larger)(?:/.*)?$",
        )

        private fun expand(name: String, value: String, important: Boolean, out: MutableMap<String, Decl>) {
            fun put(key: String, v: String) {
                out[key] = Decl(v, important)
            }
            when (name) {
                "margin", "padding" -> {
                    val v = value.split(SPACES)
                    if (v.size > 4) return
                    val top = v[0]
                    val right = v.getOrElse(1) { top }
                    val bottom = v.getOrElse(2) { top }
                    val left = v.getOrElse(3) { right }
                    put("$name-top", top)
                    put("$name-right", right)
                    put("$name-bottom", bottom)
                    put("$name-left", left)
                }

                "list-style" -> value.split(SPACES).firstOrNull { it in LIST_STYLES }?.let { put("list-style-type", it) }
                "font" -> {
                    val tokens = value.split(SPACES)
                    for (t in tokens) {
                        when {
                            t == "italic" || t == "oblique" -> put("font-style", "italic")
                            t == "bold" || t == "bolder" || (t.toIntOrNull() ?: 0) >= 100 -> put("font-weight", t)
                            SIZE.matches(t) -> put("font-size", t.substringBefore('/'))
                        }
                    }
                    if (tokens.any { "mono" in it || "courier" in it }) put("font-family", "monospace")
                }

                else -> put(name, value)
            }
        }
    }
}

private val SPACES = Regex("\\s+")
private val QUOTED = Regex("\"[^\"]*\"|'[^']*'")

private val ID_PART = Regex("#[\\w-]+")
private val CLASS_PART = Regex("\\.[\\w-]+|\\[[^\\]]*]|:(?!not\\b)[\\w-]+")

private val SIMPLE_PARTS = Regex("\\[[^\\]]*]|#[\\w-]+|\\.[\\w-]+|:[\\w-]+(?:\\([^)]*\\))?")
private val TAG_PART = Regex("(?<![\\w-])[a-zA-Z][\\w-]*")
