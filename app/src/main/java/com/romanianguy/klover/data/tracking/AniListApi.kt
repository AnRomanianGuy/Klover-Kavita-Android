package com.romanianguy.klover.data.tracking

import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.network.KavitaJson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException

// the status names AniList uses on a list entry
enum class TrackStatus(val api: String) {
    Reading("CURRENT"),
    Planning("PLANNING"),
    Completed("COMPLETED"),
    Paused("PAUSED"),
    Dropped("DROPPED"),
    Repeating("REPEATING"),
    ;

    companion object {
        fun fromApi(name: String?) = entries.firstOrNull { it.api == name }
    }
}

// a manga or novel on AniList; chapters and volumes are only known once the series is finished
@Serializable
data class TrackMedia(
    val id: Int,
    val title: String,
    val synonyms: List<String> = emptyList(),
    val cover: String? = null,
    val chapters: Int? = null,
    val volumes: Int? = null,
    val format: String? = null,
) {
    val names: List<String> get() = listOf(title) + synonyms
}

// the person's own entry for a media; score is out of 100 whatever scoring the person picked on AniList
data class TrackEntry(
    val entryId: Int,
    val status: TrackStatus?,
    val progress: Int,
    val progressVolumes: Int,
    val score: Int,
)

data class TrackedMedia(val media: TrackMedia, val entry: TrackEntry?)

data class TrackUser(val id: Int, val name: String)

data class FuzzyDate(val year: Int, val month: Int, val day: Int)

// what is written to an entry; a field that is null is left as it is
data class EntryChange(
    val status: TrackStatus? = null,
    val progress: Int? = null,
    val progressVolumes: Int? = null,
    val score: Int? = null,
    val startedAt: FuzzyDate? = null,
    val completedAt: FuzzyDate? = null,
) {
    val isEmpty: Boolean
        get() = status == null && progress == null && progressVolumes == null && score == null &&
            startedAt == null && completedAt == null
}

// the token is no longer good: the person has to sign in again
class TrackAuthException : IOException("AniList does not accept the sign-in")

// too many requests in a short time; the same thing is tried again later
class TrackBusyException : IOException("AniList asks to wait")

private const val MEDIA_FIELDS = "id title{romaji english native} synonyms coverImage{large} chapters volumes format"
private const val ENTRY_FIELDS = "id status progress progressVolumes score(format:POINT_100)"

// AniList's GraphQL, over a client of its own that never sees a Kavita address or token
class AniListApi(
    private val client: OkHttpClient,
    private val url: () -> String = { BuildConfig.ANILIST_API },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun viewer(token: String): TrackUser =
        parseViewer(post(token, "query{Viewer{id name}}")) ?: throw TrackAuthException()

    // no sign-in needed to look things up
    suspend fun search(text: String, token: String?): List<TrackMedia> = parseSearch(
        post(
            token,
            "query(\$s:String){Page(perPage:12){media(search:\$s,type:MANGA,sort:SEARCH_MATCH){$MEDIA_FIELDS}}}",
            buildJsonObject { put("s", text.trim()) },
        ),
    )

    suspend fun media(token: String, mediaId: Int): TrackedMedia? = parseTracked(
        post(
            token,
            "query(\$m:Int){Media(id:\$m,type:MANGA){$MEDIA_FIELDS mediaListEntry{$ENTRY_FIELDS}}}",
            buildJsonObject { put("m", mediaId) },
        ),
    )

    suspend fun save(token: String, mediaId: Int, change: EntryChange): TrackEntry {
        val query = saveMutation(change)
        val vars = buildJsonObject {
            put("m", mediaId)
            change.status?.let { put("st", it.api) }
            change.progress?.let { put("p", it) }
            change.progressVolumes?.let { put("pv", it) }
            change.score?.let { put("sc", it) }
            change.startedAt?.let { put("sa", it.toJson()) }
            change.completedAt?.let { put("ca", it.toJson()) }
        }
        return parseSaved(post(token, query, vars)) ?: throw IOException("AniList gave no entry back")
    }

    suspend fun remove(token: String, entryId: Int) {
        post(token, "mutation(\$id:Int){DeleteMediaListEntry(id:\$id){deleted}}", buildJsonObject { put("id", entryId) })
    }

    private suspend fun post(token: String?, query: String, variables: JsonObject = JsonObject(emptyMap())): String =
        withContext(io) {
            val body = buildJsonObject {
                put("query", query)
                put("variables", variables)
            }.toString().toRequestBody("application/json".toMediaType())
            val request = Request.Builder()
                .url(url())
                .post(body)
                .header("Accept", "application/json")
                .header("User-Agent", "Klover (Android Kavita client)")
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .build()
            client.newCall(request).execute().use { response ->
                val text = response.body.string()
                when {
                    response.code == 429 -> throw TrackBusyException()
                    response.code == 401 || mentionsInvalidToken(text) -> throw TrackAuthException()
                    !response.isSuccessful -> throw IOException("AniList answered ${response.code}")
                }
                text
            }
        }
}

// AniList answers a bad token with a 400 and this message
internal fun mentionsInvalidToken(text: String): Boolean = "Invalid token" in text

// only the fields that change go into the request, so nothing else on the entry is touched
internal fun saveMutation(change: EntryChange): String {
    val declared = StringBuilder("\$m:Int")
    val args = StringBuilder("mediaId:\$m")
    fun add(name: String, type: String, arg: String) {
        declared.append(",\$$name:$type")
        args.append(",$arg:\$$name")
    }
    if (change.status != null) add("st", "MediaListStatus", "status")
    if (change.progress != null) add("p", "Int", "progress")
    if (change.progressVolumes != null) add("pv", "Int", "progressVolumes")
    if (change.score != null) add("sc", "Int", "scoreRaw")
    if (change.startedAt != null) add("sa", "FuzzyDateInput", "startedAt")
    if (change.completedAt != null) add("ca", "FuzzyDateInput", "completedAt")
    return "mutation($declared){SaveMediaListEntry($args){$ENTRY_FIELDS}}"
}

private fun FuzzyDate.toJson() = buildJsonObject {
    put("year", year)
    put("month", month)
    put("day", day)
}

private fun JsonElement?.obj(): JsonObject? = this as? JsonObject

private fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull

private fun JsonElement?.number(): Int? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.intOrNull

private fun root(json: String): JsonObject? = runCatching { KavitaJson.parseToJsonElement(json).jsonObject }.getOrNull()

internal fun parseViewer(json: String): TrackUser? {
    val viewer = root(json)?.get("data").obj()?.get("Viewer").obj() ?: return null
    val id = viewer["id"].number() ?: return null
    return TrackUser(id, viewer["name"].text().orEmpty())
}

private fun mediaOf(item: JsonObject): TrackMedia? {
    val id = item["id"].number() ?: return null
    val titles = item["title"].obj()
    val names = listOf("english", "romaji", "native").mapNotNull { titles?.get(it).text()?.trim()?.takeIf(String::isNotEmpty) }
    val main = names.firstOrNull() ?: return null
    val synonyms = item["synonyms"]?.let { (it as? JsonArray)?.mapNotNull { s -> s.text()?.trim() } }.orEmpty()
    return TrackMedia(
        id = id,
        title = main,
        synonyms = (names.drop(1) + synonyms).filter { it.isNotEmpty() }.distinct(),
        cover = item["coverImage"].obj()?.get("large").text(),
        chapters = item["chapters"].number()?.takeIf { it > 0 },
        volumes = item["volumes"].number()?.takeIf { it > 0 },
        format = item["format"].text(),
    )
}

internal fun parseSearch(json: String): List<TrackMedia> {
    val items = root(json)?.get("data").obj()?.get("Page").obj()?.get("media") as? JsonArray ?: return emptyList()
    return items.mapNotNull { (it as? JsonObject)?.let(::mediaOf) }
}

private fun entryOf(item: JsonObject?): TrackEntry? {
    item ?: return null
    return TrackEntry(
        entryId = item["id"].number() ?: return null,
        status = TrackStatus.fromApi(item["status"].text()),
        progress = item["progress"].number() ?: 0,
        progressVolumes = item["progressVolumes"].number() ?: 0,
        score = item["score"].number() ?: 0,
    )
}

internal fun parseTracked(json: String): TrackedMedia? {
    val media = root(json)?.get("data").obj()?.get("Media").obj() ?: return null
    return TrackedMedia(mediaOf(media) ?: return null, entryOf(media["mediaListEntry"].obj()))
}

internal fun parseSaved(json: String): TrackEntry? =
    entryOf(root(json)?.get("data").obj()?.get("SaveMediaListEntry").obj())

// the access token in the address AniList sends the browser to: klover://anilist-auth#access_token=...&token_type=Bearer
internal fun tokenFromRedirect(fragment: String?): String? = fragment.orEmpty().split('&')
    .map { it.split('=', limit = 2) }
    .firstOrNull { it.size == 2 && it[0] == "access_token" }
    ?.get(1)?.takeIf { it.isNotBlank() }
