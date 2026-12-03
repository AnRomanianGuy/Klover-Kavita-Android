package com.romanianguy.klover.data.tracking

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import com.romanianguy.klover.data.session.SecretBox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.time.LocalDate

// the AniList entry a Kavita series is linked to; the counts are what AniList said when it was linked
@Serializable
data class TrackLink(
    val mediaId: Int,
    val title: String,
    val cover: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    // found by Klover from the title, not picked by the person
    val auto: Boolean = false,
)

// a finished chapter AniList has not been told about yet
@Serializable
data class PendingTrack(
    val seriesId: Int,
    val titles: List<String>,
    val volume: Int? = null,
    val chapter: Int? = null,
    val at: Long = 0,
) {
    val point: ReadPoint get() = ReadPoint(volume, chapter)
}

// everything tracking keeps for one account. The token is sealed with a key that never leaves this phone, so a backup that
// carries this file carries nothing anyone can use
@Serializable
data class TrackState(
    val token: String = "",
    val userId: Int = 0,
    val userName: String = "",
    val autoLink: Boolean = true,
    val links: Map<Int, TrackLink> = emptyMap(),
    val pending: List<PendingTrack> = emptyList(),
) {
    val connected: Boolean get() = token.isNotEmpty()
}

enum class SignIn { Idle, Working, Failed }

// Updates AniList from what is read: sign in, link a series, and every finished chapter moves the entry forward. Everything
// here is best effort and never blocks reading; what AniList could not take is kept and sent again later
class Tracker(
    private val api: AniListApi,
    storage: AccountStorage,
    private val scope: CoroutineScope,
    private val seal: (String) -> String = SecretBox("klover.tracking.v1")::encrypt,
    private val unseal: (String) -> String? = SecretBox("klover.tracking.v1")::decrypt,
    private val quietMs: Long = QUIET_MS,
    private val now: () -> Long = System::currentTimeMillis,
    private val today: () -> FuzzyDate = { LocalDate.now().let { FuzzyDate(it.year, it.monthValue, it.dayOfMonth) } },
    private val backoff: (failures: Int) -> Long = { n -> minOf(300_000L, 20_000L shl minOf(n, 4)) },
) {
    private val accounts = storage
    private val store = AccountStore(storage, "tracking.json", TrackState.serializer(), TrackState(), scope)

    val state: StateFlow<TrackState> = store.data

    private val _signIn = MutableStateFlow(SignIn.Idle)
    val signIn: StateFlow<SignIn> = _signIn.asStateFlow()

    private val nudges = Channel<Unit>(Channel.CONFLATED)
    private val lock = Any()
    private var worker: Job? = null

    // series with no sure match on AniList, not searched again until the app is started again
    private val missed = HashSet<Int>()

    init {
        if (state.value.pending.isNotEmpty()) kick()
    }

    private fun token(): String? = state.value.token.takeIf { it.isNotEmpty() }?.let(unseal)

    // the address the browser is sent to; the answer comes back through finishSignIn
    fun signInAddress(clientId: String, base: String): String = "$base?client_id=$clientId&response_type=token"

    // the browser came back with an access token
    fun finishSignIn(token: String) {
        _signIn.value = SignIn.Working
        scope.launch {
            val user = try {
                api.viewer(token)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _signIn.value = SignIn.Failed
                return@launch
            }
            store.update { it.copy(token = seal(token), userId = user.id, userName = user.name, pending = emptyList()) }
            _signIn.value = SignIn.Idle
        }
    }

    fun dismissSignIn() {
        _signIn.value = SignIn.Idle
    }

    // forgets the token and what waits to be sent; the links stay, so signing in again picks up where it was
    fun signOut() {
        store.update { it.copy(token = "", userId = 0, userName = "", pending = emptyList()) }
    }

    fun setAutoLink(on: Boolean) = store.update { it.copy(autoLink = on) }

    fun link(seriesId: Int): TrackLink? = state.value.links[seriesId]

    // called when a chapter was finished in the reader. Nothing happens when tracking is not set up
    fun note(seriesId: Int, titles: List<String>, point: ReadPoint) {
        if (!state.value.connected || !point.usable) return
        val names = titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        store.update { s ->
            val old = s.pending.firstOrNull { it.seriesId == seriesId }
            val furthest = old?.point?.furthest(point) ?: point
            val merged = PendingTrack(seriesId, names, furthest.volume, furthest.chapter, now())
            s.copy(pending = s.pending.filterNot { it.seriesId == seriesId } + merged)
        }
        kick()
    }

    // the network is back: what is kept goes out now
    fun nudge() {
        if (state.value.pending.isNotEmpty()) {
            kick()
            nudges.trySend(Unit)
        }
    }

    suspend fun search(text: String): List<TrackMedia> = api.search(text, token())

    // the entry for a series linked by hand or by title; null when it is not linked
    suspend fun tracked(seriesId: Int): TrackedMedia? {
        val link = link(seriesId) ?: return null
        return guarded { api.media(it, link.mediaId) }
    }

    suspend fun linkTo(seriesId: Int, media: TrackMedia): TrackedMedia? {
        store.update { it.copy(links = it.links + (seriesId to media.toLink())) }
        return tracked(seriesId)
    }

    fun unlink(seriesId: Int) {
        store.update { it.copy(links = it.links - seriesId, pending = it.pending.filterNot { p -> p.seriesId == seriesId }) }
    }

    suspend fun edit(seriesId: Int, change: EntryChange): TrackEntry? {
        val link = link(seriesId) ?: return null
        if (change.isEmpty) return null
        return guarded { api.save(it, link.mediaId, change) }
    }

    suspend fun removeEntry(seriesId: Int, entryId: Int) {
        guarded { api.remove(it, entryId) }
    }

    // a token AniList no longer takes signs out, so the person is asked to sign in again instead of failing quietly
    private suspend fun <T> guarded(call: suspend (String) -> T): T {
        val token = token() ?: throw TrackAuthException()
        try {
            return call(token)
        } catch (e: TrackAuthException) {
            signOut()
            throw e
        }
    }

    private fun kick() {
        synchronized(lock) {
            if (worker != null) return
            worker = scope.launch { drain() }
        }
    }

    private suspend fun drain() {
        // chapters that follow each other quickly are sent as one
        delay(quietMs)
        var failures = 0
        while (true) {
            val items = state.value.pending
            if (items.isEmpty()) {
                // let go under the lock note() takes through kick(), so nothing is left without a worker
                synchronized(lock) {
                    if (state.value.pending.isEmpty()) {
                        worker = null
                        return
                    }
                }
                continue
            }
            var waiting = false
            for (item in items) {
                val done = try {
                    now() - item.at > GIVE_UP_MS || perform(item)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: TrackAuthException) {
                    signOut()
                    true
                } catch (e: Exception) {
                    false
                }
                if (done) removeIfSame(item) else waiting = true
            }
            if (waiting) {
                failures++
                withTimeoutOrNull(backoff(failures)) { nudges.receive() }
            } else {
                failures = 0
            }
        }
    }

    // a newer chapter finished meanwhile replaced the item; that one is still to be sent
    private fun removeIfSame(item: PendingTrack) {
        store.update { s -> s.copy(pending = s.pending.filterNot { it == item }) }
    }

    // true when there is nothing more to do for this item, whether it was sent or cannot be
    private suspend fun perform(item: PendingTrack): Boolean {
        val token = token() ?: return true
        val account = accounts.key.value
        val link = link(item.seriesId) ?: autoLink(item, token, account) ?: return true
        val tracked = api.media(token, link.mediaId) ?: return true
        val change = changeFor(tracked.entry, tracked.media, item.point, today()) ?: return true
        api.save(token, link.mediaId, change)
        return true
    }

    private suspend fun autoLink(item: PendingTrack, token: String, account: String?): TrackLink? {
        if (!state.value.autoLink || item.seriesId in missed) return null
        val found = ArrayList<TrackMedia>()
        for (title in item.titles.take(2)) found += api.search(title, token)
        val media = exactMatch(item.titles, found)
        if (media == null) {
            missed += item.seriesId
            return null
        }
        // the person may have switched account while AniList was being asked
        if (accounts.key.value != account) return null
        val link = media.toLink(auto = true)
        store.update { it.copy(links = it.links + (item.seriesId to link)) }
        return link
    }

    private fun TrackMedia.toLink(auto: Boolean = false) = TrackLink(id, title, cover, chapters, volumes, auto)

    private companion object {
        const val QUIET_MS = 3_000L
        const val GIVE_UP_MS = 3L * 24 * 60 * 60 * 1000
    }
}
