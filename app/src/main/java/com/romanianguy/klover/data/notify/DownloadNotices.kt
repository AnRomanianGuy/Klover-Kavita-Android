package com.romanianguy.klover.data.notify

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.romanianguy.klover.data.downloads.DownloadEntry
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.downloads.DownloadState
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.session.AccountStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

// whether any screen of the app is showing; a notice about something the person is looking at is only noise
object AppVisibility : Application.ActivityLifecycleCallbacks {
    @Volatile
    private var started = 0

    val visible: Boolean get() = started > 0

    override fun onActivityStarted(activity: Activity) {
        started++
    }

    override fun onActivityStopped(activity: Activity) {
        started = (started - 1).coerceAtLeast(0)
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}

// A series is one batch: it opens when one of its chapters starts waiting or running, and closes when nothing of it is
// left to do. The notice says how it went. Smart downloads that the person did not ask for, and downloads made in
// incognito, are never announced
class DownloadNotices(
    private val manager: DownloadManager,
    private val settings: SettingsStore,
    private val accounts: AccountStorage,
    private val notifier: Notifier,
    private val scope: CoroutineScope,
) {
    private class Batch(var name: String) {
        val chapters = HashSet<Int>()
        var asked = false
        var hidden = false
    }

    private val batches = HashMap<Int, Batch>()

    fun start() {
        scope.launch { manager.entries.collect { onEntries(it) } }
    }

    private suspend fun onEntries(entries: List<DownloadEntry>) {
        val bySeries = entries.groupBy { it.seriesId }
        batches.keys.retainAll(bySeries.keys)
        for ((seriesId, list) in bySeries) {
            val working = list.filter { it.state == DownloadState.Queued || it.state == DownloadState.Running }
            if (working.isNotEmpty()) {
                val batch = batches.getOrPut(seriesId) { Batch(working.first().seriesName) }
                working.forEach { batch.chapters += it.chapterId }
                batch.asked = batch.asked || working.any { !it.auto }
                batch.hidden = batch.hidden || working.any { it.incognito }
            } else if (list.none { it.state == DownloadState.Paused }) {
                val batch = batches.remove(seriesId) ?: continue
                finish(seriesId, batch, list)
            }
        }
    }

    private suspend fun finish(seriesId: Int, batch: Batch, list: List<DownloadEntry>) {
        if (!batch.asked || batch.hidden || AppVisibility.visible) return
        val mine = list.filter { it.chapterId in batch.chapters }
        val downloaded = mine.count { it.state == DownloadState.Completed }
        val failed = mine.count { it.state == DownloadState.Failed }
        if (downloaded + failed == 0 || !settings.settings.first().notifyDownloads) return
        val account = accounts.key.value ?: return
        notifier.downloadFinished(seriesId, batch.name, downloaded, failed, account)
    }
}
