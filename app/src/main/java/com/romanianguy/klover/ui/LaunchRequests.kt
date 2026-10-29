package com.romanianguy.klover.ui

import kotlinx.coroutines.flow.MutableStateFlow

// what a shortcut, a widget or a notification asked the app to open once it is up
object LaunchRequests {
    sealed interface Request {
        val account: String
    }

    data class Continue(val chapterId: Int, override val account: String) : Request

    data class OpenSeries(val seriesId: Int, override val account: String) : Request

    val pending = MutableStateFlow<Request?>(null)
}
