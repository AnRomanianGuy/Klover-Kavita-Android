package com.romanianguy.klover.data.events

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// [group] is what a profile's choice belongs to: Christmas and Christmas with the New Year are one season, so a profile
// that took the Christmas border keeps it when the New Year joins in
enum class SeasonalEvent(val key: String, val group: String = key) {
    Halloween("halloween"),
    StPatricks("st-patricks"),
    Christmas("christmas"),
    ChristmasNewYear("christmas-newyear", group = "christmas"),
}

// an event that is on now; [year] is the year its season starts in, so the same event a year later is a new one
data class ActiveEvent(val event: SeasonalEvent, val year: Int, val peak: LocalDate) {
    val id: String get() = "${event.group}-$year"

    fun daysToPeak(today: LocalDate): Long = ChronoUnit.DAYS.between(today, peak)
}

object SeasonalEvents {
    // Christmas starts two weeks before its day, Halloween and St. Patrick's Day a week before it; every event stays for a
    // week after its day
    const val LEAD_DAYS = 14L
    const val SHORT_LEAD_DAYS = 7L
    const val TAIL_DAYS = 7L

    fun lead(event: SeasonalEvent): Long = when (event) {
        SeasonalEvent.Halloween, SeasonalEvent.StPatricks -> SHORT_LEAD_DAYS
        else -> LEAD_DAYS
    }

    // Christmas and the New Year are too close for two windows of their own, so they share one stretch of three parts:
    // Christmas for the two weeks before the day, then Christmas with the New Year from the day after Christmas, until
    // a week after New Year's Day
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
