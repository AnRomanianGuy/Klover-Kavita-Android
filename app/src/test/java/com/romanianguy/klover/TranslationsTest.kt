package com.romanianguy.klover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TranslationsTest {
    private val res = File("src/main/res")

    // every language folder that has been added (values-ro, values-de, ...) is held to the English text
    @Test
    fun everyTranslationKeepsWhatTheEnglishTextHas() {
        val original = TranslationCheck.load(File(res, "values"))
        assertTrue("the English text was not found", original.isNotEmpty())
        val languages = res.listFiles { f -> f.isDirectory && Regex("values-[a-z]{2,3}(-r[A-Z]{2})?").matches(f.name) }.orEmpty()
        for (dir in languages.sortedBy { it.name }) {
            val language = dir.name.removePrefix("values-").substringBefore("-r")
            val problems = TranslationCheck.problems(original, TranslationCheck.load(dir), language)
            assertTrue("${dir.name} has problems:\n" + problems.joinToString("\n"), problems.isEmpty())
        }
    }

    @Test
    fun theEnglishTextHasNoPositionlessPlaceholderPairs() {
        // two plain %s in one text cannot be put in another order by a translator
        for ((name, entry) in TranslationCheck.load(File(res, "values"))) {
            for (text in entry.texts.values) {
                val plain = Regex("%(?!\\d+\\$)[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]").findAll(text.replace("%%", "")).count()
                assertTrue("$name has $plain placeholders without a position (use %1\$s, %2\$s)", plain <= 1)
            }
        }
    }

    @Test
    fun placeholdersAreComparedByPosition() {
        assertEquals(listOf("1\$s"), TranslationCheck.placeholders("%s"))
        assertEquals(listOf("1\$s"), TranslationCheck.placeholders("%1\$s"))
        assertEquals(listOf("1\$s", "2\$d"), TranslationCheck.placeholders("%2\$d of %1\$s"))
        assertEquals(emptyList<String>(), TranslationCheck.placeholders("100%% sure"))
    }

    private fun entries(xml: String) = TranslationCheck.parse("<resources>$xml</resources>")

    @Test
    fun aTranslationThatLosesAPlaceholderIsReported() {
        val en = entries("<string name=\"a\">%1\$s of %2\$d</string>")
        val ro = entries("<string name=\"a\">%1\$s din</string>")
        assertEquals(1, TranslationCheck.problems(en, ro, "ro").size)
    }

    @Test
    fun aTranslationInAnotherWordOrderIsFine() {
        val en = entries("<string name=\"a\">%1\$s of %2\$d</string>")
        val ro = entries("<string name=\"a\">%2\$d din %1\$s</string>")
        assertTrue(TranslationCheck.problems(en, ro, "ro").isEmpty())
    }

    @Test
    fun aStringThatIsNotInEnglishIsReported() {
        val en = entries("<string name=\"a\">A</string>")
        val ro = entries("<string name=\"b\">B</string>")
        assertEquals(1, TranslationCheck.problems(en, ro, "ro").size)
    }

    @Test
    fun romanianPluralsNeedTheFewForm() {
        val en = entries("<plurals name=\"p\"><item quantity=\"one\">%d chapter</item><item quantity=\"other\">%d chapters</item></plurals>")
        val two = entries("<plurals name=\"p\"><item quantity=\"one\">%d capitol</item><item quantity=\"other\">%d de capitole</item></plurals>")
        val three = entries(
            "<plurals name=\"p\"><item quantity=\"one\">%d capitol</item><item quantity=\"few\">%d capitole</item>" +
                "<item quantity=\"other\">%d de capitole</item></plurals>",
        )
        assertEquals(1, TranslationCheck.problems(en, two, "ro").size)
        assertTrue(TranslationCheck.problems(en, three, "ro").isEmpty())
        // English itself needs only one and other
        assertTrue(TranslationCheck.problems(en, en, "en").isEmpty())
    }

    @Test
    fun aPluralThatIsStillTheEnglishCopyIsNotHeldToTheLanguagesForms() {
        val en = entries("<plurals name=\"p\"><item quantity=\"one\">%d chapter</item><item quantity=\"other\">%d chapters</item></plurals>")
        assertTrue(TranslationCheck.problems(en, en, "ro").isEmpty())
        // once it is started it is
        val started = entries("<plurals name=\"p\"><item quantity=\"one\">%d capitol</item><item quantity=\"other\">%d chapters</item></plurals>")
        assertEquals(1, TranslationCheck.problems(en, started, "ro").size)
    }

    @Test
    fun aPluralMayLeaveTheNumberOutOfItsOneForm() {
        val en = entries("<plurals name=\"p\"><item quantity=\"one\">%d chapter</item><item quantity=\"other\">%d chapters</item></plurals>")
        val ro = entries(
            "<plurals name=\"p\"><item quantity=\"one\">un capitol</item><item quantity=\"few\">%d capitole</item>" +
                "<item quantity=\"other\">%d de capitole</item></plurals>",
        )
        assertTrue(TranslationCheck.problems(en, ro, "ro").isEmpty())
    }

    @Test
    fun stringsThatAreNotTranslatableAreLeftOut() {
        val found = entries("<string name=\"a\" translatable=\"false\">Klover</string><string name=\"b\">B</string>")
        assertEquals(setOf("b"), found.keys)
    }
}
