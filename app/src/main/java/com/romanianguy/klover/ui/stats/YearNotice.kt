package com.romanianguy.klover.ui.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.romanianguy.klover.data.garden.NOTICE_MS
import com.romanianguy.klover.data.garden.YearRecap
import com.romanianguy.klover.data.garden.YearRecapNotice
import com.romanianguy.klover.data.garden.noticeOpen
import com.romanianguy.klover.data.garden.recapSeason
import com.romanianguy.klover.data.garden.recapYear
import com.romanianguy.klover.data.garden.yearRecapOf
import com.romanianguy.klover.data.history.ReadingHistory
import com.romanianguy.klover.data.stats.ReadingStats
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import java.time.LocalDate

// the year's recap while it is being announced on Home, else null; its day starts when Home first shows it
@Composable
fun rememberYearNotice(): YearRecap? {
    val notice = koinInject<YearRecapNotice>()
    val days by koinInject<ReadingStats>().days.collectAsStateWithLifecycle()
    val history by koinInject<ReadingHistory>().entries.collectAsStateWithLifecycle()
    val seen by notice.firstSeen.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val year = recapYear(days, today)
    val recap = remember(days, history, year) { yearRecapOf(days, history, year) }
    val announced = recapSeason(today) && recap.hasData

    LaunchedEffect(announced, year) { if (announced) notice.markSeen(year) }

    val first = seen[year]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(first, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            now = System.currentTimeMillis()
            val left = (first ?: return@repeatOnLifecycle) + NOTICE_MS - now
            if (left > 0) {
                delay(left)
                now = System.currentTimeMillis()
            }
        }
    }
    return recap.takeIf { announced && noticeOpen(first, now) }
}
