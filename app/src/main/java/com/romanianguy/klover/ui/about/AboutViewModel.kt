package com.romanianguy.klover.ui.about

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.romanianguy.klover.data.diagnostics.DiagnosticsCollector
import com.romanianguy.klover.data.downloads.DownloadManager
import com.romanianguy.klover.data.network.KavitaApi
import com.romanianguy.klover.data.session.Session
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.update.CheckResult
import com.romanianguy.klover.data.update.UpdateChecker
import com.romanianguy.klover.data.update.UpdateInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class AboutUi(
    val session: Session? = null,
    // `null` while asking; blank when the server could not be asked
    val serverVersion: String? = null,
    val downloadChapters: Int = 0,
    val downloadBytes: Long = 0,
    val checking: Boolean = false,
    val checkResult: CheckResult? = null,
)

// the report on screen: `text` is null while the first one is being gathered; `refreshing` is true while a new one replaces
// the text that is still shown
data class ReportUi(val text: String? = null, val includeServer: Boolean = false, val refreshing: Boolean = false)

private const val MIN_CHECK_MS = 900L

class AboutViewModel(
    private val sessions: SessionManager,
    private val api: KavitaApi,
    private val downloads: DownloadManager,
    private val updates: UpdateChecker,
    private val diagnostics: DiagnosticsCollector,
) : ViewModel() {
    private val _state = MutableStateFlow(AboutUi(session = sessions.current))
    val state: StateFlow<AboutUi> = _state
    val announcement: StateFlow<UpdateInfo?> = updates.announcement

    private val _report = MutableStateFlow<ReportUi?>(null)
    val report: StateFlow<ReportUi?> = _report
    private var gathering: Job? = null

    fun openReport(includeServer: Boolean = false) {
        gathering?.cancel()
        val kept = _report.value?.text
        _report.value = ReportUi(text = kept, includeServer = includeServer, refreshing = kept != null)
        gathering = viewModelScope.launch {
            val text = diagnostics.collect(includeServer)
            _report.value = ReportUi(text, includeServer)
        }
    }

    fun closeReport() {
        gathering?.cancel()
        _report.value = null
    }

    fun checkForUpdate() {
        if (_state.value.checking) return
        _state.value = _state.value.copy(checking = true)
        updates.clearSkip()
        viewModelScope.launch {
            // an answer in a few milliseconds would only flicker; the spinner stays long enough to be seen
            val started = System.currentTimeMillis()
            val result = updates.check()
            delay((MIN_CHECK_MS - (System.currentTimeMillis() - started)).coerceAtLeast(0))
            _state.value = _state.value.copy(checking = false, checkResult = result)
        }
    }

    init {
        viewModelScope.launch {
            val version = runCatching { api.serverInfo().kavitaVersion.orEmpty() }.getOrDefault("")
            _state.value = _state.value.copy(serverVersion = version)
        }
        viewModelScope.launch {
            downloads.entries.collect { list ->
                val done = list.filter { it.isCompleted }
                _state.value = _state.value.copy(downloadChapters = done.size, downloadBytes = done.sumOf { it.bytes })
            }
        }
    }
}
