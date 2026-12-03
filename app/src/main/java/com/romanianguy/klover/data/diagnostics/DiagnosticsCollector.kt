package com.romanianguy.klover.data.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.PowerManager
import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.downloads.DownloadState
import com.romanianguy.klover.data.model.LibraryKind
import com.romanianguy.klover.data.network.KavitaApi
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.stats.ReadingAccuracy
import com.romanianguy.klover.data.stats.overallProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.text.DateFormat
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.Locale
import kotlin.system.measureTimeMillis

// the host of the server's address without brackets, or null when the address does not parse
internal fun serverHost(url: String?): String? = url?.toHttpUrlOrNull()?.host?.takeIf { it.isNotBlank() }

private val IPV6 = Regex(
    """\[[0-9a-fA-F:.]*:[0-9a-fA-F:.]*](:\d+)?""" +
        """|(?<![\w:])(?:[0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}(?![\w:])""" +
        """|(?<![\w:])[0-9a-fA-F]{0,4}(?::[0-9a-fA-F]{1,4}){0,6}::(?:[0-9a-fA-F]{1,4}(?::[0-9a-fA-F]{1,4}){0,6})?(?![\w:])""",
)

// [scrub] with the IPv6 addresses taken out as well
internal fun scrubbed(text: String, limit: Int = Int.MAX_VALUE): String = scrub(text.replace(IPV6, "<address>"), limit)

// a message that quotes the server's name is cleaned unless the address is switched on; other addresses always are
internal fun cleanServer(text: String, host: String?, includeServer: Boolean): String {
    var clean = text
    if (!includeServer && host != null && host.length >= MIN_HOST) {
        clean = clean.replace(Regex("(?<![\\w-])" + Regex.escape(host) + "(?![\\w-])", RegexOption.IGNORE_CASE), "<server>")
    }
    return clean.replace(IPV6, "<address>")
}

private const val MIN_HOST = 3

// gathers what helps to find a bug, on this phone and only when the reader asks. The one request it makes is the ordinary
// "which Kavita version are you" call to the reader's own server; nothing is sent to anyone else
class DiagnosticsCollector(
    private val context: Context,
    private val settings: SettingsStore,
    private val sessions: SessionManager,
    private val api: KavitaApi,
    private val downloads: DownloadManager,
    private val accuracy: ReadingAccuracy,
    private val problems: ProblemLog,
) {
    suspend fun collect(includeServer: Boolean): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val sections = listOf(
            appSection(now),
            serverSection(includeServer),
            deviceSection(),
            settingsSection(settings.settings.first()),
            dataSection(),
            problemSection(now, includeServer),
        )
        renderReport(sections, includeServer)
    }

    private fun appSection(now: Long): ReportSection {
        val source = runCatching { context.packageManager.getInstallSourceInfo(context.packageName) }.getOrNull()
        val offset = ZonedDateTime.now(ZoneId.systemDefault()).offset
        val update = if (BuildConfig.UPDATE_CHECK) "built in (not the F-Droid build)" else "not built in (F-Droid build)"
        return ReportSection(
            "App",
            listOf(
                "Version: ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                "Package: ${context.packageName}, ${BuildConfig.BUILD_TYPE} build",
                "Update check: $update",
                "AniList tracking: ${if (BuildConfig.TRACKING) "built in" else "not built in (F-Droid build)"}",
                "Installed from: ${describeInstaller(source?.installingPackageName, source?.initiatingPackageName)}",
                "Signed with: ${describeSigner(signingFingerprint())}",
                "Report made: ${DateFormat.getDateTimeInstance().format(Date(now))} ($offset)",
            ),
        )
    }

    // the SHA-256 of the key that signed this install, as hex
    private fun signingFingerprint(): String? = runCatching {
        val info = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()))
        val signer = info.signingInfo?.apkContentsSigners?.singleOrNull() ?: return null
        MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private suspend fun serverSection(includeServer: Boolean): ReportSection {
        val session = sessions.current ?: return ReportSection("Server", listOf("Signed in: no"))
        val url = session.serverUrl
        val kind = serverHost(url)?.let(::addressKind) ?: "unknown address"
        val lines = mutableListOf("Signed in: yes", "Connection: ${if (url.startsWith("https")) "https" else "http"}, $kind")
        if (includeServer) lines += "Address: $url"

        var failure: String? = null
        var version: String? = null
        val millis = measureTimeMillis {
            val reply = withTimeoutOrNull(REPLY_WAIT_MS) {
                try {
                    api.serverInfo()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failure = e.javaClass.simpleName
                    null
                }
            }
            if (reply == null && failure == null) failure = "no answer in ${REPLY_WAIT_MS / 1000} s"
            version = reply?.kavitaVersion
        }
        if (failure != null) {
            lines += "Kavita: not reached ($failure)"
        } else {
            lines += "Kavita version: ${version ?: "not reported"}, answered in $millis ms"
            val kinds = runCatching { api.libraries() }.getOrNull()?.groupingBy { LibraryKind.from(it.type) }?.eachCount()
            if (kinds != null) lines += "Libraries: ${kinds.values.sum()} (${kinds.entries.joinToString { "${it.key} ${it.value}" }})"
        }
        return ReportSection("Server", lines)
    }

    private fun deviceSection(): ReportSection {
        val resources = context.resources
        val metrics = resources.displayMetrics
        val config = resources.configuration
        val activity = context.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { activity.getMemoryInfo(it) }
        val power = context.getSystemService(PowerManager::class.java)
        val night = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val folds = context.packageManager.hasSystemFeature("android.hardware.sensor.hinge_angle")
        val screen = "${(metrics.widthPixels / metrics.density).toInt()} x ${(metrics.heightPixels / metrics.density).toInt()} dp"
        return ReportSection(
            "Device",
            listOf(
                "Phone: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
                "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), security patch ${Build.VERSION.SECURITY_PATCH}",
                "Processor: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"}",
                "Screen: $screen, ${metrics.densityDpi} dpi, shortest side ${config.smallestScreenWidthDp} dp",
                "System: ${if (night) "dark" else "light"} mode, text size ${config.fontScale}x",
                "Language: ${languages(config)}",
                "Hinge sensor: ${if (folds) "yes (a foldable)" else "no"}",
                "Memory: ${memory.totalMem / MB} MB in all, ${memory.availMem / MB} MB free${if (memory.lowMemory) ", low" else ""}; " +
                    "the app may use ${activity.memoryClass} MB",
                "Free storage for the app: ${context.filesDir.usableSpace / MB} MB",
                "Battery saver: ${power.isPowerSaveMode.state()}",
                "Network: ${networkKind()}",
            ),
        )
    }

    // the phone's languages in order of preference; the app uses the first one it has a translation for
    private fun languages(config: Configuration): String {
        val list = config.locales
        return (0 until list.size()).joinToString(", ") { list[it].toLanguageTag() }.ifEmpty { Locale.getDefault().toLanguageTag() }
    }

    private fun networkKind(): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val caps = manager.activeNetwork?.let { manager.getNetworkCapabilities(it) } ?: return "offline"
        val kinds = listOf(
            NetworkCapabilities.TRANSPORT_WIFI to "Wi-Fi",
            NetworkCapabilities.TRANSPORT_CELLULAR to "mobile data",
            NetworkCapabilities.TRANSPORT_ETHERNET to "ethernet",
            NetworkCapabilities.TRANSPORT_VPN to "VPN",
        ).filter { caps.hasTransport(it.first) }.map { it.second }
        val metered = if (manager.isActiveNetworkMetered) "metered" else "not metered"
        return "${kinds.ifEmpty { listOf("other") }.joinToString(" + ")}, $metered"
    }

    private fun settingsSection(s: AppSettings) = ReportSection(
        "Settings",
        listOf(
            "Look: ${s.themeMode}, accent ${s.accent}, contrast ${s.contrast}, true black ${s.amoled.state()}, corners ${s.cornerStyle}, " +
                "font ${s.appFont}, text ${s.textScale}, motion ${s.motionStyle}",
            "Comics: ${s.readingDirection}, ${s.readingStyle}, detect ${s.autoDirection.state()}, pages ${s.pageMode}, " +
                "background ${s.readerBackground}, turn ${s.pageTurn}, orientation ${s.readerOrientation}, preload ${s.preloadScreens}, " +
                "trim ${s.imageTrim.state()}, auto contrast ${s.imageAutoContrast.state()}",
            "Books: ${s.bookFont}${if (s.bookFontFile.isEmpty()) "" else " (imported font)"} ${s.bookFontScale}x, " +
                "weight ${s.bookWeight}, theme ${s.bookTheme}, spacing ${s.bookLineSpacing}, margins ${s.bookMarginDp}, " +
                "justify ${s.bookJustify.state()}, hyphenate ${s.bookHyphenate.state()}, book styles ${s.bookStyles.state()}, " +
                "tabletop ${s.tabletopMode.state()}, read aloud ${s.ttsSpeed}x",
            experimentalLine(s),
            "Other: downloads wifi only ${s.downloadWifiOnly.state()}, ${s.downloadParallel} at once, " +
                "smart downloads ${s.smartDownloads.state()}, data saver ${s.dataSaver.state()}, incognito ${s.incognito.state()}, " +
                "queue marks ${s.queueMarks.state()}, chapter lookup ${s.chapterLookup.state()}, " +
                "mangadex covers ${s.mangaDexCovers}, events ${s.seasonalEvents.state()}, " +
                "update check ${s.updateCheck.state()}, new chapter notices ${s.notifyNewChapters.state()}, " +
                "finished download notices ${s.notifyDownloads.state()}",
        ),
    )

    private suspend fun dataSection(): ReportSection {
        val entries = downloads.entries.first()
        val done = entries.filter { it.state == DownloadState.Completed }
        val failed = entries.filter { it.state == DownloadState.Failed }
        val lines = mutableListOf(
            "Downloads: ${done.size} done (${done.sumOf { it.bytes } / MB} MB), " +
                "${entries.size - done.size - failed.size} waiting or running, ${failed.size} failed",
        )
        failed.mapNotNull { it.error }.map { scrubbed(it, 120) }.distinct().take(3).forEach { lines += "Download error: $it" }
        val outcomes = accuracy.data.first().outcomes
        val checked = outcomes.values.sumOf { it.n }
        val overall = overallProfile(outcomes)
        lines += if (overall == null) {
            "Time left: still learning ($checked checked)"
        } else {
            "Time left: off by about ${overall.first}% (${overall.second}), $checked checked"
        }
        return ReportSection("Data", lines)
    }

    private fun problemSection(now: Long, includeServer: Boolean): ReportSection {
        val lines = mutableListOf<String>()
        val host = serverHost(sessions.current?.serverUrl)
        fun clean(text: String) = cleanServer(text, host, includeServer)
        problems.lastCrash()?.let { crash ->
            lines += "Last crash: ${ago(now - crash.at)}, in version ${crash.build}"
            lines += clean(crash.text).lines().map { "    $it" }
        }
        for (exit in recentExits()) {
            val detail = scrubbed(exit.description.orEmpty(), 80).let { if (it.isBlank()) "" else " ($it)" }
            lines += "Ended by the system: ${ago(now - exit.timestamp)}, ${exitName(exit.reason)}$detail"
        }
        for (problem in problems.recent().asReversed()) {
            val times = if (problem.count > 1) " (x${problem.count})" else ""
            lines += "Request problem: ${clean(problem.text)}$times, ${ago(now - problem.at)}"
        }
        if (lines.isEmpty()) lines += "Nothing recorded: no crash and no failed request since the app started."
        return ReportSection("Problems", lines)
    }

    private fun recentExits(): List<ApplicationExitInfo> = runCatching {
        context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, EXITS)
            .filter { it.reason in WORTH_NOTING }
    }.getOrDefault(emptyList())

    private fun exitName(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
        ApplicationExitInfo.REASON_ANR -> "not responding"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "out of memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much resource use"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
        ApplicationExitInfo.REASON_SIGNALED -> "killed by a signal"
        else -> "reason $reason"
    }

    private fun Boolean.state() = if (this) "on" else "off"

    private companion object {
        const val MB = 1024 * 1024L
        const val REPLY_WAIT_MS = 6_000L
        const val EXITS = 8
        val WORTH_NOTING = setOf(
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_LOW_MEMORY, ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE, ApplicationExitInfo.REASON_SIGNALED,
        )
    }
}
