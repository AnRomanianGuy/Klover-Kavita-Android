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
import com.romanianguy.klover.data.stats.summarize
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
import java.io.File
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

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

        fun fill(views: RemoteViews, wide: Boolean) {
            views.setTextViewText(R.id.widget_title, title)
            views.setViewVisibility(R.id.widget_play, if (showing) View.VISIBLE else View.GONE)
            if (cover != null) {
                views.setImageViewBitmap(R.id.widget_cover, cover)
                views.setViewVisibility(R.id.widget_cover, View.VISIBLE)
                views.setViewVisibility(R.id.widget_placeholder, View.GONE)
            } else {
                views.setViewVisibility(R.id.widget_cover, View.GONE)
                views.setViewVisibility(R.id.widget_placeholder, View.VISIBLE)
            }
            if (wide) {
                views.setTextViewText(R.id.widget_subtitle, subtitle)
                views.setViewVisibility(R.id.widget_subtitle, if (subtitle.isBlank()) View.GONE else View.VISIBLE)
            } else {
                // text over a picture is white on the dark scrim, the container's own colour otherwise
                views.setViewVisibility(R.id.widget_scrim, if (cover != null) View.VISIBLE else View.GONE)
                views.setTextColor(
                    R.id.widget_title,
                    if (cover != null) Color.WHITE else context.getColor(R.color.widget_on_secondary_container),
                )
            }
            views.setOnClickPendingIntent(android.R.id.background, click)
            views.setContentDescription(
                android.R.id.background,
                listOf(context.getString(R.string.widget_continue_label), title, subtitle).filter { it.isNotBlank() }.joinToString(", "),
            )
        }

        val small = RemoteViews(context.packageName, R.layout.widget_continue_small).also { fill(it, wide = false) }
        val wide = RemoteViews(context.packageName, R.layout.widget_continue_wide).also { fill(it, wide = true) }
        return RemoteViews(mapOf(SizeF(0f, 0f) to small, SizeF(WIDE_DP, 0f) to wide))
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

    private fun streakViews(snapshot: Snapshot): RemoteViews {
        val signedIn = snapshot.session is SessionState.SignedIn
        val today = LocalDate.now()
        val summary = summarize(snapshot.days, today)
        val streak = if (signedIn) summary.currentStreak else 0
        val counted = signedIn && summary.todaySeconds >= ACTIVE_DAY_SECONDS

        val (container, content) = when {
            counted -> R.color.widget_primary to R.color.widget_on_primary
            streak > 0 -> R.color.widget_tertiary_container to R.color.widget_on_tertiary_container
            else -> R.color.widget_secondary_container to R.color.widget_on_secondary_container
        }.let { (back, front) -> context.getColor(back) to context.getColor(front) }
        val caption = when {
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

        fun fill(views: RemoteViews) {
            views.setColorStateList(android.R.id.background, "setBackgroundTintList", ColorStateList.valueOf(container))
            views.setInt(R.id.widget_flame, "setColorFilter", content)
            views.setTextViewText(R.id.widget_number, streak.toString())
            views.setTextColor(R.id.widget_number, content)
            views.setTextViewText(R.id.widget_caption, caption)
            views.setTextColor(R.id.widget_caption, content)
            views.setOnClickPendingIntent(android.R.id.background, launchIntent(REQUEST_STREAK))
            views.setContentDescription(android.R.id.background, description)
        }

        val small = RemoteViews(context.packageName, R.layout.widget_streak_small).also(::fill)
        val wide = RemoteViews(context.packageName, R.layout.widget_streak_wide).also { views ->
            fill(views)
            views.removeAllViews(R.id.widget_week)
            for (day in summary.last7) {
                val cell = RemoteViews(context.packageName, R.layout.widget_streak_day)
                val read = day.seconds >= ACTIVE_DAY_SECONDS
                cell.setColorStateList(
                    R.id.widget_dot,
                    "setBackgroundTintList",
                    ColorStateList.valueOf(if (read) content else ColorUtils.setAlphaComponent(content, DIM_ALPHA)),
                )
                cell.setTextViewText(R.id.widget_day, day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()))
                cell.setTextColor(R.id.widget_day, if (day.date == today) content else ColorUtils.setAlphaComponent(content, TEXT_ALPHA))
                views.addView(R.id.widget_week, cell)
            }
        }
        return RemoteViews(mapOf(SizeF(0f, 0f) to small, SizeF(WIDE_DP, 0f) to wide))
    }

    private companion object {
        const val REQUEST_CONTINUE = 1
        const val REQUEST_STREAK = 2
        const val WIDE_DP = 230f
        const val COVER_WIDTH = 220
        const val COVER_HEIGHT = 320
        const val COVER_MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
        const val DIM_ALPHA = 70
        const val TEXT_ALPHA = 190
    }
}
