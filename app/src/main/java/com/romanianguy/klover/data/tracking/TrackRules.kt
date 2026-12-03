package com.romanianguy.klover.data.tracking

import com.romanianguy.klover.data.lookup.normalizeTitle
import kotlin.math.floor

// where in a series a chapter just finished sits: its volume and chapter number, null when it has none
data class ReadPoint(val volume: Int? = null, val chapter: Int? = null) {
    val usable: Boolean get() = volume != null || chapter != null

    // two chapters finished before anything was sent become one update, the furthest of each
    fun furthest(other: ReadPoint) = ReadPoint(maxOfNullable(volume, other.volume), maxOfNullable(chapter, other.chapter))
}

private fun maxOfNullable(a: Int?, b: Int?): Int? = if (a == null) b else if (b == null) a else maxOf(a, b)

// Kavita's numbers come as text and say "no number" with 0 or -100000. 10.5 counts as 10: AniList counts whole chapters
fun readPoint(volumeNumber: String?, chapterNumber: String?): ReadPoint {
    fun whole(text: String?): Int? = text?.trim()?.toFloatOrNull()?.takeIf { it >= 1f }?.let { floor(it).toInt() }
    return ReadPoint(whole(volumeNumber), whole(chapterNumber))
}

// What to write after a chapter was finished, or null when AniList already has this or more. Progress only moves forward.
// A series counted in chapters moves the chapter count; one that only has volumes moves the volume count (a chapter inside
// volume 3 does not finish volume 3). Reading makes a series "Reading" again unless it is being re-read, and passing the
// last chapter or volume of a finished series completes it
fun changeFor(entry: TrackEntry?, media: TrackMedia, point: ReadPoint, today: FuzzyDate): EntryChange? {
    val chapter = point.chapter?.takeIf { it > (entry?.progress ?: 0) }
    val volume = if (point.chapter == null) point.volume?.takeIf { it > (entry?.progressVolumes ?: 0) } else null
    if (chapter == null && volume == null) return null
    val chapters = chapter ?: entry?.progress ?: 0
    val volumes = volume ?: entry?.progressVolumes ?: 0
    val finished = (chapter != null && media.chapters != null && chapters >= media.chapters) ||
        (volume != null && media.volumes != null && volumes >= media.volumes)
    val status = when {
        finished -> TrackStatus.Completed
        entry?.status == TrackStatus.Reading || entry?.status == TrackStatus.Repeating -> null
        else -> TrackStatus.Reading
    }?.takeIf { it != entry?.status }
    return EntryChange(
        status = status,
        progress = chapter,
        progressVolumes = volume,
        startedAt = today.takeIf { entry == null || entry.status == TrackStatus.Planning },
        completedAt = today.takeIf { status == TrackStatus.Completed },
    )
}

// the one series on AniList that has the same title as the Kavita series, ignoring case and punctuation. Two or none is null:
// a wrong series on someone's list is worse than a series they link by hand
fun exactMatch(titles: List<String>, found: List<TrackMedia>): TrackMedia? {
    val wanted = titles.map(::normalizeTitle).filter { it.isNotEmpty() }.toSet()
    if (wanted.isEmpty()) return null
    return found.filter { media -> media.names.any { normalizeTitle(it) in wanted } }.distinctBy { it.id }.singleOrNull()
}
