package com.romanianguy.klover.data.lookup

import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.network.KavitaJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest

// volume number -> picture, the Japanese cover first and the English one next when a volume has several
internal fun parseCovers(json: String, mangaId: String): Map<Int, String> = runCatching {
    val best = HashMap<Int, Pair<Int, String>>()
    for (item in KavitaJson.parseToJsonElement(json).jsonObject["data"]?.jsonArray.orEmpty()) {
        val attributes = item.jsonObject["attributes"]?.jsonObject ?: continue
        val volume = attributes["volume"]?.jsonPrimitive?.contentOrNull?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: continue
        val file = attributes["fileName"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() && '/' !in it } ?: continue
        val rank = when (attributes["locale"]?.jsonPrimitive?.contentOrNull) {
            "ja" -> 0
            "en" -> 1
            else -> 2
        }
        if (best[volume]?.let { rank < it.first } != false) {
            best[volume] = rank to "https://uploads.mangadex.org/covers/$mangaId/$file.512.jpg"
        }
    }
    best.mapValues { it.value.second }
}.getOrDefault(emptyMap())

// MangaDex's volume covers through the same public client as the chapter lookup: only the series title is sent, and the
// answer is kept
class VolumeCovers(
    private val client: OkHttpClient,
    private val cacheDir: File,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val serializer = MapSerializer(Int.serializer(), String.serializer())

    suspend fun forSeries(titles: List<String>, network: Boolean): Map<Int, String>? {
        if (!BuildConfig.CHAPTER_LOOKUP) return null
        val usable = titles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (usable.isEmpty()) return null
        val file = File(cacheDir, "covers-" + key(usable.first()) + ".json")
        readCache(file)?.let { return it.takeIf { found -> found.isNotEmpty() } }
        if (!network) return null
        return withContext(Dispatchers.IO) {
            val found = runCatching { fetch(usable) }.getOrNull()
            // a failed request is not kept (it may be only the network); a successful empty answer is
            if (found != null) writeCache(file, found)
            found?.takeIf { it.isNotEmpty() }
        }
    }

    private fun fetch(titles: List<String>): Map<Int, String> {
        val match = findManga(client, titles) ?: return emptyMap()
        val covers = "https://api.mangadex.org/cover".toHttpUrl().newBuilder()
            .addQueryParameter("manga[]", match.id)
            .addQueryParameter("limit", "100")
            .addQueryParameter("order[volume]", "asc")
            .build()
        return parseCovers(mangaDexGet(client, covers), match.id)
    }

    private fun key(title: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(normalizeTitle(title).toByteArray())
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    private fun readCache(file: File): Map<Int, String>? {
        if (!file.isFile) return null
        val map = runCatching { KavitaJson.decodeFromString(serializer, file.readText()) }.getOrNull() ?: return null
        val age = now() - file.lastModified()
        val keep = if (map.isEmpty()) 3L * DAY else 60L * DAY
        return map.takeIf { age < keep }
    }

    private fun writeCache(file: File, map: Map<Int, String>) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(KavitaJson.encodeToString(serializer, map))
        }
    }

    private companion object {
        const val DAY = 24L * 60 * 60 * 1000
    }
}
