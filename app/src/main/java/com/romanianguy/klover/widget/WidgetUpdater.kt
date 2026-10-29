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
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.romanianguy.klover.MainActivity
import com.romanianguy.klover.R
import com.romanianguy.klover.data.history.ContinueShortcut
import com.romanianguy.klover.data.history.LastRead
import com.romanianguy.klover.data.history.LastReadStore
import com.romanianguy.klover.data.network.ServerUrls
import com.romanianguy.klover.data.prefs.SettingsStore
import com.romanianguy.klover.data.session.AccountStorage
import com.romanianguy.klover.data.session.SessionManager
import com.romanianguy.klover.data.session.SessionState
import com.romanianguy.klover.data.stats.ACTIVE_DAY_SECONDS
import com.romanianguy.klover.data.stats.DayStat
import com.romanianguy.klover.data.stats.ReadingStats
import com.romanianguy.klover.data.stats.durationParts
import com.romanianguy.klover.data.stats.summarize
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

private data class Snapshot(
    val session: SessionState,
    val last: LastRead,
    val days: Map<String, DayStat>,
    val incognito: Boolean,
)

// draws the two home screen widgets from the stores the app already keeps, whenever one of them changes
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class WidgetUpdater(
    private val context: Context,
    private val sessions: SessionManager,
    private val lastRead: LastReadStore,
    private val stats: ReadingStats,
    private val settings: SettingsStore,
    private val accounts: AccountStorage,
    private val urls: ServerUrls,
    private val scope: CoroutineScope,
) {
    private val nudge = MutableStateFlow(0)
    private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        val incognito = settings.settings.map { it.incognito }.distinctUntilChanged()
        scope.launch {
            combine(sessions.state, lastRead.data, stats.days, incognito, nudge) { session, last, days, hidden, _ ->
                Snapshot(session, last, days, hidden)
            }
                .debounce(300)
                .collectLatest { snapshot ->
                    // nothing is drawn until the session is known, or the widgets would flash "sign in" on every start
                    if (snapshot.session != SessionState.Loading) runCatching { render(snapshot) }
                }
        }
    }

    // asked by the widget providers: a widget was added, or the day changed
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

    // ---- continue reading ----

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

        fun fill(views: RemoteViews, size: WidgetSize) {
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
                // text over a picture is white on the dark scrim, the container's own colour otherwise
                WidgetSize.Small -> {
                    views.setViewVisibility(R.id.widget_scrim, if (cover != null) View.VISIBLE else View.GONE)
                    views.setTextColor(
                        R.id.widget_title,
                        if (cover != null) Color.WHITE else context.getColor(R.color.widget_on_secondary_container),
                    )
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

    // the cover is kept as a small file so the widget has it offline and after the process restarts
    private suspend fun coverOf(seriesId: Int): Bitmap? {
        if (seriesId <= 0) return null
        val dir = File(context.cacheDir, "widget").apply { mkdirs() }
        val file = File(dir, "cover-$seriesId.jpg")
        val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < COVER_MAX_AGE_MS
        if (!fresh) {
            val fetched = fetchCover(seriesId)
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

    private suspend fun fetchCover(seriesId: Int): Bitmap? {
        val url = urls.seriesCover(seriesId) ?: return null
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(Size(COVER_WIDTH, COVER_HEIGHT))
            .allowHardware(false)
            .build()
        val result = runCatching { SingletonImageLoader.get(context).execute(request) }.getOrNull()
        return (result as? SuccessResult)?.image?.let { runCatching { it.toBitmap() }.getOrNull() }
    }

    // ---- streak ----

    // the look of the stats card in the app: a flame and the count, the week's time, and a bar for each day
    private fun streakViews(snapshot: Snapshot): RemoteViews {
        val signedIn = snapshot.session is SessionState.SignedIn
        val today = LocalDate.now()
        val summary = summarize(snapshot.days, today)
        val streak = if (signedIn) summary.currentStreak else 0
        val counted = signedIn && summary.todaySeconds >= ACTIVE_DAY_SECONDS

        val ink = context.getColor(R.color.widget_on_secondary_container)
        val accent = context.getColor(R.color.widget_primary)
        // the badge says where the streak stands: full when today counts, tertiary while it is still to keep, faded with none
        val (badge, flame) = when {
            counted -> accent to context.getColor(R.color.widget_on_primary)
            streak > 0 -> context.getColor(R.color.widget_tertiary) to context.getColor(R.color.widget_on_tertiary)
            else -> ColorUtils.setAlphaComponent(ink, BADGE_FADED_ALPHA) to ColorUtils.setAlphaComponent(ink, FLAME_FADED_ALPHA)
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
            views.setInt(R.id.widget_cookie, "setColorFilter", badge)
            views.setOnClickPendingIntent(android.R.id.background, launchIntent(REQUEST_STREAK))
            views.setContentDescription(android.R.id.background, description)
            when (size) {
                WidgetSize.Tiny -> {
                    views.setTextViewText(R.id.widget_number, if (signedIn) streak.toString() else "?")
                    views.setTextColor(R.id.widget_number, flame)
                    return
                }
                WidgetSize.Small -> {
                    views.setInt(R.id.widget_flame, "setColorFilter", flame)
                    views.setTextViewText(R.id.widget_number, streak.toString())
                    views.setViewVisibility(R.id.widget_number, if (signedIn) View.VISIBLE else View.GONE)
                    views.setTextViewText(R.id.widget_caption, short)
                    return
                }
                WidgetSize.Row, WidgetSize.Wide -> {
                    views.setInt(R.id.widget_flame, "setColorFilter", flame)
                    views.setTextViewText(R.id.widget_title, title)
                }
            }
            if (size == WidgetSize.Wide) {
                views.setTextViewText(R.id.widget_caption, caption)
                views.setViewVisibility(R.id.widget_caption, if (caption.isBlank()) View.GONE else View.VISIBLE)
            }
            val area = if (size == WidgetSize.Row) ROW_BAR_AREA_DP else BAR_AREA_DP
            views.removeAllViews(R.id.widget_week)
            val most = summary.last7.maxOf { it.seconds }.coerceAtLeast(1L)
            summary.last7.forEachIndexed { index, day ->
                val bar = RemoteViews(context.packageName, R.layout.widget_streak_bar)
                val height = (area * day.seconds / most).coerceAtLeast(BAR_STUB_DP.toFloat())
                // a day without reading keeps a stub, so the row reads as a row
                val alpha = if (day.seconds == 0L) 0.2f else if (index == summary.last7.lastIndex) 1f else 0.6f
                bar.setViewLayoutHeight(R.id.widget_bar_cell, area, TypedValue.COMPLEX_UNIT_DIP)
                bar.setViewLayoutHeight(R.id.widget_bar, height, TypedValue.COMPLEX_UNIT_DIP)
                bar.setColorStateList(
                    R.id.widget_bar,
                    "setBackgroundTintList",
                    ColorStateList.valueOf(ColorUtils.setAlphaComponent(accent, (alpha * 255).toInt())),
                )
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

    // the system shows the largest of the layouts that fits the widget's size: a cell or two shows the tiny one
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
