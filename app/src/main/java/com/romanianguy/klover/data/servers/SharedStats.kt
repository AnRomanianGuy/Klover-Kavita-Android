package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.network.KavitaJson
import com.romanianguy.klover.data.session.SharedFolders
import com.romanianguy.klover.data.session.SHARED_PREFIX
import com.romanianguy.klover.data.stats.DayStat
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.File

// The reading statistics of a merged profile are one set. When accounts merge, the set of the one that has read the most
// becomes the shared one; when an account leaves, it takes the shared set with it, so nobody goes back to a stale copy
class SharedStats(private val files: SharedFolders) : MergeListener {
    override fun joined(group: MergeGroup, joined: List<String>) {
        files.flushAll()
        val shared = files.folder(SHARED_PREFIX + group.id)
        val candidates = buildList {
            if (File(shared, STATS).isFile) add(shared)
            joined.forEach { add(files.folder(it)) }
        }
        val best = candidates.filter { File(it, STATS).isFile }.maxByOrNull(::secondsRead) ?: return
        if (best != shared) copyAll(best, shared)
    }

    override fun left(groupId: String, key: String, groupEnded: Boolean) {
        files.flushAll()
        val shared = files.folder(SHARED_PREFIX + groupId)
        if (File(shared, STATS).isFile) copyAll(shared, files.folder(key))
    }

    private fun secondsRead(folder: File): Long = runCatching {
        KavitaJson.decodeFromString(DAYS, File(folder, STATS).readText()).values.sumOf { it.seconds }
    }.getOrDefault(0L)

    // a file the source does not have is removed from the target, so one set is never a mix of two
    private fun copyAll(from: File, to: File) {
        to.mkdirs()
        for (name in NAMES) {
            val source = File(from, name)
            val target = File(to, name)
            if (source.isFile) source.copyTo(target, overwrite = true) else target.delete()
        }
    }

    private companion object {
        const val STATS = "stats.json"
        val NAMES = listOf(STATS, "pace.json", "accuracy.json")
        val DAYS = MapSerializer(String.serializer(), DayStat.serializer())
    }
}
