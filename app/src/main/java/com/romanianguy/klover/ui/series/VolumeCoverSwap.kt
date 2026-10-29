package com.romanianguy.klover.ui.series

import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.lookup.VolumeCovers
import com.romanianguy.klover.data.model.SeriesDto
import com.romanianguy.klover.data.prefs.MangaDexCovers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

// Which volumes show the MangaDex cover instead of their own, and which cover that is
internal class VolumeCoverSwap(
    private val volumeCovers: VolumeCovers,
    private val covers: CoverBitmaps,
) {
    private val pageVerdicts = HashMap<Int, Boolean>()

    // a long series has a hundred covers to check; cap the requests to the server
    private val pageChecks = Semaphore(6)

    // volume id -> MangaDex cover URL. Only whole volume numbers can be matched on MangaDex
    suspend fun overrides(series: SeriesDto, volumes: List<Pair<Int, Float>>, level: MangaDexCovers): Map<Int, String> {
        val numbered = volumes.mapNotNull { (id, number) ->
            number.takeIf { it >= 1f && it == it.toInt().toFloat() }?.let { id to it.toInt() }
        }
        if (numbered.isEmpty()) return emptyMap()
        val titles = listOfNotNull(series.name, series.originalName, series.localizedName)
        val remote = volumeCovers.forSeries(titles, network = true) ?: return emptyMap()
        val swapped = coroutineScope {
            numbered.filter { (_, number) -> number in remote }.map { (id, number) ->
                async {
                    val swap = level == MangaDexCovers.Always || pageChecks.withPermit { isPage(id) }
                    if (swap) id to remote.getValue(number) else null
                }
            }.awaitAll()
        }
        return swapped.filterNotNull().toMap()
    }

    // a cover that cannot be loaded counts as a page: there is nothing of the volume's own to keep
    private suspend fun isPage(volumeId: Int): Boolean {
        pageVerdicts[volumeId]?.let { return it }
        val verdict = covers.volumeIsBlackAndWhitePage(volumeId) ?: return true
        pageVerdicts[volumeId] = verdict
        return verdict
    }
}
