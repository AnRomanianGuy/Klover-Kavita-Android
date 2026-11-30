package com.romanianguy.klover.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.ColorUtils
import com.romanianguy.klover.MainActivity
import com.romanianguy.klover.R
import com.romanianguy.klover.data.covers.CoverBitmaps
import com.romanianguy.klover.data.history.ContinueShortcut
import com.romanianguy.klover.data.history.LastRead
import com.romanianguy.klover.data.history.LastReadStore
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import com.romanianguy.klover.data.prefs.Accent
import com.romanianguy.klover.data.prefs.AppSettings
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.prefs.ThemeMode
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.session.SessionState
import com.romanianguy.klover.data.stats.ACTIVE_DAY_SECONDS
import com.romanianguy.klover.data.stats.DayStat
import com.romanianguy.klover.data.stats.ReadingStats
import com.romanianguy.klover.data.stats.durationParts
import com.romanianguy.klover.data.stats.summarize
import com.romanianguy.klover.ui.theme.accentColorScheme
import com.romanianguy.klover.ui.theme.hueSeed
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private enum class WidgetSize(val dp: SizeF) {
    Tiny(SizeF(0f, 0f)),
    Row(SizeF(200f, 50f)),
    Small(SizeF(100f, 100f)),
    Wide(SizeF(230f, 100f)),
}

// what the widgets take their colours from: the accent and theme chosen in the app, or the wallpaper's when none is
private data class WidgetLook(val seed: Int?, val theme: ThemeMode, val contrast: Double)

private data class Snapshot(
    val session: SessionState,
    val last: LastRead,
    val days: Map<String, DayStat>,
    val incognito: Boolean,
    val look: WidgetLook,
)

// a colour for a light and for a dark system; widgets switch between them by themselves when the system does
private class Role(val light: Int, val dark: Int) {
    constructor(both: Int) : this(both, both)

    fun withAlpha(alpha: Int) = Role(ColorUtils.setAlphaComponent(light, alpha), ColorUtils.setAlphaComponent(dark, alpha))
}

private class WidgetColors(
    val container: Role,
    val onContainer: Role,
    val primary: Role,
    val onPrimary: Role,
    val primaryContainer: Role,
    val onPrimaryContainer: Role,
    val tertiary: Role,
    val onTertiary: Role,
    // true when the colours come from an accent of Klover's and have to be put on the views; the wallpaper's are in the
    // layouts already and follow the system by themselves
    val own: Boolean,
)

private fun ColorScheme.pairWith(dark: ColorScheme, pick: ColorScheme.() -> androidx.compose.ui.graphics.Color) =
    Role(pick().toArgb(), dark.pick().toArgb())

private fun widgetColors(context: Context, look: WidgetLook): WidgetColors {
    val seed = look.seed
    if (seed == null) {
        fun res(id: Int) = Role(context.getColor(id))
        return WidgetColors(
            res(R.color.widget_secondary_container), res(R.color.widget_on_secondary_container), res(R.color.widget_primary),
            res(R.color.widget_on_primary), res(R.color.widget_primary_container), res(R.color.widget_on_primary_container),
            res(R.color.widget_tertiary), res(R.color.widget_on_tertiary), own = false,
        )
    }
    val light = accentColorScheme(seed, dark = false, contrast = look.contrast)
    val night = accentColorScheme(seed, dark = true, contrast = look.contrast)
    // an app that is set to light or dark keeps to it whatever the system does
    val (a, b) = when (look.theme) {
        ThemeMode.Light -> light to light
        ThemeMode.Dark -> night to night
        ThemeMode.System -> light to night
    }
    return WidgetColors(
        a.pairWith(b) { secondaryContainer }, a.pairWith(b) { onSecondaryContainer }, a.pairWith(b) { primary },
        a.pairWith(b) { onPrimary }, a.pairWith(b) { primaryContainer }, a.pairWith(b) { onPrimaryContainer },
        a.pairWith(b) { tertiary }, a.pairWith(b) { onTertiary }, own = true,
    )
}

private fun RemoteViews.background(id: Int, role: Role) {
    if (role.light == role.dark) {
        setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(role.light))
    } else {
        setColorStateList(id, "setBackgroundTintList", ColorStateList.valueOf(role.light), ColorStateList.valueOf(role.dark))
    }
}

private fun RemoteViews.imageTint(id: Int, role: Role) {
    if (role.light == role.dark) {
        setColorStateList(id, "setImageTintList", ColorStateList.valueOf(role.light))
    } else {
        setColorStateList(id, "setImageTintList", ColorStateList.valueOf(role.light), ColorStateList.valueOf(role.dark))
    }
}

private fun RemoteViews.color(id: Int, method: String, role: Role) {
    if (role.light == role.dark) setInt(id, method, role.light) else setColorInt(id, method, role.light, role.dark)
}

// renders both home screen widgets from the stores the app already keeps, whenever one of them changes
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class WidgetUpdater(
    private val context: Context,
    private val sessions: SessionManager,
    private val lastRead: LastReadStore,
    private val stats: ReadingStats,
    private val settings: SettingsStore,
    private val accounts: AccountStorage,
    private val covers: CoverBitmaps,
    private val scope: CoroutineScope,
) {
    private val nudge = MutableStateFlow(0)
    private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val appearance = settings.settings
            .map { it.incognito to WidgetLook(seedOf(it), it.themeMode, it.contrast.level) }
            .distinctUntilChanged()
        scope.launch {
            combine(sessions.state, lastRead.data, stats.days, appearance, nudge) { session, last, days, (hidden, look), _ ->
                Snapshot(session, last, days, hidden, look)
            }
                .debounce(300)
                .collectLatest { snapshot ->
                    // draw nothing until the session is known, or the widgets flash "sign in" on every start
                    if (snapshot.session != SessionState.Loading) runCatching { render(snapshot) }
                }
        }
    }

    private fun seedOf(s: AppSettings): Int? = if (s.accent == Accent.Custom) hueSeed(s.accentHue) else s.accent.seed

    // called by the providers when a widget is added or the day changes
    fun refresh() {
        start()
        nudge.update { it + 1 }
    }

    private suspend fun render(snapshot: Snapshot) {
        val manager = AppWidgetManager.getInstance(context)
        val continueIds = manager.getAppWidgetIds(ComponentName(context, ContinueWidgetProvider::class.java))
        val streakIds = manager.getAppWidgetIds(ComponentName(context, StreakWidgetProvider::class.java))
        if (continueIds.isNotEmpty()) manager.updateAppWidget(continueIds, continueViews(snapshot))
        if (streakIds.isNotEmpty()) manager.updateAppWidget(streakIds, streakViews(snapshot))
    }

    private suspend fun continueViews(snapshot: Snapshot): RemoteViews {
        val signedIn = snapshot.session is SessionState.SignedIn
        val last = snapshot.last
        val showing = signedIn && !snapshot.incognito && last.exists
        val (title, subtitle) = when {
            !signedIn -> context.getString(R.string.widget_signed_out) to context.getString(R.string.widget_signed_out_hint)
            snapshot.incognito -> context.getString(R.string.widget_incognito) to context.getString(R.string.widget_incognito_hint)
            !last.exists -> context.getString(R.string.widget_continue_nothing) to context.getString(R.string.widget_continue_nothing_hint)
            else -> last.shortLabel to last.label.removePrefix(last.shortLabel).removePrefix(" · ")
        }
        val cover = if (showing) coverOf(last.seriesId) else null
        val click = if (showing) continueIntent(last) else launchIntent(REQUEST_CONTINUE)
        val colors = widgetColors(context, snapshot.look)

        fun paint(views: RemoteViews, size: WidgetSize) {
            if (!colors.own) return
            views.background(android.R.id.background, colors.container)
            // the small and tiny widgets show the book on the container, the others on a patch of the primary one
            val onCover = if (size == WidgetSize.Small || size == WidgetSize.Tiny) colors.onContainer else colors.onPrimaryContainer
            views.imageTint(R.id.widget_placeholder, onCover)
            if (size == WidgetSize.Row || size == WidgetSize.Wide) views.background(R.id.widget_cover_box, colors.primaryContainer)
            if (size == WidgetSize.Wide) {
                views.background(R.id.widget_play, colors.primary)
                views.imageTint(R.id.widget_pill_icon, colors.onPrimary)
                views.color(R.id.widget_pill_text, "setTextColor", colors.onPrimary)
                views.color(R.id.widget_label, "setTextColor", colors.primary)
            } else {
                views.imageTint(R.id.widget_play_cookie, colors.primary)
                views.imageTint(R.id.widget_play_icon, colors.onPrimary)
            }
            if (size != WidgetSize.Tiny) views.color(R.id.widget_title, "setTextColor", colors.onContainer)
            if (size == WidgetSize.Row || size == WidgetSize.Wide) views.color(R.id.widget_subtitle, "setTextColor", colors.onContainer)
        }

        fun fill(views: RemoteViews, size: WidgetSize) {
            paint(views, size)
            if (size != WidgetSize.Tiny) views.setTextViewText(R.id.widget_title, title)
            views.setViewVisibility(R.id.widget_play, if (showing) View.VISIBLE else View.GONE)
            if (cover != null) {
                views.setImageViewBitmap(R.id.widget_cover, cover)
                views.setViewVisibility(R.id.widget_cover, View.VISIBLE)
                views.setViewVisibility(R.id.widget_placeholder, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_cover, View.GONE)
                views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE)
            }
            when (size) {
                WidgetSize.Wide, WidgetSize.Row -> {
                    views.setTextViewText(R.id.widget_subtitle, subtitle)
                    views.setViewVisibility(R.id.widget_subtitle, if (subtitle.isBlank()) View.GONE else View.VISIBLE)
                }
                // white text on the dark scrim over a cover, the container colour otherwise
                WidgetSize.Small -> {
                    views.setViewVisibility(R.id.widget_scrim, if (cover != null) View.VISIBLE else View.GONE)
                    if (cover != null) {
                        views.setTextColor(R.id.widget_title, Color.WHITE)
                    } else {
                        views.color(R.id.widget_title, "setTextColor", colors.onContainer)
                    }
                }
                WidgetSize.Tiny -> Unit
            }
            views.setOnClickPendingIntent(android.R.id.background, click)
            views.setContentDescription(
                android.R.id.background,
                listOf(context.getString(R.string.widget_continue_label), title, subtitle).filter { it.isNotBlank() }.joinToString(", "),
            )
        }

        return sized(
            mapOf(
                WidgetSize.Tiny to R.layout.widget_continue_tiny,
                WidgetSize.Row to R.layout.widget_continue_row,
                WidgetSize.Small to R.layout.widget_continue_small,
                WidgetSize.Wide to R.layout.widget_continue_wide,
            ),
            ::fill,
        )
    }

    private fun continueIntent(last: LastRead): PendingIntent {
        val account = accounts.key.value ?: return launchIntent(REQUEST_CONTINUE)
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ContinueShortcut.ACTION)
            .putExtra(ContinueShortcut.EXTRA_CHAPTER, last.chapterId)
            .putExtra(ContinueShortcut.EXTRA_ACCOUNT, account)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context,
            REQUEST_CONTINUE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun launchIntent(request: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    // cached as a small file so the widget works offline and after a process restart
    private suspend fun coverOf(seriesId: Int): Bitmap? {
        if (seriesId <= 0) return null
        val dir = File(context.cacheDir, "widget").apply { mkdirs() }
        val file = File(dir, "cover-$seriesId.jpg")
        val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < COVER_MAX_AGE_MS
        if (!fresh) {
            val fetched = covers.series(seriesId, COVER_WIDTH, COVER_HEIGHT)
            if (fetched != null) {
                runCatching {
                    dir.listFiles()?.filter { it != file }?.forEach { it.delete() }
                    file.outputStream().use { fetched.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                }
                return fetched
            }
        }
        return if (file.isFile) runCatching { BitmapFactory.decodeFile(file.path) }.getOrNull() else null
    }

    // mirrors the stats card in the app: flame and count, the week's time, a bar per day
    private fun streakViews(snapshot: Snapshot): RemoteViews {
        val signedIn = snapshot.session is SessionState.SignedIn
        val today = LocalDate.now()
        val summary = summarize(snapshot.days, today)
        val streak = if (signedIn) summary.currentStreak else 0
        val counted = signedIn && summary.todaySeconds >= ACTIVE_DAY_SECONDS

        val colors = widgetColors(context, snapshot.look)
        val ink = colors.onContainer
        val accent = colors.primary
        // badge: full when today counts, tertiary while the streak is still to keep, faded with none
        val (badge, flame) = when {
            counted -> accent to colors.onPrimary
            streak > 0 -> colors.tertiary to colors.onTertiary
            else -> ink.withAlpha(BADGE_FADED_ALPHA) to ink.withAlpha(FLAME_FADED_ALPHA)
        }
        val title = when {
            !signedIn -> context.getString(R.string.widget_streak_sign_in)
            streak > 0 -> context.resources.getQuantityString(R.plurals.stats_streak, streak, streak)
            else -> context.getString(R.string.stats_no_streak)
        }
        val caption = when {
            !signedIn -> ""
            streak > 0 && !counted -> context.getString(R.string.widget_streak_keep)
            else -> context.getString(R.string.stats_this_week) + " · " + durationText(summary.weekSeconds)
        }
        val short = when {
            !signedIn -> context.getString(R.string.widget_streak_sign_in)
            counted -> context.getString(R.string.widget_streak_days)
            streak > 0 -> context.getString(R.string.widget_streak_keep)
            else -> context.getString(R.string.widget_streak_start)
        }
        val description = when {
            counted -> context.getString(R.string.widget_streak_description_done, streak)
            streak > 0 -> context.getString(R.string.widget_streak_description_risk, streak)
            else -> context.getString(R.string.widget_streak_description_none)
        }

        fun fill(views: RemoteViews, size: WidgetSize) {
            if (colors.own) views.background(android.R.id.background, colors.container)
            views.color(R.id.widget_cookie, "setColorFilter", badge)
            views.setOnClickPendingIntent(android.R.id.background, launchIntent(REQUEST_STREAK))
            views.setContentDescription(android.R.id.background, description)
            when (size) {
                WidgetSize.Tiny -> {
                    views.setTextViewText(R.id.widget_number, if (signedIn) streak.toString() else "?")
                    views.color(R.id.widget_number, "setTextColor", flame)
                    return
                }
                WidgetSize.Small -> {
                    views.color(R.id.widget_flame, "setColorFilter", flame)
                    views.setTextViewText(R.id.widget_number, streak.toString())
                    views.setViewVisibility(R.id.widget_number, if (signedIn) View.VISIBLE else View.GONE)
                    views.setTextViewText(R.id.widget_caption, short)
                    if (colors.own) {
                        views.color(R.id.widget_number, "setTextColor", ink)
                        views.color(R.id.widget_caption, "setTextColor", ink)
                    }
                    return
                }
                WidgetSize.Row, WidgetSize.Wide -> {
                    views.color(R.id.widget_flame, "setColorFilter", flame)
                    views.setTextViewText(R.id.widget_title, title)
                    if (colors.own) views.color(R.id.widget_title, "setTextColor", ink)
                }
            }
            if (size == WidgetSize.Wide) {
                views.setTextViewText(R.id.widget_caption, caption)
                views.setViewVisibility(R.id.widget_caption, if (caption.isBlank()) View.GONE else View.VISIBLE)
                if (colors.own) views.color(R.id.widget_caption, "setTextColor", ink)
            }
            val area = if (size == WidgetSize.Row) ROW_BAR_AREA_DP else BAR_AREA_DP
            views.removeAllViews(R.id.widget_week)
            val most = summary.last7.maxOf { it.seconds }.coerceAtLeast(1L)
            summary.last7.forEachIndexed { index, day ->
                val bar = RemoteViews(context.packageName, R.layout.widget_streak_bar)
                val height = (area * day.seconds / most).coerceAtLeast(BAR_STUB_DP.toFloat())
                // days without reading keep a stub so the row stays a row
                val alpha = if (day.seconds == 0L) 0.2f else if (index == summary.last7.lastIndex) 1f else 0.6f
                bar.setViewLayoutHeight(R.id.widget_bar_cell, area, TypedValue.COMPLEX_UNIT_DIP)
                bar.setViewLayoutHeight(R.id.widget_bar, height, TypedValue.COMPLEX_UNIT_DIP)
                bar.background(R.id.widget_bar, accent.withAlpha((alpha * 255).toInt()))
                views.addView(R.id.widget_week, bar)
            }
        }

        return sized(
            mapOf(
                WidgetSize.Tiny to R.layout.widget_streak_tiny,
                WidgetSize.Row to R.layout.widget_streak_row,
                WidgetSize.Small to R.layout.widget_streak_small,
                WidgetSize.Wide to R.layout.widget_streak_wide,
            ),
            ::fill,
        )
    }

    // the system picks the largest layout that fits the widget; a cell or two gets the tiny one
    private fun sized(layouts: Map<WidgetSize, Int>, fill: (RemoteViews, WidgetSize) -> Unit): RemoteViews =
        RemoteViews(
            layouts.entries.associate { (size, layout) ->
                size.dp to RemoteViews(context.packageName, layout).also { fill(it, size) }
            },
        )

    private fun durationText(seconds: Long): String {
        val (hours, minutes) = durationParts(seconds)
        return when {
            hours > 0 -> context.getString(R.string.duration_hours_minutes, hours, minutes)
            minutes > 0 -> context.getString(R.string.duration_minutes, minutes)
            else -> context.getString(R.string.duration_less)
        }
    }

    private companion object {
        const val REQUEST_CONTINUE = 1
        const val REQUEST_STREAK = 2
        const val COVER_WIDTH = 220
        const val COVER_HEIGHT = 320
        const val COVER_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        const val BAR_AREA_DP = 40f
        const val ROW_BAR_AREA_DP = 28f
        const val BAR_STUB_DP = 6
        const val BADGE_FADED_ALPHA = 38
        const val FLAME_FADED_ALPHA = 160
    }
}
