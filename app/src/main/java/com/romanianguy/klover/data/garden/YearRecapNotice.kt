package com.romanianguy.klover.data.garden

import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.AccountStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.time.LocalDate
import java.time.Month

const val NOTICE_MS = 24L * 60 * 60 * 1000

// the weeks when the year's recap is announced: from Dec 20 through January
fun recapSeason(today: LocalDate): Boolean =
    today.month == Month.JANUARY || (today.month == Month.DECEMBER && today.dayOfMonth >= 20)

// shown from the first time it is seen until a day later
fun noticeOpen(firstSeen: Long?, now: Long): Boolean = firstSeen == null || now - firstSeen < NOTICE_MS

// when the announcement of each year's recap was first shown on Home, so its day starts when the person opens the app
class YearRecapNotice(storage: AccountStorage, scope: CoroutineScope) {
    private val store = AccountStore(
        storage,
        "year-recap.json",
        MapSerializer(Int.serializer(), Long.serializer()),
        emptyMap(),
        scope,
    )
    val firstSeen: StateFlow<Map<Int, Long>> = store.data

    fun markSeen(year: Int, now: Long = System.currentTimeMillis()) {
        store.update { if (year in it) it else it + (year to now) }
    }
}
