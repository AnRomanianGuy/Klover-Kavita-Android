package com.romanianguy.klover.data.session

import com.romanianguy.klover.data.network.KavitaJson
import com.romanianguy.klover.data.servers.MergeGroup
import com.romanianguy.klover.data.servers.MergeStore
import com.romanianguy.klover.data.servers.ServerKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

// data per account (a user on a server) in its own folder, so accounts never share stats, pace or streaks
interface AccountStorage {
    val key: StateFlow<String?>

    // where what belongs to the person, not to one server, is kept: the account's own folder, or the shared one of the
    // merged profile it is part of (reading statistics are that kind of data; a chapter number is not)
    val profileKey: StateFlow<String?> get() = key

    fun file(name: String, key: String): File

    fun legacy(name: String): File?

    val backupSources: List<BackupSource> get() = emptyList()

    fun register(source: BackupSource) {}
}

interface BackupSource {
    val name: String

    fun exportJson(): String

    fun accepts(text: String): Boolean

    fun importJson(text: String)

    // writes what is only in memory to the file
    fun flush() {}
}

fun accountKey(session: Session): String {
    val who = if (session.userId > 0) "id${session.userId}" else "name:" + session.username.trim().lowercase()
    // a Kavita key stays as it always was; another kind of server can never collide with it
    val prefix = if (session.kind == ServerKind.Kavita) "" else session.kind.name.lowercase() + "|"
    val text = prefix + session.serverUrl.trim().trimEnd('/').lowercase() + "|" + who
    return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}

// the folder name of a merged profile's shared data; the account's own key when it is not merged
internal fun sharedKey(account: String?, groups: List<MergeGroup>): String? {
    val group = account?.let { key -> groups.firstOrNull { key in it.keys && it.id.isNotBlank() } } ?: return account
    return SHARED_PREFIX + group.id
}

const val SHARED_PREFIX = "shared-"

// the folders accounts keep their data in, for what moves between them when profiles merge
interface SharedFolders {
    fun folder(key: String): File

    fun flushAll()
}

class AccountFiles(
    private val root: File,
    sessions: SessionManager,
    scope: CoroutineScope,
    merges: MergeStore? = null,
) : AccountStorage, SharedFolders {
    override val key: StateFlow<String?> = sessions.state
        .map { (it as? SessionState.SignedIn)?.session?.let(::accountKey) }
        .distinctUntilChanged()
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            (sessions.state.value as? SessionState.SignedIn)?.session?.let(::accountKey),
        )

    override val profileKey: StateFlow<String?> = if (merges == null) {
        key
    } else {
        combine(key, merges.groups) { account, groups -> sharedKey(account, groups) }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, sharedKey(key.value, merges.groups.value))
    }

    private val sources = CopyOnWriteArrayList<BackupSource>()

    override val backupSources: List<BackupSource> get() = sources

    override fun register(source: BackupSource) {
        sources.add(source)
    }

    override fun file(name: String, key: String) = File(folder(key), name)

    override fun folder(key: String) = File(root, key)

    // what is waiting to be saved goes to the files now, for a change that moves or copies them
    override fun flushAll() = sources.forEach { runCatching { it.flush() } }

    override fun legacy(name: String): File? = File(root, name).takeIf { it.isFile }
}

class SingleFile(private val file: File) : AccountStorage {
    override val key: StateFlow<String?> = MutableStateFlow("single")
    override fun file(name: String, key: String) = file
    override fun legacy(name: String): File? = null
}

// JSON per account, kept in memory and saved shortly after changes; switching saves the old one at once.
// data from before accounts goes to the first account signed in
@OptIn(FlowPreview::class)
class AccountStore<T>(
    private val storage: AccountStorage,
    override val name: String,
    private val serializer: KSerializer<T>,
    private val empty: T,
    scope: CoroutineScope,
    // kept with the merged profile when there is one, instead of with the account
    shared: Boolean = false,
) : BackupSource {
    private val keys: StateFlow<String?> = if (shared) storage.profileKey else storage.key

    private class Holder<T>(val key: String?, val value: T)

    private val lock = Any()
    private val holder = MutableStateFlow(Holder<T>(null, empty))
    private val _data = MutableStateFlow(empty)

    val data: StateFlow<T> = _data

    init {
        switchTo(keys.value)
        scope.launch { keys.drop(1).collect { switchTo(it) } }
        scope.launch { holder.drop(1).debounce(1_500).collect { runCatching { save(it) } } }
        storage.register(this)
    }

    override fun exportJson(): String = KavitaJson.encodeToString(serializer, _data.value)

    override fun accepts(text: String) = runCatching { KavitaJson.decodeFromString(serializer, text) }.isSuccess

    override fun importJson(text: String) {
        set(KavitaJson.decodeFromString(serializer, text))
        flush()
    }

    fun update(block: (T) -> T) {
        synchronized(lock) {
            val h = holder.value
            val next = block(h.value)
            holder.value = Holder(h.key, next)
            _data.value = next
        }
    }

    fun set(value: T) = update { value }

    override fun flush() {
        runCatching { save(holder.value) }
    }

    // the switch to the signed in account follows the key a moment later; a caller that just saw the key can catch up
    fun sync() = switchTo(keys.value)

    private fun switchTo(key: String?) {
        synchronized(lock) {
            val old = holder.value
            if (old.key == key && holder.value.key != null) return
            if (old.key != null) runCatching { save(old) }
            val loaded = if (key == null) empty else load(key)
            holder.value = Holder(key, loaded)
            _data.value = loaded
        }
    }

    private fun load(key: String): T = runCatching {
        val file = storage.file(name, key)
        if (!file.isFile) adoptLegacy(file)
        if (file.isFile) KavitaJson.decodeFromString(serializer, file.readText()) else empty
    }.getOrDefault(empty)

    private fun adoptLegacy(target: File) {
        val legacy = storage.legacy(name) ?: return
        if (legacy.path == target.path) return
        target.parentFile?.mkdirs()
        if (!legacy.renameTo(target)) {
            legacy.copyTo(target, overwrite = true)
            legacy.delete()
        }
    }

    private fun save(h: Holder<T>) {
        val key = h.key ?: return // nobody signed in: nothing to keep, and nowhere to keep it
        val file = storage.file(name, key)
        file.parentFile?.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeText(KavitaJson.encodeToString(serializer, h.value))
        if (!temp.renameTo(file)) {
            temp.copyTo(file, overwrite = true)
            temp.delete()
        }
    }
}
