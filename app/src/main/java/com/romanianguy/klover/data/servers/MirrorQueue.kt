package com.romanianguy.klover.data.servers

import com.romanianguy.klover.data.network.KavitaJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

enum class MirrorOp { Progress, WantToRead }

// Something to bring to the other servers of a merged profile, kept until every one of them has it. It says what happened on
// `from` and not what to write on the others, so it can be done again at any time: the other servers are asked afresh, and
// the forward-only rule means doing it twice does no harm
@Serializable
data class PendingMirror(
    val op: MirrorOp,
    val from: String,
    val seriesId: String,
    val title: String,
    val chapterId: String = "",
    val pages: Int = 0,
    val add: Boolean = true,
    val at: Long = 0,
) {
    // a newer one of the same thing replaces the older
    val slot: String get() = "$op/$from/$seriesId/$chapterId"
}

// the pending list, in memory and in a small file so it survives the app being closed
class MirrorQueue(private val file: File? = null) {
    private val items = LinkedHashMap<String, PendingMirror>()

    init {
        runCatching {
            if (file?.isFile == true) {
                KavitaJson.decodeFromString(LIST, file.readText()).forEach { items[it.slot] = it }
            }
        }
    }

    @Synchronized
    fun snapshot(): List<PendingMirror> = items.values.toList()

    @Synchronized
    fun isEmpty(): Boolean = items.isEmpty()

    // when the same slot is already waiting, the one that is further along stays
    @Synchronized
    fun add(item: PendingMirror) {
        val old = items[item.slot]
        val keep = if (old != null && item.op == MirrorOp.Progress && old.pages > item.pages) old.copy(at = item.at) else item
        items[item.slot] = keep
        save()
    }

    @Synchronized
    fun remove(item: PendingMirror) {
        // only the one that was done: a newer one added meanwhile is still waiting
        if (items[item.slot] == item) {
            items.remove(item.slot)
            save()
        }
    }

    @Synchronized
    fun clearSlot(slot: String) {
        if (items.remove(slot) != null) save()
    }

    private fun save() {
        val target = file ?: return
        runCatching {
            target.parentFile?.mkdirs()
            val temp = File(target.path + ".tmp")
            temp.writeText(KavitaJson.encodeToString(LIST, items.values.toList()))
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
        }
    }

    private companion object {
        val LIST = ListSerializer(PendingMirror.serializer())
    }
}
