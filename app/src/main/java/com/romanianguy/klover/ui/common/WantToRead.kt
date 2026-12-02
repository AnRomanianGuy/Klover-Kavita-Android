package com.romanianguy.klover.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.romanianguy.klover.data.repo.LibraryRepository
import com.romanianguy.klover.data.servers.ProgressMirror
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Immutable
class WantToReadControl(
    val load: suspend () -> Boolean?,
    val set: (add: Boolean) -> Unit,
)

// runs on the app scope so changes finish even if the screen is left; onChanged lets the caller refresh
@Composable
fun rememberWantToReadControls(
    onChanged: (seriesId: Int, added: Boolean) -> Unit = { _, _ -> },
): (seriesId: Int) -> WantToReadControl {
    val repo = koinInject<LibraryRepository>()
    val scope = koinInject<CoroutineScope>()
    val mirror = koinInject<ProgressMirror>()
    val callback = rememberUpdatedState(onChanged)
    return remember(repo, scope, mirror) {
        { seriesId ->
            WantToReadControl(
                load = { runCatching { repo.isWantToRead(seriesId) }.getOrNull() },
                set = { add ->
                    scope.launch {
                        if (runCatching { repo.setWantToRead(seriesId, add) }.isSuccess) {
                            callback.value(seriesId, add)
                            // a merged profile has the same shelf on every server
                            runCatching { repo.series(seriesId).displayName() }.getOrNull()
                                ?.let { mirror.noteWantToRead(seriesId.toString(), it, add) }
                        }
                    }
                },
            )
        }
    }
}
