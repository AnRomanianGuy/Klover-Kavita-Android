package com.romanianguy.klover.ui.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// how much of the window height a sheet's content may take
private const val MAX_CONTENT_SHARE = 0.75f

// a bottom sheet that opens on the right page in book posture, so it's never across the fold
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden),
    content: @Composable ColumnScope.() -> Unit,
) {
    val hinge = rememberBookHinge()
    val density = LocalDensity.current
    val window = LocalWindowInfo.current.containerSize
    // Once dragged open, a sheet as tall as the window sits flush with the top and its presses arrive already consumed, so
    // nothing inside could be tapped. Narrow sheets (book posture, the cover screen) wrap into more rows and get that tall,
    // so the content is capped
    val limit: Dp = with(density) { (window.height * MAX_CONTENT_SHARE).toDp() }
    val capped: @Composable ColumnScope.() -> Unit = { Column(Modifier.heightIn(max = limit)) { content() } }
    if (hinge == null) {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            sheetState = sheetState,
            content = capped,
        )
        return
    }
    // the sheet is centred in the window, so it moves by half the page offset to sit on the right page
    val rightStart = hinge.right
    val rightWidth: Dp = with(density) { (window.width - rightStart).coerceAtLeast(0f).toDp() }
    val shift: Dp = with(density) { (rightStart / 2f).toDp() }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.offset(x = shift),
        sheetState = sheetState,
        sheetMaxWidth = rightWidth.coerceAtLeast(320.dp),
        content = capped,
    )
}
