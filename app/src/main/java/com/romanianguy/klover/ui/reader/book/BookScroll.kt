package com.romanianguy.klover.ui.reader.book

import org.jsoup.nodes.Element
import java.util.IdentityHashMap

// Where a reader is inside a section, in the form Kavita keeps it (bookScrollId). Kavita's web reader writes the path of the
// element at the top of the screen as XPath in lower case, counted from the book's own body: //body/div[2]/p[5], or
// id("note1")/p[2] when the element or one above it has an id. Klover keeps that path for the element each block of text came
// from, so a screen's place can be sent, and one that was sent can be found again.

private val INLINE = setOf(
    "span", "a", "i", "b", "em", "strong", "small", "sup", "sub", "u", "s", "code", "abbr", "cite", "q", "mark", "font", "ruby", "rt",
    "rb", "rp", "bdi", "bdo", "big", "tt", "kbd", "samp", "var", "del", "ins", "dfn", "time", "label", "wbr",
)

// the paths of the elements of one page; the position among same-named siblings is worked out once per parent
internal class PathMaker {
    private val positions = IdentityHashMap<Element, Int>()

    // the path of the block the text of el belongs to
    fun blockOf(el: Element): String {
        var block = el
        while (block.normalName() in INLINE) block = block.parent() ?: break
        return of(block)
    }

    fun of(el: Element): String {
        val steps = ArrayList<String>()
        var at: Element? = el
        while (at != null) {
            val id = at.id()
            if (id.isNotEmpty() && '"' !in id) {
                steps += "id(\"$id\")"
                return steps.asReversed().joinToString("/")
            }
            // Kavita sends the book's body as div.body, and its web reader counts from inside it
            if (at.normalName() == "body" || at.parent() == null || wrapsBook(at)) break
            steps += at.normalName() + "[" + position(at) + "]"
            at = at.parent()
        }
        return "//body" + steps.asReversed().joinToString("") { "/$it" }
    }

    private fun wrapsBook(el: Element) = el.normalName() == "div" && el.hasClass("body") && el.parent()?.normalName() == "body"

    private fun position(el: Element): Int {
        positions[el]?.let { return it }
        val seen = HashMap<String, Int>()
        for (sibling in el.parent()?.children().orEmpty()) {
            val n = (seen[sibling.normalName()] ?: 0) + 1
            seen[sibling.normalName()] = n
            positions[sibling] = n
        }
        return positions[el] ?: 1
    }
}

// the path of the block of text that holds a place in the section's text; null when no block has a path
internal fun scrollIdAt(model: BookModel, speech: Int): String? {
    var found: String? = null
    for (b in model.blocks) {
        if (b !is TextBlock || b.path == null) continue
        if (b.speechStart > speech && found != null) break
        found = b.path
    }
    return found
}

private val ID_HEAD = Regex("^(?://\\*\\[@id=\"([^\"]*)\"]|id\\(\"([^\"]*)\"\\))")

// the steps of a path, with an id made the same whichever way it was written
internal fun stepsOf(path: String): List<String> {
    var rest = path.trim()
    val head = ID_HEAD.find(rest)
    val steps = ArrayList<String>()
    if (head != null) {
        steps += "#" + (head.groups[1]?.value ?: head.groups[2]?.value.orEmpty())
        rest = rest.substring(head.range.last + 1)
    }
    for (s in rest.split('/')) if (s.isNotEmpty()) steps += s.uppercase()
    return steps
}

private fun commonEnd(a: List<String>, b: List<String>): Int {
    var n = 0
    while (n < a.size && n < b.size && a[a.size - 1 - n] == b[b.size - 1 - n]) n++
    return n
}

// The place in the section's text a path points at, or null when nothing fits. The web reader's page has other elements round
// the book's own, so only the end of a path has to agree; a path to something inside a block counts as the block
internal fun speechOfScrollId(model: BookModel, path: String): Int? {
    val wanted = stepsOf(path)
    if (wanted.isEmpty()) return null
    var best: Int? = null
    var bestScore = 0
    for (b in model.blocks) {
        if (b !is TextBlock || b.path == null) continue
        val have = stepsOf(b.path)
        for (drop in 0..MAX_DROP) {
            val target = wanted.dropLast(drop)
            if (target.isEmpty()) break
            for (cut in have.size downTo 1) {
                val k = commonEnd(target, have.subList(0, cut))
                val enough = k >= 2 || (k == target.size && target[0].startsWith("#"))
                if (!enough) continue
                val score = k * 100 - drop * 10 + if (cut == have.size) 1 else 0
                if (score > bestScore) {
                    bestScore = score
                    best = b.speechStart
                }
            }
        }
    }
    return best
}

private const val MAX_DROP = 2
