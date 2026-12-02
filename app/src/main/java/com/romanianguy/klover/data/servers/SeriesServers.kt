package com.romanianguy.klover.data.servers

import kotlinx.coroutines.CancellationException

// the same series on another server: the one with this title there, when there is exactly one. What is found is kept, so
// reading a series and showing where it is do not both ask the server
class Twins(private val source: (String) -> MediaSource?) {
    private val found = HashMap<Pair<String, String>, String?>()

    suspend fun find(profileKey: String, title: String): String? {
        val there = source(profileKey) ?: return null
        val id = profileKey to titleKey(title)
        synchronized(found) { if (id in found) return found[id] }
        // two series with that name on the server cannot be told apart, so none is taken
        val twin = there.series(null, title, 1, SEARCH_SIZE).items
            .filter { titleKey(it.title) == id.second }
            .singleOrNull()?.ref?.id
        synchronized(found) { found[id] = twin }
        return twin
    }

    fun forget(profileKey: String) = synchronized(found) { found.keys.removeAll { it.first == profileKey } }

    private companion object {
        const val SEARCH_SIZE = 20
    }
}

// one server a series is on, for the badge on its page. `host` tells two servers of one kind apart
data class SeriesServer(val kind: ServerKind, val host: String)

// the servers a series is on when the signed-in profile is merged; empty when it is not, so nothing is badged then
class SeriesServers(
    private val activeKey: () -> String?,
    private val mergedWith: (String) -> List<String>,
    private val kindOf: (String) -> ServerKind?,
    private val hostOf: (String) -> String,
    private val twins: Twins,
) {
    suspend fun of(title: String): List<SeriesServer> {
        val here = activeKey() ?: return emptyList()
        if (mergedWith(here).isEmpty()) return emptyList()
        val servers = ArrayList<SeriesServer>()
        kindOf(here)?.let { servers += SeriesServer(it, hostOf(here)) }
        for (key in mergedWith(here)) {
            val kind = kindOf(key) ?: continue
            try {
                if (twins.find(key, title) != null) servers += SeriesServer(kind, hostOf(key))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // a server that cannot be asked is left off
            }
        }
        return servers
    }
}
