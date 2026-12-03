package com.romanianguy.klover

import android.app.Application
import android.os.Process
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.romanianguy.klover.data.diagnostics.ProblemLog
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.garden.BadgeWatcher
import com.romanianguy.klover.data.history.ContinueShortcut
import com.romanianguy.klover.data.history.LastReadStore
import com.romanianguy.klover.data.marks.MarkQueue
import com.romanianguy.klover.data.marks.ProgressQueue
import com.romanianguy.klover.data.servers.ProgressMirror
import com.romanianguy.klover.data.tracking.Tracker
import com.romanianguy.klover.data.notify.AppVisibility
import com.romanianguy.klover.data.notify.DownloadNotices
import com.romanianguy.klover.data.notify.NewChapterJob
import com.romanianguy.klover.data.notify.NewChapters
import com.romanianguy.klover.data.notify.Notifier
import com.romanianguy.klover.data.prefs.SeriesReaderStore
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.stats.ReadingAccuracy
import com.romanianguy.klover.data.stats.ReadingPace
import com.romanianguy.klover.data.stats.ReadingStats
import com.romanianguy.klover.di.appModule
import com.romanianguy.klover.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class KloverApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@KloverApp)
            modules(appModule)
        }
        keepCrashes()
        registerActivityLifecycleCallbacks(AppVisibility)
        // only the container is built here, on the thread the first window waits for; the stores, watchers and download manager
        // take a good part of a second, so they're created off the main thread
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            startServices()
        }, "klover-startup").start()
    }

    // the crash goes into a local file for the diagnostic report, then on to the system as before
    private fun keepCrashes() {
        val log = get<ProblemLog>()
        val build = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log.recordCrash(thread, error, build)
            previous?.uncaughtException(thread, error)
        }
    }

    private fun startServices() {
        get<SettingsStore>()
        get<SessionManager>()
        // created early (not on first use) so interrupted downloads pick up again as soon as the app starts
        get<DownloadManager>().sweepRead()
        // created at once so data from before accounts goes to whichever account signs in first
        get<ProfileStore>() // follows the signed-in account from the start
        // the launcher's long-press "Continue" follows the last chapter opened by the signed-in account
        val lastRead = get<LastReadStore>()
        val accounts = get<AccountStorage>()
        val scope = get<CoroutineScope>()
        scope.launch {
            combine(lastRead.data, accounts.key) { last, key -> last to key }
                .collect { (last, key) -> ContinueShortcut.update(this@KloverApp, last, key) }
        }
        get<BadgeWatcher>() // watches for badges from the start
        get<WidgetUpdater>().start() // keeps the home screen widgets up to date
        startNotifications(scope)
        get<ReadingStats>()
        // marks kept for later start going out at once, and again whenever the network comes back
        val marks = get<MarkQueue>()
        val progress = get<ProgressQueue>()
        val mirror = get<ProgressMirror>()
        // the one Tracker is only made where tracking is built in, so the F-Droid build never starts it
        val tracker = if (BuildConfig.TRACKING) get<Tracker>() else null
        scope.launch {
            get<DownloadManager>().network.map { it.online }.distinctUntilChanged().filter { it }.collect {
                marks.nudge()
                progress.nudge()
                mirror.nudge()
                tracker?.nudge()
            }
        }
        get<ReadingPace>()
        get<ReadingAccuracy>()
        get<SeriesReaderStore>() // moves the choices from before accounts to the first account
    }

    // The check runs while the setting is on; turning it on starts from how the shelf is now, so nothing old is announced.
    // Settings are per account: until one is known the flow only has defaults, and acting on those would cancel the job at every start
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startNotifications(scope: CoroutineScope) {
        get<Notifier>().createChannels()
        get<DownloadNotices>().start()
        val checker = get<NewChapters>()
        val settings = get<SettingsStore>()
        scope.launch {
            var started = false
            get<AccountStorage>().key.filterNotNull()
                .flatMapLatest { settings.settings.map { it.notifyNewChapters } }
                .distinctUntilChanged()
                .collect { on ->
                    if (on) {
                        NewChapterJob.schedule(this@KloverApp)
                        if (started) checker.check()
                    } else {
                        NewChapterJob.cancel(this@KloverApp)
                        if (started) checker.forget()
                    }
                    started = true
                }
        }
    }

    // covers load through the same OkHttp client as the API so they share the session and its auth
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val client = get<OkHttpClient>()
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
                add(SvgDecoder.Factory())
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .crossfade(true)
            .build()
    }
}
