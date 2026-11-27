package com.romanianguy.klover.ui.reader.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.romanianguy.klover.ui.common.Loadable
import com.romanianguy.klover.ui.common.loadable
import com.romanianguy.klover.ui.reader.ReaderViewModel
import kotlin.math.abs

@Stable
internal class BookPosition(val sections: Int, private val sectionState: MutableIntState) {
    var section by sectionState
    var screen by mutableIntStateOf(0)
    var screens by mutableIntStateOf(1)

    // where the next section opens, as a share of its screens (1 = the last one, when going back)
    var resumeAt = 0f

    // a position in the text of the section to open at instead of resumeAt, -1 for none
    var resumeSpeech = -1

    // the place another device left the section at, as a path in the page. It is looked up once the section's text is
    // parsed, and wins over resumeSpeech when it is found
    var resumeScroll: String? = null

    // the text of the section on show as the page has it, so a spoken position maps to a screen
    var text by mutableStateOf("")
    var textReady by mutableStateOf(false)

    val atEnd: Boolean get() = section >= sections - 1 && screen >= screens - 1

    fun open(target: Int, fraction: Float) {
        resumeAt = fraction
        resumeSpeech = -1
        resumeScroll = null
        section = target.coerceIn(0, sections - 1)
    }
}

@Composable
internal fun rememberBookPosition(
    chapterId: Int,
    sections: Int,
    startSection: Int,
    startFraction: Float,
    startSpeech: Int,
    startScroll: String?,
): BookPosition {
    val start = startSection.coerceIn(0, sections - 1)
    val section = rememberSaveable(chapterId) { mutableIntStateOf(start) }
    return remember(chapterId, sections) {
        BookPosition(sections, section).also {
            if (section.intValue == start) {
                it.resumeAt = startFraction
                it.resumeSpeech = startSpeech
                it.resumeScroll = startScroll
            }
        }
    }
}

// the text of the book's sections as the server sends it. The sections next to the one being read are fetched ahead, so
// turning into one doesn't wait for the server
@Stable
internal class SectionFeed(private val viewModel: ReaderViewModel, private val sections: Int) {
    var html by mutableStateOf<Loadable<String>>(Loadable.Loading)
        private set

    var htmlSection by mutableIntStateOf(-1)
        private set

    var attempts by mutableIntStateOf(0)
        private set

    private val fetched = HashMap<Int, String>()

    val loading: Boolean get() = html is Loadable.Loading
    val failed: Boolean get() = html is Loadable.Failed

    fun retry() {
        attempts++
    }

    suspend fun load(section: Int) {
        val ahead = fetched[section]
        if (ahead != null) {
            html = Loadable.Ready(ahead)
            htmlSection = section
            return
        }
        html = Loadable.Loading
        val loaded = loadable { viewModel.bookSection(section) }
        (loaded as? Loadable.Ready)?.let { fetched[section] = it.value }
        html = loaded
        htmlSection = section
    }

    suspend fun text(n: Int): String? {
        fetched[n]?.let { return it }
        val loaded = loadable { viewModel.bookSection(n) } as? Loadable.Ready ?: return null
        fetched[n] = loaded.value
        return loaded.value
    }

    suspend fun prefetch(around: Int) {
        for (n in listOf(around + 1, around - 1)) {
            if (n in 0 until sections) text(n)
        }
        while (fetched.size > KEPT) {
            val far = fetched.keys.maxByOrNull { abs(it - around) } ?: break
            if (abs(far - around) <= 1) break
            fetched.remove(far)
        }
    }

    private companion object {
        const val KEPT = 4
    }
}

@Composable
internal fun rememberSectionFeed(viewModel: ReaderViewModel, position: BookPosition): SectionFeed {
    val feed = remember(position) { SectionFeed(viewModel, position.sections) }
    LaunchedEffect(position.section, feed.attempts) { feed.load(position.section) }
    return feed
}
