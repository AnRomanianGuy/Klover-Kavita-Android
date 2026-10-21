package com.romanianguy.klover.data.events

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// [group] is what a profile's choice belongs to: Christmas and Christmas with New Year are one season
enum class SeasonalEvent(val key: String, val group: String = key) {
    Halloween("halloween"),
    StPatricks("st-patricks"),
    Christmas("christmas"),
    ChristmasNewYear("christmas-newyear", group = "christmas"),
}

// [year] is the year its season starts in
data class ActiveEvent(val event: SeasonalEvent, val year: Int, val peak: LocalDate) {
    val id: String get() = "${event.group}-$year"

    fun daysToPeak(today: LocalDate): Long = ChronoUnit.DAYS.between(today, peak)
}

object SeasonalEvents {
    // Christmas starts two weeks before its day, Halloween and St. Patrick's Day a week before; all stay a week after
    const val LEAD_DAYS = 14L
    const val SHORT_LEAD_DAYS = 7L
    const val TAIL_DAYS = 7L

    fun lead(event: SeasonalEvent): Long = when (event) {
        SeasonalEvent.Halloween, SeasonalEvent.StPatricks -> SHORT_LEAD_DAYS
        else -> LEAD_DAYS
    }

    // Christmas and New Year share one stretch: Christmas until Dec 25, then both until a week after New Year's Day
    fun peak(event: SeasonalEvent, year: Int): LocalDate = when (event) {
        SeasonalEvent.Halloween -> LocalDate.of(year, 10, 31)
        SeasonalEvent.StPatricks -> LocalDate.of(year, 3, 17)
        SeasonalEvent.Christmas -> LocalDate.of(year, 12, 25)
        SeasonalEvent.ChristmasNewYear -> LocalDate.of(year + 1, 1, 1)
    }

    fun start(event: SeasonalEvent, year: Int): LocalDate = when (event) {
        SeasonalEvent.ChristmasNewYear -> peak(SeasonalEvent.Christmas, year).plusDays(1)
        else -> peak(event, year).minusDays(lead(event))
    }

    fun end(event: SeasonalEvent, year: Int): LocalDate = when (event) {
        SeasonalEvent.Christmas -> peak(event, year)
        else -> peak(event, year).plusDays(TAIL_DAYS)
    }

    fun active(today: LocalDate): ActiveEvent? {
        // a window can run into the next year, so last year's and next year's days are looked at too
        for (year in today.year - 1..today.year + 1) {
            for (event in SeasonalEvent.entries) {
                if (!today.isBefore(start(event, year)) && !today.isAfter(end(event, year))) {
                    return ActiveEvent(event, year, peak(event, year))
                }
            }
        }
        return null
    }
}
