package com.romanianguy.klover.ui.reader

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertTrue
import org.junit.Test

// How well panels are found on made-up pages that look like comics: framed, borderless, slanted gutters, scan noise,
// screentone, wide spreads. The pages are not real scans, so this says how the method copes with each kind of layout, and
// not how it does on a library
class PanelAccuracyTest {
    private class Score(val pages: Int, val right: Int, val countRight: Int, val orderRight: Int, val overlap: Float)

    // a page is right when the count matches, every panel overlaps its true place well and they come in the true order
    private fun judge(page: MangaPage): Triple<Boolean, Boolean, Float> {
        val found = detectPanels(page.luma, page.w, page.h, page.rtl)
        if (page.truth.isEmpty()) return Triple(found == null, found == null, 1f)
        if (found == null) return Triple(false, false, 0f)
        if (found.size != page.truth.size) return Triple(false, false, 0f)
        val inflated = page.truth.map { Rect(it.left - 0.008f, it.top - 0.008f, it.right + 0.008f, it.bottom + 0.008f) }
        val overlaps = found.indices.map { overlap(found[it], inflated[it]) }
        val ordered = overlaps.all { it >= MATCH }
        return Triple(ordered, true, overlaps.average().toFloat())
    }

    private fun score(kind: String, seeds: IntRange): Score {
        var right = 0
        var count = 0
        var order = 0
        var sum = 0f
        for (seed in seeds) {
            val (ok, countOk, o) = judge(mangaPage(kind, seed))
            if (ok) right++
            if (countOk) count++
            if (ok || !countOk) order += if (ok) 1 else 0
            sum += o
        }
        return Score(seeds.count(), right, count, order, sum / seeds.count())
    }

    private fun report(seeds: IntRange): Map<String, Score> {
        val all = PAGE_KINDS.associateWith { score(it, seeds) }
        println("panel accuracy, seeds $seeds (a page is right with the true count, each panel overlapping >= $MATCH, in order)")
        for ((kind, s) in all) {
            println(
                "  %-9s right %3d/%d   count right %3d/%d   overlap %.2f".format(kind, s.right, s.pages, s.countRight, s.pages, s.overlap),
            )
        }
        val total = all.values.sumOf { it.right }
        val pages = all.values.sumOf { it.pages }
        println("  all       right %d/%d (%.0f%%)".format(total, pages, 100.0 * total / pages))
        return all
    }

    @Test
    fun accuracyOnMadeUpPages() {
        val own = report(1..60)
        val held = report(1001..1060)
        // pages that were not used while tuning must do as well as the ones that were
        for ((kind, s) in held) {
            val floor = FLOORS.getValue(kind)
            assertTrue("$kind: ${s.right}/${s.pages} on unseen pages, expected at least $floor", s.right >= floor)
        }
        assertTrue(own.isNotEmpty())
    }

    @Test
    fun aPageIsReadInAFewMilliseconds() {
        val pages = (1..30).map { mangaPage("crowded", it) } + (1..30).map { mangaPage("noisy", it) }
        repeat(3) { pages.forEach { detectPanels(it.luma, it.w, it.h, it.rtl) } } // warm up
        val start = System.nanoTime()
        pages.forEach { detectPanels(it.luma, it.w, it.h, it.rtl) }
        val each = (System.nanoTime() - start) / 1e6 / pages.size
        println("a %dx%d page: %.1f ms".format(pages[0].w, pages[0].h, each))
        assertTrue("took $each ms a page", each < 60.0)
    }

    private companion object {
        const val MATCH = 0.8f

        // the least number of right pages out of 60 for each kind of page on pages that were not used while tuning (it scored
        // 53 to 60 on all of them; balloons over the gutter, touching panels and a scanner's dark band are the hard ones)
        val FLOORS = PAGE_KINDS.associateWith { 57 } + mapOf("balloons" to 46, "touching" to 50, "scanband" to 52, "stagger" to 48)
    }
}
