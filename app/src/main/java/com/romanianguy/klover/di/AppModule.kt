package com.romanianguy.klover.di

import com.romanianguy.klover.BuildConfig
import com.romanianguy.klover.data.backup.BackupManager
import com.romanianguy.klover.data.chapters.InnerReadMarks
import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.diagnostics.DiagnosticsCollector
import com.romanianguy.klover.data.diagnostics.ProblemLog
import com.romanianguy.klover.data.downloads.DownloadFolders
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.files.PdfCache
import com.romanianguy.klover.data.garden.BadgeWatcher
import com.romanianguy.klover.data.garden.YearRecapNotice
import com.romanianguy.klover.data.history.BookPlaces
import com.romanianguy.klover.data.history.Bookmarks
import com.romanianguy.klover.data.history.Highlights
import com.romanianguy.klover.data.history.LastReadStore
import com.romanianguy.klover.data.history.ReadingHistory
import com.romanianguy.klover.data.lookup.ChapterLookup
import com.romanianguy.klover.data.lookup.VolumeCovers
import com.romanianguy.klover.data.marks.MarkKind
import com.romanianguy.klover.data.marks.MarkQueue
import com.romanianguy.klover.data.marks.PendingProgress
import com.romanianguy.klover.data.marks.ProgressQueue
import com.romanianguy.klover.data.marks.PendingMark
import com.romanianguy.klover.data.network.KavitaApi
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.data.network.buildKavitaApi
import com.romanianguy.klover.data.network.buildKavitaClient
import com.romanianguy.klover.data.notify.DownloadNotices
import com.romanianguy.klover.data.notify.NewChapters
import com.romanianguy.klover.data.notify.Notifier
import com.romanianguy.klover.data.prefs.CustomFonts
import com.romanianguy.klover.data.prefs.SeriesReaderStore
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.profiles.ProfileStore
import com.romanianguy.klover.data.repo.AuthRepository
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.repo.ReaderRepository
import com.romanianguy.klover.data.servers.Connections
import com.romanianguy.klover.data.servers.MergeStore
import com.romanianguy.klover.data.servers.MirrorQueue
import com.romanianguy.klover.data.servers.ProgressMirror
import com.romanianguy.klover.data.tracking.AniListApi
import com.romanianguy.klover.data.tracking.Tracker
import com.romanianguy.klover.data.servers.SeriesServers
import com.romanianguy.klover.data.servers.SharedStats
import com.romanianguy.klover.data.servers.Twins
import com.romanianguy.klover.data.session.AccountFiles
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import com.romanianguy.klover.data.session.SecretBox
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.session.SessionState
import com.romanianguy.klover.data.stats.ReadingAccuracy
import com.romanianguy.klover.data.stats.ReadingPace
import com.romanianguy.klover.data.stats.ReadingStats
import com.romanianguy.klover.data.update.UpdateChecker
import com.romanianguy.klover.ui.about.AboutViewModel
import com.romanianguy.klover.ui.downloads.DownloadsViewModel
import com.romanianguy.klover.ui.home.HomeViewModel
import com.romanianguy.klover.ui.library.LibraryViewModel
import com.romanianguy.klover.ui.library.MergedLibraryViewModel
import com.romanianguy.klover.ui.login.LoginViewModel
import com.romanianguy.klover.ui.reader.ReaderArgs
import com.romanianguy.klover.ui.reader.ReaderViewModel
import com.romanianguy.klover.ui.reader.book.sectionTextLength
import com.romanianguy.klover.ui.series.SeriesViewModel
import com.romanianguy.klover.ui.series.TrackViewModel
import com.romanianguy.klover.ui.settings.SettingsViewModel
import com.romanianguy.klover.widget.WidgetUpdater
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.OkHttpClient
import org.koin.android.ext.koin.androidApplication
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.module

val appModule = module {
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { SessionManager(androidContext(), get()) }
    single { SettingsStore(androidContext(), get<AccountStorage>(), get()) }
    single {
        val sessions = get<SessionManager>()
        val box = SecretBox()
        ProfileStore(
            file = File(androidContext().filesDir, "profiles/profiles.json"),
            photoDir = File(androidContext().filesDir, "profiles/photos"),
            scope = get(),
            session = sessions.state.map { (it as? SessionState.SignedIn)?.session },
            signIn = { sessions.signIn(it) },
            seal = box::encrypt,
            unseal = box::decrypt,
        )
    }
    single {
        MergeStore(
            file = File(androidContext().filesDir, "profiles/merges.json"),
            scope = get(),
            profileKeys = get<ProfileStore>().profiles.map { list -> list.map { it.key }.toSet() },
        )
    }
    single { SeriesReaderStore(androidContext(), get<AccountStorage>(), get()) }

    single { ProblemLog(File(androidContext().filesDir, "diagnostics")) }
    single<OkHttpClient> { buildKavitaClient(get<SessionManager>(), get()) }
    single { DiagnosticsCollector(androidContext(), get(), get(), get(), get(), get(), get()) }
    single<KavitaApi> { buildKavitaApi(get()) }
    single { ServerUrls { get<SessionManager>().current } }

    single { AuthRepository(get(), get()) }
    single { Connections(get(), get(), get<LibraryRepository>(), get<ReaderRepository>(), get()) }
    single {
        val merges = get<MergeStore>()
        val connections = get<Connections>()
        ProgressMirror(
            scope = get(),
            activeKey = { get<ProfileStore>().activeKey.value },
            mergedWith = { key -> merges.groupOf(key)?.keys.orEmpty().filter { it != key } },
            source = connections::source,
            twins = get(),
            queue = MirrorQueue(File(androidContext().filesDir, "profiles/mirror-pending.json")),
        )
    }
    single { Twins(get<Connections>()::source) }
    single {
        val merges = get<MergeStore>()
        val profiles = get<ProfileStore>()
        fun profile(key: String) = profiles.profiles.value.firstOrNull { it.key == key }
        SeriesServers(
            activeKey = { profiles.activeKey.value },
            mergedWith = { key -> merges.groupOf(key)?.keys.orEmpty().filter { it != key } },
            kindOf = { key -> profile(key)?.kind },
            hostOf = { key -> profile(key)?.serverUrl.orEmpty().removePrefix("https://").removePrefix("http://") },
            twins = get(),
        )
    }
    single { LibraryRepository(get()) }
    single { ReaderRepository(get()) }
    single {
        val storage = get<AccountStorage>()
        val repo = get<LibraryRepository>()
        MarkQueue(
            store = AccountStore(
                storage, "pending-marks.json",
                ListSerializer(PendingMark.serializer()),
                emptyList(), get(),
            ),
            scope = get(),
            enabled = { get<SettingsStore>().settings.first().queueMarks },
            accountKey = { storage.key.value },
            send = { m ->
                when (m.kind) {
                    MarkKind.Series -> repo.markSeries(m.seriesId, m.read)
                    MarkKind.Volume -> repo.markVolume(m.seriesId, m.id, m.read)
                    MarkKind.Chapter -> repo.markChapter(m.seriesId, m.id, m.read)
                }
            },
        )
    }
    single {
        val storage = get<AccountStorage>()
        val repo = get<ReaderRepository>()
        ProgressQueue(
            store = AccountStore(
                storage, "pending-progress.json",
                ListSerializer(PendingProgress.serializer()),
                emptyList(), get(),
            ),
            scope = get(),
            accountKey = { storage.key.value },
            send = { repo.saveProgress(it) },
        )
    }
    // public catalogues are asked through a client of their own: it never carries the Kavita sign-in
    single(named("public")) {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }
    single { ChapterLookup(get(named("public")), File(androidContext().cacheDir, "lookup")) }
    single { VolumeCovers(get(named("public")), File(androidContext().cacheDir, "lookup")) }
    single { AniListApi(get(named("public"))) }
    single { Tracker(get(), get(), get()) }
    single {
        UpdateChecker(
            get(named("public")),
            BuildConfig.UPDATE_URL,
            BuildConfig.VERSION_NAME,
            File(androidContext().filesDir, "update.json"),
        )
    }
    single { PdfCache(get(), File(androidContext().cacheDir, "pdf")) }
    single<AccountStorage> {
        val merges = get<MergeStore>()
        AccountFiles(File(androidContext().filesDir, "stats"), get(), get(), merges).also { merges.listener = SharedStats(it) }
    }
    single { ReadingStats(get(), get()) }
    single { YearRecapNotice(get(), get()) }
    single { LastReadStore(get(), get()) }
    single { CoverBitmaps(androidContext(), get()) }
    single { WidgetUpdater(androidContext(), get(), get(), get(), get(), get(), get(), get()) }
    single { Notifier(androidContext()) }
    single { NewChapters(get(), get(), get(), get(), get(), get(), get()) }
    single { DownloadNotices(get(), get(), get(), get(), get()) }
    single { ReadingHistory(get(), get()) }
    single { Bookmarks(get(), get()) }
    single { BookPlaces(get(), get()) }
    single { Highlights(get(), get()) }
    single { CustomFonts(File(androidContext().filesDir, "fonts")) }
    single {
        BadgeWatcher(
            store = AccountStore(
                get<AccountStorage>(), "badges.json",
                ListSerializer(kotlinx.serialization.serializer<String>()),
                emptyList(), get(),
            ),
            history = get<ReadingHistory>().entries,
            days = get<ReadingStats>().days,
            settings = get<SettingsStore>().settings,
            accountKey = get<AccountStorage>().key,
            scope = get(),
        )
    }
    single { ReadingPace(get(), get()) }
    single { ReadingAccuracy(get(), get()) }
    single { InnerReadMarks(get(), get()) }
    single {
        BackupManager(
            accounts = get<AccountStorage>(),
            settings = get(),
            series = get(),
            profiles = get(),
            appVersion = BuildConfig.VERSION_NAME,
            ensure = listOf(
                get<ReadingStats>(), get<LastReadStore>(), get<ReadingHistory>(), get<Bookmarks>(), get<BadgeWatcher>(),
                get<ReadingPace>(), get<ReadingAccuracy>(), get<InnerReadMarks>(), get<BookPlaces>(), get<Highlights>(),
            ),
        )
    }
    single { DownloadFolders(File(androidContext().filesDir, "downloads")) }
    single { DownloadManager(androidContext(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), ::sectionTextLength) }

    viewModel { LoginViewModel(get(), get()) }
    viewModel { HomeViewModel(get(), get()) }
    viewModel { params -> LibraryViewModel(get(), params.getOrNull<Boolean>() ?: false, get(), get()) }
    viewModel { params -> TrackViewModel(params.get(), get()) }
    viewModel { params -> SeriesViewModel(params.get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { params ->
        ReaderViewModel(
            params.get<ReaderArgs>(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            get(), get(), get(), lazy { get<Tracker>() },
        )
    }
    viewModel { params -> MergedLibraryViewModel(params.getOrNull<Boolean>() ?: false, get(), get(), get(), get()) }
    viewModel { DownloadsViewModel(get(), get()) }
    viewModel { AboutViewModel(get(), get(), get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get(), androidApplication(), get(), get()) }
}
