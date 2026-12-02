package com.romanianguy.klover.data.servers

import java.text.Normalizer

// one card in a merged library: the same series on one or more servers. Each entry is one server's copy and gets a badge
data class MergedSeries(val title: String, val entries: List<SourceSeries>) {
    // the copy to open: the one read furthest (by the share of it read, as page counts differ); on a tie, `prefer` (the
    // profile that is signed in, so nothing has to be switched), then the one merged first
    fun primaryFor(prefer: String? = null): SourceSeries =
        entries.withIndex().maxWith(
            compareBy<IndexedValue<SourceSeries>>({ it.value.share() }, { it.value.ref.profileKey == prefer }, { -it.index }),
        ).value

    val primary: SourceSeries get() = primaryFor()

    val onSeveralServers: Boolean get() = entries.size > 1
}

private fun SourceSeries.share(): Float = if (pages > 0) (pagesRead.toFloat() / pages).coerceIn(0f, 1f) else 0f

// the same series on two servers when the names match once case, accents, spacing and punctuation are ignored
internal fun titleKey(title: String): String =
    Normalizer.normalize(title, Normalizer.Form.NFD)
        .filter { it.isLetterOrDigit() }
        .lowercase()

// `listings` are the series each profile gave, in the order the profiles were merged. A series joins another's card only
// when it comes from a different profile, so two series with one name on the same server stay two cards
fun mergeListings(listings: List<List<SourceSeries>>): List<MergedSeries> {
    val cards = ArrayList<MutableList<SourceSeries>>()
    val byTitle = HashMap<String, MutableList<MutableList<SourceSeries>>>()
    for (listing in listings) {
        for (series in listing) {
            val key = titleKey(series.title)
            val open = if (key.isEmpty()) null else byTitle[key]?.firstOrNull { card ->
                card.none { it.ref.profileKey == series.ref.profileKey }
            }
            if (open != null) {
                open += series
            } else {
                val card = mutableListOf(series)
                cards += card
                if (key.isNotEmpty()) byTitle.getOrPut(key) { ArrayList() } += card
            }
        }
    }
    return cards
        .map { MergedSeries(it.first().title, it.toList()) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.entries.first().sortTitle })
}
