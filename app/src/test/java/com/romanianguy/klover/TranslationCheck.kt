package com.romanianguy.klover

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

// What a translation of the app's text must keep from the English original, so a translator's slip shows up in the unit tests and
// not as a crash or a wrong sentence on someone's phone
internal object TranslationCheck {
    // a string is its text; a plural is its text for each quantity the language uses
    class Entry(val plural: Boolean, val texts: Map<String, String>)

    // the quantities a language uses in its plurals (CLDR). A language that is not listed needs at least "other"
    private val QUANTITIES = mapOf(
        "en" to setOf("one", "other"),
        "ro" to setOf("one", "few", "other"),
        "de" to setOf("one", "other"), "es" to setOf("one", "many", "other"), "it" to setOf("one", "many", "other"),
        "fr" to setOf("one", "many", "other"), "pt" to setOf("one", "many", "other"),
        "nl" to setOf("one", "other"), "sv" to setOf("one", "other"), "da" to setOf("one", "other"),
        "nb" to setOf("one", "other"), "hu" to setOf("one", "other"), "tr" to setOf("one", "other"),
        "ru" to setOf("one", "few", "many", "other"), "uk" to setOf("one", "few", "many", "other"),
        "pl" to setOf("one", "few", "many", "other"), "cs" to setOf("one", "few", "many", "other"),
        "ar" to setOf("zero", "one", "two", "few", "many", "other"),
        "ja" to setOf("other"), "ko" to setOf("other"), "zh" to setOf("other"),
    )

    fun quantitiesOf(language: String): Set<String> = QUANTITIES[language] ?: setOf("other")

    // the strings and plurals of one resource file, without the ones marked translatable="false"
    fun parse(xml: String): Map<String, Entry> {
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val root = builder.parse(xml.byteInputStream()).documentElement
        val found = LinkedHashMap<String, Entry>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i) as? Element ?: continue
            if (node.getAttribute("translatable") == "false") continue
            when (node.tagName) {
                "string" -> found[node.getAttribute("name")] = Entry(false, mapOf("" to textOf(node)))
                "plurals" -> {
                    val items = LinkedHashMap<String, String>()
                    val list = node.getElementsByTagName("item")
                    for (j in 0 until list.length) {
                        val item = list.item(j) as Element
                        items[item.getAttribute("quantity")] = textOf(item)
                    }
                    found[node.getAttribute("name")] = Entry(true, items)
                }
            }
        }
        return found
    }

    private fun textOf(node: Node): String = node.textContent.trim()

    // the placeholders of a text as a sorted list, with the position they take (%1$s and %s at the first place are the same)
    fun placeholders(text: String): List<String> {
        var next = 1
        return Regex("%(?:(\\d+)\\$)?([-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z])").findAll(text.replace("%%", ""))
            .map { m -> "${m.groupValues[1].ifEmpty { (next++).toString() }}\$${m.groupValues[2].takeLast(1)}" }
            .sorted().toList()
    }

    // every file of one folder, merged
    fun load(dir: File): Map<String, Entry> {
        val all = LinkedHashMap<String, Entry>()
        dir.listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }?.sortedBy { it.name }?.forEach {
            all += parse(it.readText())
        }
        return all
    }

    // what is wrong with [translated] compared with [original], for a language that has [language]'s plural quantities
    fun problems(original: Map<String, Entry>, translated: Map<String, Entry>, language: String): List<String> {
        val found = ArrayList<String>()
        for ((name, entry) in translated) {
            val source = original[name]
            if (source == null) {
                found += "$name: is not in the English text (a typo, or a string that was removed)"
                continue
            }
            if (source.plural != entry.plural) {
                found += "$name: is a ${if (source.plural) "plural" else "string"} in English"
                continue
            }
            // still the English text, as copied to start a language: not translated yet, so nothing to hold it to
            if (entry.texts == source.texts) continue
            val expected = source.texts.values.map(::placeholders).maxByOrNull { it.size }.orEmpty()
            for ((quantity, text) in entry.texts) {
                val got = placeholders(text)
                // a plural item may leave out the number when it says "one", the rest must have what English has
                val allowed = quantity == "one" && entry.plural
                if (got != expected && !(allowed && expected.containsAll(got))) {
                    found += "$name${if (entry.plural) " ($quantity)" else ""}: placeholders ${got} do not match English ${expected}"
                }
            }
            if (entry.plural) {
                val missing = quantitiesOf(language) - entry.texts.keys
                if (missing.isNotEmpty()) found += "$name: needs the quantities $missing for this language"
            }
        }
        return found
    }
}
