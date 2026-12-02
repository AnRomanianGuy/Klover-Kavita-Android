package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.network.KavitaJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.util.UUID

// profiles whose libraries show as one. The order is the order they were merged in; the id names the folder the group's
// shared data lives in, so it stays the same however the group grows or shrinks
@Serializable
data class MergeGroup(val keys: List<String>, val id: String = "")

// told when a profile joins or leaves a group, so what is shared can be gathered or handed back
interface MergeListener {
    fun joined(group: MergeGroup, joined: List<String>) {}

    // `groupEnded` is true when no group is left: the shared data has no home any more
    fun left(groupId: String, key: String, groupEnded: Boolean) {}
}

// which profiles are merged. A profile is in one group at most, and a group is always two profiles or more, so a merged
// library (and the server badges on it) exists only while two accounts are merged. Kept in its own small file
class MergeStore(
    private val file: File,
    scope: CoroutineScope,
    // the keys of the saved profiles; a removed profile leaves its group
    profileKeys: Flow<Set<String>>,
    private val newId: () -> String = { UUID.randomUUID().toString().take(8) },
) {
    private val _groups = MutableStateFlow(load())

    val groups: StateFlow<List<MergeGroup>> = _groups

    @Volatile
    var listener: MergeListener? = null

    init {
        scope.launch { profileKeys.collect { keep -> retain(keep) } }
    }

    fun groupOf(key: String): MergeGroup? = _groups.value.firstOrNull { key in it.keys }

    // the badges are shown on every series of a merged profile
    fun showsBadges(key: String): Boolean = groupOf(key) != null

    // joins the profiles into one group; groups that already hold any of them become part of it. False when fewer than two
    fun merge(keys: Collection<String>): Boolean {
        if (keys.toSet().size < 2) return false
        synchronized(this) {
            val list = _groups.value
            val touched = list.filter { g -> g.keys.any { it in keys } }
            val before = touched.flatMap { it.keys }.toSet()
            val merged = MergeGroup(
                keys = (touched.flatMap { it.keys } + keys).distinct(),
                id = touched.firstOrNull { it.id.isNotBlank() }?.id ?: newId(),
            )
            // the listener goes first: what is shared must be in place before anything reads it
            listener?.joined(merged, merged.keys.filterNot { it in before })
            commit(list.filterNot { it in touched } + merged)
        }
        return true
    }

    // takes the profile out of its group; a group left with one profile ends
    fun unmerge(key: String) = leave(setOf(key))

    private fun retain(keep: Set<String>) {
        val gone = _groups.value.flatMap { it.keys }.filterNot { it in keep }.toSet()
        if (gone.isNotEmpty()) leave(gone)
    }

    private fun leave(leaving: Set<String>) {
        synchronized(this) {
            val list = _groups.value
            val next = ArrayList<MergeGroup>()
            for (group in list) {
                val going = group.keys.filter { it in leaving }
                if (going.isEmpty()) {
                    next += group
                    continue
                }
                val rest = group.copy(keys = group.keys - going.toSet())
                val ended = rest.keys.size < 2
                // everyone who is no longer in a group, the ones left behind when it ends included
                (if (ended) group.keys else going).forEach { listener?.left(group.id, it, ended) }
                if (!ended) next += rest
            }
            commit(next)
        }
    }

    private fun commit(next: List<MergeGroup>) {
        if (next == _groups.value) return
        _groups.update { next }
        save(next)
    }

    private fun load(): List<MergeGroup> = runCatching {
        if (file.isFile) KavitaJson.decodeFromString(LIST, file.readText()) else emptyList()
    }.getOrDefault(emptyList())

    private fun save(list: List<MergeGroup>) {
        runCatching {
            file.parentFile?.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeText(KavitaJson.encodeToString(LIST, list))
            if (!temp.renameTo(file)) {
                temp.copyTo(file, overwrite = true)
                temp.delete()
            }
        }
    }

    private companion object {
        val LIST = ListSerializer(MergeGroup.serializer())
    }
}
