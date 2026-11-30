package com.romanianguy.klover.ui.reader

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min

// A look at what panels are found on real pages, for developing the finder. Point KLOVER_REAL_PAGES at a folder of page
// pictures (kept outside the repository) and each page is written to its out/ folder with the panels drawn on it, numbered
// in reading order. KLOVER_REAL_RTL=0 reads left to right. Without the folder nothing runs
class RealPagesProbe {
    private val folder = System.getenv("KLOVER_REAL_PAGES")?.let(::File)?.takeIf { it.isDirectory }
    private val rtl = System.getenv("KLOVER_REAL_RTL") != "0"
    private val onlyMarked = System.getenv("KLOVER_REAL_MARKED_ONLY") == "1"

    // the hand-marked panels of labels.txt, drawn in green beside what was found
    private val truths: Map<String, List<androidx.compose.ui.geometry.Rect>> = File(folder ?: File("."), "labels.txt")
        .takeIf { it.isFile }?.readLines().orEmpty()
        .filter { it.isNotBlank() && !it.startsWith("#") && !it.endsWith(": whole") && !it.endsWith(": skip") }
        .associate { line ->
            line.substringBefore(':').trim() to line.substringAfter(':').split(';').map { part ->
                val v = part.trim().split(',').map { it.trim().toFloat() }
                androidx.compose.ui.geometry.Rect(v[0], v[1], v[2], v[3])
            }
        }

    @Test
    fun drawThePanelsFound() {
        assumeTrue("KLOVER_REAL_PAGES is not set", folder != null)
        val out = File(folder, "out").apply { mkdirs() }
        val pages = folder!!.listFiles { f -> f.extension.lowercase() in setOf("jpg", "jpeg", "png") }!!.sortedBy { it.name }
        for ((index, file) in pages.withIndex()) {
            val image = ImageIO.read(file) ?: continue
            val (luma, w, h) = RealGrid.of(image)
            panelTrace = { println("      $it") }
            val started = System.nanoTime()
            val found = detectPanels(luma, w, h, rtl)
            val ms = (System.nanoTime() - started) / 1e6
            println("%2d %s %dx%d -> %s (%.0f ms)".format(index + 1, file.name.take(8), image.width, image.height, found?.size ?: "whole page", ms))
            panelTrace = null
            val truth = truths[file.name.take(8)]
            if (truth == null && onlyMarked) continue
            ImageIO.write(draw(image, found, truth), "png", File(out, "%02d-%s.png".format(index + 1, file.name.take(8))))
        }
    }

    private fun draw(
        image: BufferedImage,
        panels: List<androidx.compose.ui.geometry.Rect>?,
        truth: List<androidx.compose.ui.geometry.Rect>? = null,
    ): BufferedImage {
        val out = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        g.drawImage(image, 0, 0, null)
        g.stroke = BasicStroke(max(2f, image.width / 400f))
        g.color = Color(0, 190, 80)
        for (p in truth.orEmpty()) {
            g.drawRect((p.left * image.width).toInt(), (p.top * image.height).toInt(), (p.width * image.width).toInt(), (p.height * image.height).toInt())
        }
        g.stroke = BasicStroke(max(3f, image.width / 250f))
        g.font = Font("SansSerif", Font.BOLD, max(24, image.width / 18))
        for ((i, p) in (panels ?: emptyList()).withIndex()) {
            val x = (p.left * image.width).toInt()
            val y = (p.top * image.height).toInt()
            g.color = Color(255, 45, 85)
            g.drawRect(x, y, (p.width * image.width).toInt(), (p.height * image.height).toInt())
            g.fillRect(x, y, g.font.size + 14, g.font.size + 8)
            g.color = Color.WHITE
            g.drawString((i + 1).toString(), x + 6, y + g.font.size)
        }
        g.dispose()
        return out
    }
}

// the page as the app reads it: the long side scaled to 640 and turned to tones
internal object RealGrid {
    fun of(image: BufferedImage): Triple<FloatArray, Int, Int> {
        val scale = min(1f, 640f / max(image.width, image.height))
        val w = max(1, (image.width * scale).toInt())
        val h = max(1, (image.height * scale).toInt())
        val small = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = small.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image.getScaledInstance(w, h, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null)
        g.dispose()
        val luma = FloatArray(w * h) { i ->
            val c = small.getRGB(i % w, i / w)
            (0.299f * ((c shr 16) and 0xFF) + 0.587f * ((c shr 8) and 0xFF) + 0.114f * (c and 0xFF)) / 255f
        }
        return Triple(luma, w, h)
    }
}
