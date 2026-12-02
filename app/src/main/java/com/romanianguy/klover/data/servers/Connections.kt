package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.diagnostics.ProblemLog
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.data.network.buildKavitaApi
import com.romanianguy.klover.data.network.buildKavitaClient
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.repo.ReaderRepository
import java.util.concurrent.ConcurrentHashMap

// a MediaSource for any saved profile, so libraries of several servers can be read at the same time. The signed-in profile
// uses the app's own connection, so its login is renewed in one place only; every other one gets a connection of its own
class Connections(
    private val profiles: ProfileStore,
    private val problems: ProblemLog,
    private val signedIn: LibraryRepository,
    private val signedInReader: ReaderRepository,
    private val signedInUrls: ServerUrls,
) {
    private val others = ConcurrentHashMap<String, Pair<ProfileSession, MediaSource>>()

    // null when the profile is gone or its kind of server is not built yet
    fun source(key: String): MediaSource? {
        val profile = profiles.profiles.value.firstOrNull { it.key == key } ?: return forget(key)
        if (!profile.kind.implemented) return null
        if (key == profiles.activeKey.value) return KavitaSource(key, signedIn, signedInReader, signedInUrls)
        others[key]?.takeIf { !it.first.refused }?.let { return it.second }
        val session = ProfileSession(key, profiles)
        val api = buildKavitaApi(buildKavitaClient(session, problems))
        val source = KavitaSource(key, LibraryRepository(api), ReaderRepository(api), ServerUrls { session.current })
        others[key] = session to source
        return source
    }

    fun sources(keys: List<String>): List<MediaSource> = keys.mapNotNull(::source)

    private fun forget(key: String): MediaSource? {
        others.remove(key)
        return null
    }
}
