package com.romanianguy.klover.data.garden

import com.romanianguy.klover.data.history.HistoryEntry
import com.romanianguy.klover.data.stats.ACTIVE_DAY_SECONDS
import com.romanianguy.klover.data.stats.DayStat
import com.romanianguy.klover.data.stats.longestRun
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId

data class SeriesShare(val name: String, val chapters: Int)

data class YearRecap(
    val year: Int,
    val seconds: Long,
    val activeDays: Int,
    val pages: Int,
    val chapters: Int,
    val longestStreak: Int,
    val bestDaySeconds: Long,
    val busiestMonth: Month?,
    val topSeries: List<SeriesShare>,
    val clovers: Int,
    val fourLeaf: Int,
    val fiveLeaf: Int,
) {
    val hasData: Boolean get() = seconds > 0 || pages > 0 || chapters > 0
}

private const val TOP_SERIES = 3

// this year, or the one just finished while January lasts and it has something to show
fun recapYear(days: Map<String, DayStat>, today: LocalDate): Int {
    val last = today.year - 1
    return if (today.month == Month.JANUARY && days.keys.any { it.startsWith("$last-") }) last else today.year
}

fun yearRecapOf(
    days: Map<String, DayStat>,
    history: List<HistoryEntry>,
    year: Int,
    zone: ZoneId = ZoneId.systemDefault(),
): YearRecap {
    val inYear = days.mapNotNull { (key, stat) ->
        runCatching { LocalDate.parse(key) }.getOrNull()?.takeIf { it.year == year }?.let { it to stat }
    }.toMap()
    val active = inYear.filterValues { it.seconds >= ACTIVE_DAY_SECONDS }.keys
    val monthSeconds = inYear.entries.groupBy({ it.key.month }, { it.value.seconds }).mapValues { it.value.sum() }

    // the clovers come in the order of the counted chapters, so they pair up with them
    val counted = history.counted().sortedBy { it.at }
    val leaves = cloverLeaves(history)
    val read = counted.zip(leaves).filter { (entry, _) -> Instant.ofEpochMilli(entry.at).atZone(zone).year == year }

    val top = read.map { it.first }
        .filter { it.seriesName.isNotBlank() }
        .groupingBy { it.seriesName }.eachCount()
        .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(TOP_SERIES)
        .map { SeriesShare(it.key, it.value) }

    return YearRecap(
        year = year,
        seconds = inYear.values.sumOf { it.seconds },
        activeDays = active.size,
        pages = inYear.values.sumOf { it.pages },
        chapters = maxOf(inYear.values.sumOf { it.chapters }, read.size),
        longestStreak = longestRun(active),
        bestDaySeconds = inYear.values.maxOfOrNull { it.seconds } ?: 0L,
        busiestMonth = monthSeconds.filterValues { it > 0 }.maxByOrNull { it.value }?.key,
        topSeries = top,
        clovers = read.size,
        fourLeaf = read.count { it.second == 4 },
        fiveLeaf = read.count { it.second == 5 },
    )
}
