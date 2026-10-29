package com.romanianguy.klover.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.romanianguy.klover.R
import com.romanianguy.klover.data.prefs.Accent
import com.romanianguy.klover.data.prefs.AppFont
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.ContrastLevel
import com.romanianguy.klover.data.prefs.CornerStyle
import com.romanianguy.klover.data.prefs.CoverSize
import com.romanianguy.klover.data.prefs.GridSpacing
import com.romanianguy.klover.data.prefs.MotionStyle
import com.romanianguy.klover.data.prefs.NavLabels
import com.romanianguy.klover.data.prefs.PrefKeys
import com.romanianguy.klover.data.prefs.StartTab
import com.romanianguy.klover.data.prefs.TextScale
import com.romanianguy.klover.data.prefs.ThemeMode
import com.romanianguy.klover.data.repo.LibrarySort
import com.romanianguy.klover.ui.common.ConnectedChoiceGroup
import com.romanianguy.klover.ui.common.reveal
import com.romanianguy.klover.ui.theme.accentColorScheme
import com.romanianguy.klover.ui.theme.hueSeed
import com.romanianguy.klover.ui.theme.isAppDark

@Composable
internal fun AppearanceTab(settings: AppSettings, vm: SettingsViewModel) {
    ThemeGroup(settings, vm)
    LookGroup(settings, vm)
    LibraryGroup(settings, vm)
    HomeGroup(settings, vm)
    FeelGroup(settings, vm)
}

@Composable
private fun ThemeGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_theme, Modifier.reveal(0)) {
        ChoiceSetting(null) {
            ConnectedChoiceGroup(ThemeMode.entries, settings.themeMode, { vm.setEnum(PrefKeys.THEME, it) }) {
                Text(stringResource(it.labelRes()))
            }
        }
        ChoiceSetting(R.string.settings_accent) {
            AccentSwatches(settings, onSelect = { vm.setEnum(PrefKeys.ACCENT, it) })
        }
        if (settings.accent == Accent.Custom) {
            HueSetting(settings.accentHue) { vm.set(PrefKeys.ACCENT_HUE, it) }
        }
        ChoiceSetting(R.string.settings_contrast) {
            ConnectedChoiceGroup(ContrastLevel.entries, settings.contrast, { vm.setEnum(PrefKeys.CONTRAST, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        SwitchSetting(
            title = R.string.settings_amoled,
            hint = R.string.settings_amoled_hint,
            checked = settings.amoled,
            onChange = { vm.set(PrefKeys.AMOLED, it) },
        )
    }
}

@Composable
private fun LookGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_look, Modifier.reveal(1)) {
        ChoiceSetting(R.string.settings_corners) {
            ConnectedChoiceGroup(CornerStyle.entries, settings.cornerStyle, { vm.setEnum(PrefKeys.CORNER_STYLE, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.settings_font) {
            ConnectedChoiceGroup(AppFont.entries, settings.appFont, { vm.setEnum(PrefKeys.APP_FONT, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        ChoiceSetting(R.string.settings_text_size) {
            ConnectedChoiceGroup(TextScale.entries, settings.textScale, { vm.setEnum(PrefKeys.TEXT_SCALE, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        SwitchSetting(
            title = R.string.settings_seasonal,
            hint = R.string.settings_seasonal_hint,
            checked = settings.seasonalEvents,
            onChange = { vm.set(PrefKeys.SEASONAL_EVENTS, it) },
        )
        ChoiceSetting(R.string.settings_nav_labels) {
            ConnectedChoiceGroup(NavLabels.entries, settings.navLabels, { vm.setEnum(PrefKeys.NAV_LABELS, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
    }
}

@Composable
private fun LibraryGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_library_section, Modifier.reveal(2)) {
        ChoiceSetting(R.string.settings_cover_size) {
            ConnectedChoiceGroup(CoverSize.entries, settings.coverSize, { vm.setEnum(PrefKeys.COVER_SIZE, it) }) {
                Text(stringResource(it.labelRes()))
            }
        }
        SwitchSetting(
            title = R.string.settings_show_progress,
            hint = R.string.settings_show_progress_hint,
            checked = settings.showProgress,
            onChange = { vm.set(PrefKeys.SHOW_PROGRESS, it) },
        )
        ChoiceSetting(R.string.settings_grid_spacing) {
            ConnectedChoiceGroup(GridSpacing.entries, settings.gridSpacing, { vm.setEnum(PrefKeys.GRID_SPACING, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        SwitchSetting(
            title = R.string.settings_text_covers,
            hint = R.string.settings_text_covers_hint,
            checked = settings.textCoverPlaceholder,
            onChange = { vm.set(PrefKeys.TEXT_COVER_PLACEHOLDER, it) },
        )
        SwitchSetting(
            title = R.string.settings_page_covers,
            hint = R.string.settings_page_covers_hint,
            checked = settings.mangaPageCovers,
            onChange = { vm.set(PrefKeys.MANGA_PAGE_COVERS, it) },
        )
        SwitchSetting(
            title = R.string.settings_subtitles,
            hint = R.string.settings_subtitles_hint,
            checked = settings.showSubtitles,
            onChange = { vm.set(PrefKeys.SHOW_SUBTITLES, it) },
        )
        ChoiceSetting(R.string.settings_sort) {
            ConnectedChoiceGroup(LibrarySort.entries, settings.librarySort, { vm.setEnum(PrefKeys.LIBRARY_SORT, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
        SwitchSetting(
            title = R.string.settings_download_badges,
            hint = R.string.settings_download_badges_hint,
            checked = settings.downloadBadges,
            onChange = { vm.set(PrefKeys.DOWNLOAD_BADGES, it) },
        )
        ChoiceSetting(R.string.settings_start_tab) {
            ConnectedChoiceGroup(StartTab.entries, settings.startTab, { vm.setEnum(PrefKeys.START_TAB, it) }) {
                Text(stringResource(it.labelRes()), maxLines = 1)
            }
        }
    }
}

@Composable
private fun HomeGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_home_section, Modifier.reveal(3)) {
        SwitchSetting(
            R.string.settings_home_continue,
            checked = settings.homeContinue,
            onChange = { vm.set(PrefKeys.HOME_CONTINUE, it) },
        )
        SwitchSetting(
            R.string.settings_home_updated,
            checked = settings.homeUpdated,
            onChange = { vm.set(PrefKeys.HOME_UPDATED, it) },
        )
        SwitchSetting(
            R.string.settings_home_added,
            checked = settings.homeAdded,
            onChange = { vm.set(PrefKeys.HOME_ADDED, it) },
        )
        SwitchSetting(
            R.string.settings_home_stats,
            checked = settings.homeStats,
            onChange = { vm.set(PrefKeys.HOME_STATS, it) },
        )
    }
}

@Composable
private fun FeelGroup(settings: AppSettings, vm: SettingsViewModel) {
    SettingsGroup(R.string.settings_feel_section, Modifier.reveal(4)) {
        ChoiceSetting(R.string.settings_motion) {
            ConnectedChoiceGroup(MotionStyle.entries, settings.motionStyle, { vm.setEnum(PrefKeys.MOTION, it) }) {
                Text(stringResource(it.labelRes()))
            }
        }
        SwitchSetting(
            title = R.string.settings_cover_flight,
            hint = R.string.settings_cover_flight_hint,
            checked = settings.coverFlight,
            enabled = settings.motionStyle != MotionStyle.Reduced,
            onChange = { vm.set(PrefKeys.COVER_FLIGHT, it) },
        )
        SwitchSetting(
            title = R.string.settings_peek_blur,
            hint = R.string.settings_peek_blur_hint,
            checked = settings.peekBlur,
            enabled = settings.holdToPeek,
            onChange = { vm.set(PrefKeys.PEEK_BLUR, it) },
        )
        SwitchSetting(
            title = R.string.settings_hold_to_peek,
            hint = R.string.settings_hold_to_peek_hint,
            checked = settings.holdToPeek,
            onChange = { vm.set(PrefKeys.HOLD_TO_PEEK, it) },
        )
        SwitchSetting(
            title = R.string.settings_haptics,
            checked = settings.haptics,
            onChange = { vm.set(PrefKeys.HAPTICS, it) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccentSwatches(settings: AppSettings, onSelect: (Accent) -> Unit) {
    val dark = isAppDark(settings)
    val context = LocalContext.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Accent.entries.forEach { accent ->
            val scheme = remember(accent, dark, if (accent == Accent.Custom) settings.accentHue else 0f) {
                when (val seed = if (accent == Accent.Custom) hueSeed(settings.accentHue) else accent.seed) {
                    null -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                    else -> accentColorScheme(seed, dark)
                }
            }
            val selected = settings.accent == accent
            val grow by animateFloatAsState(
                if (selected) 1f else 0f,
                MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "swatch",
            )
            val ring by animateColorAsState(
                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "swatchRing",
            )
            val description = stringResource(accent.labelRes())
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .graphicsLayer { scaleX = 1f + 0.08f * grow; scaleY = scaleX }
                    .border(BorderStroke(3.dp, ring), CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(
                        if (accent == Accent.Custom && settings.accent != Accent.Custom) {
                            // not chosen yet: a rainbow, to say "pick any colour"
                            Brush.sweepGradient(
                                listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red),
                            )
                        } else if (accent == Accent.Wallpaper) {
                            Brush.sweepGradient(listOf(scheme.primary, scheme.tertiary, scheme.secondary, scheme.primary))
                        } else {
                            Brush.linearGradient(listOf(scheme.primary, scheme.primaryContainer))
                        },
                    )
                    .toggleable(selected, role = Role.RadioButton, onValueChange = { onSelect(accent) }),
                contentAlignment = Alignment.Center,
            ) {
                if (accent == Accent.Wallpaper && !selected) {
                    Icon(
                        Icons.Filled.Wallpaper,
                        contentDescription = description,
                        tint = scheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = description,
                        tint = scheme.onPrimary,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { scaleX = grow; scaleY = grow },
                    )
                }
            }
        }
    }
}
