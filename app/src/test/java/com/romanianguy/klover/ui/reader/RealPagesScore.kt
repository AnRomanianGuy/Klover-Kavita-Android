package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Rect
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min

// Scores the finder on real pages that were marked by hand. KLOVER_REAL_PAGES is a folder with the page pictures and a
// labels.txt: one line per page, "<start of the file name>: x0,y0,x1,y1; ..." in reading order (shares of the page), or
// "whole" (the page is left alone) or "skip". Without the folder nothing runs; the pages and the marks never go in the
// repository
class RealPagesScore {
    private val folder = System.getenv("KLOVER_REAL_PAGES")?.let(::File)?.takeIf { File(it, "labels.txt").isFile }
    private val rtl = System.getenv("KLOVER_REAL_RTL") != "0"

    private class Label(val panels: List<Rect>?, val skip: Boolean)

    private fun labels(file: File): Map<String, Label> = file.readLines()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .associate { line ->
            val name = line.substringBefore(':').trim()
            val rest = line.substringAfter(':').trim()
            name to when (rest) {
                "whole" -> Label(emptyList(), false)
                "skip" -> Label(null, true)
                else -> Label(
                    rest.split(';').map { part ->
                        val v = part.trim().split(',').map { it.trim().toFloat() }
                        Rect(v[0], v[1], v[2], v[3])
                    },
                    false,
                )
            }
        }

    @Test
    fun scoreThePanelsFound() {
        assumeTrue("KLOVER_REAL_PAGES has no labels.txt", folder != null)
        val marked = labels(File(folder, "labels.txt"))
        var pages = 0
        var exact = 0
        var truePanels = 0
        var matched = 0
        var extras = 0
        var wholeRight = 0
        var wholeTotal = 0
        for ((name, label) in marked.toSortedMap()) {
            if (label.skip) continue
            val file = folder!!.listFiles { f -> f.name.startsWith(name) && f.extension.lowercase() in setOf("jpg", "jpeg", "png") }
                ?.firstOrNull() ?: continue
            val image = ImageIO.read(file) ?: continue
            val (luma, w, h) = RealGrid.of(image)
            val found = detectPanels(luma, w, h, rtl) ?: emptyList()
            val truth = label.panels!!
            pages++
            if (truth.isEmpty()) {
                wholeTotal++
                if (found.isEmpty()) wholeRight++
                extras += found.size
                println("%s whole      found %d %s".format(name, found.size, if (found.isEmpty()) "ok" else "WRONG"))
                continue
            }
            // each true panel is found when a box covers it well; a box that covers no true panel is an extra
            val used = BooleanArray(found.size)
            var hit = 0
            for (t in truth) {
                val best = found.indices.filter { !used[it] }.maxByOrNull { overlap(found[it], t) }
                if (best != null && overlap(found[best], t) >= MATCH) {
                    used[best] = true
                    hit++
                }
            }
            val extra = used.count { !it }
            val inOrder = hit == truth.size && found.size == truth.size && truth.indices.all { overlap(found[it], truth[it]) >= MATCH }
            truePanels += truth.size
            matched += hit
            extras += extra
            if (inOrder) exact++
            println("%s truth %d found %d matched %d extra %d %s".format(name, truth.size, found.size, hit, extra, if (inOrder) "EXACT" else ""))
        }
        println("pages %d | panels found %d/%d | extra boxes %d | exact pages %d | left whole right %d/%d".format(pages, matched, truePanels, extras, exact, wholeRight, wholeTotal))
    }

    private fun overlap(a: Rect, b: Rect): Float {
        val w = min(a.right, b.right) - max(a.left, b.left)
        val h = min(a.bottom, b.bottom) - max(a.top, b.top)
        if (w <= 0f || h <= 0f) return 0f
        val inter = w * h
        return inter / (a.width * a.height + b.width * b.height - inter)
    }

    private companion object {
        // hand-marked boxes are several percent off
        const val MATCH = 0.45f
    }
}
