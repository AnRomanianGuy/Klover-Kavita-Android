package com.romanianguy.klover.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.BRIGHTNESS_RANGE
import com.romanianguy.klover.data.prefs.CONTRAST_RANGE
import com.romanianguy.klover.ui.common.KloverSlider
import com.romanianguy.klover.ui.common.KloverSwitch

// what the page image section of the reader settings needs: the current look, how to change it and how to put it back
internal class ImageControls(
    val look: ImageTreatment,
    val onChange: (ImageTreatment) -> Unit,
    val onReset: () -> Unit,
)

private const val STEP = 5

// null for a book, which has no pictures of pages to trim or stretch
internal fun imageControls(viewModel: ReaderViewModel, prefs: AppSettings, source: PageSource): ImageControls? =
    if (source !is ImagePageSource && source !is PdfPageSource) {
        null
    } else {
        ImageControls(
            ImageTreatment(prefs.imageTrim, prefs.imageAutoContrast, prefs.imageContrast, prefs.imageBrightness),
            viewModel::setImageLook,
            viewModel::resetImageLook,
        )
    }

// trimming and auto contrast change the decoded page, so only the paged reader has them; the touch-up is for both
@Composable
internal fun ImageSection(controls: ImageControls, paged: Boolean) {
    val look = controls.look
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.reader_image_title), style = MaterialTheme.typography.titleSmall)
        if (paged) {
            ImageSwitch(R.string.reader_image_trim, R.string.reader_image_trim_hint, look.trim) {
                controls.onChange(look.copy(trim = it))
            }
            ImageSwitch(R.string.reader_image_auto, R.string.reader_image_auto_hint, look.auto) {
                controls.onChange(look.copy(auto = it))
            }
        }
        ImageSlider(R.string.reader_image_contrast, look.contrast, CONTRAST_RANGE) {
            controls.onChange(look.copy(contrast = it))
        }
        ImageSlider(R.string.reader_image_brightness, look.brightness, BRIGHTNESS_RANGE) {
            controls.onChange(look.copy(brightness = it))
        }
        TextButton(onClick = controls.onReset) { Text(stringResource(R.string.reader_image_reset)) }
    }
}

@Composable
private fun ImageSwitch(title: Int, hint: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        KloverSwitch(checked = checked, onCheckedChange = onChange)
    }
}

// in steps of five percent, so dragging saves a handful of times and not on every pixel
@Composable
private fun ImageSlider(title: Int, value: Int, range: Int, onChange: (Int) -> Unit) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(
                if (value > 0) "+$value%" else "$value%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        KloverSlider(
            value = value.toFloat(),
            onValueChange = { onChange((it / STEP).toInt() * STEP) },
            valueRange = -range.toFloat()..range.toFloat(),
            steps = 2 * range / STEP - 1,
        )
    }
}
