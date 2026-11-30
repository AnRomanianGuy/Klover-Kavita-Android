package com.romanianguy.klover.data.notify

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.romanianguy.klover.MainActivity
import com.romanianguy.klover.R
import com.romanianguy.klover.data.chapters.numberedTitle

class NewChapterNotice(val seriesId: Int, val name: String, val cover: Bitmap?, val newest: NewestUnread? = null)

// opens a series page from a notification
object OpenSeriesIntent {
    const val ACTION = "com.romanianguy.klover.OPEN_SERIES"
    const val EXTRA_SERIES = "series"
    const val EXTRA_ACCOUNT = "account"
}

// Notifications other than the two ongoing ones (downloads, read aloud). All are quiet: no sound, vibration or pop-up,
// and nothing but a generic line on a locked screen
class Notifier(private val context: Context) {
    private val manager = NotificationManagerCompat.from(context)

    // the permission and the app-wide switch in one
    val enabled: Boolean get() = manager.areNotificationsEnabled()

    fun createChannels() {
        manager.createNotificationChannelsCompat(
            listOf(
                channel(CHANNEL_NEW_CHAPTERS, R.string.notify_channel_new_chapters, R.string.notify_channel_new_chapters_hint),
                channel(CHANNEL_DOWNLOADS_DONE, R.string.notify_channel_downloads_done, R.string.notify_channel_downloads_done_hint),
            ),
        )
    }

    fun newChapters(notices: List<NewChapterNotice>, account: String) {
        if (notices.isEmpty() || !enabled) return
        val public = publicVersion(CHANNEL_NEW_CHAPTERS, context.getString(R.string.notify_public_new_chapters))
        notices.forEach { notice ->
            val id = NEW_BASE + (notice.seriesId and ID_MASK)
            post(
                id,
                base(CHANNEL_NEW_CHAPTERS)
                    .setContentTitle(notice.name)
                    .setContentText(newChapterText(notice.newest))
                    .setLargeIcon(notice.cover)
                    .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                    .setContentIntent(openSeries(id, notice.seriesId, account))
                    .setGroup(GROUP_NEW_CHAPTERS)
                    .setPublicVersion(public)
                    .build(),
            )
        }
        // one line for the group when there are several, so they stack instead of filling the shade
        if (notices.size > 1) {
            val style = NotificationCompat.InboxStyle()
            notices.take(INBOX_LINES).forEach { style.addLine(it.name) }
            post(
                SUMMARY_NEW_CHAPTERS,
                base(CHANNEL_NEW_CHAPTERS)
                    .setContentTitle(context.resources.getQuantityString(R.plurals.notify_new_chapters_summary, notices.size, notices.size))
                    .setStyle(style)
                    .setGroup(GROUP_NEW_CHAPTERS)
                    .setGroupSummary(true)
                    .setPublicVersion(public)
                    .build(),
            )
        }
    }

    // "Chapter 45 was added" when the newest unread chapter is known, else the plain notice
    private fun newChapterText(newest: NewestUnread?): String {
        if (newest == null) return context.getString(R.string.notify_new_chapter)
        val label = context.getString(if (newest.volume) R.string.series_volume else R.string.series_chapter)
        return context.getString(R.string.notify_new_named, numberedTitle(label, newest.value))
    }

    fun downloadFinished(seriesId: Int, name: String, downloaded: Int, failed: Int, account: String) {
        if (!enabled || downloaded + failed == 0) return
        val id = DONE_BASE + (seriesId and ID_MASK)
        val text = when {
            failed == 0 -> context.resources.getQuantityString(R.plurals.notify_downloaded, downloaded, downloaded)
            downloaded == 0 -> context.getString(R.string.notify_downloaded_failed, failed)
            else -> context.getString(R.string.notify_downloaded_some_failed, downloaded, failed)
        }
        post(
            id,
            base(CHANNEL_DOWNLOADS_DONE)
                .setContentTitle(name)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setContentIntent(openSeries(id, seriesId, account))
                .setPublicVersion(publicVersion(CHANNEL_DOWNLOADS_DONE, context.getString(R.string.notify_public_download)))
                .build(),
        )
    }

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification_klover)
        .setColor(context.getColor(R.color.widget_primary))
        .setAutoCancel(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .setShowWhen(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)

    // what a locked screen shows instead of the series name
    private fun publicVersion(channel: String, text: String): Notification =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification_klover)
            .setColor(context.getColor(R.color.widget_primary))
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(text)
            .build()

    private fun openSeries(requestCode: Int, seriesId: Int, account: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(OpenSeriesIntent.ACTION)
            .putExtra(OpenSeriesIntent.EXTRA_SERIES, seriesId)
            .putExtra(OpenSeriesIntent.EXTRA_ACCOUNT, account)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    // permission can be taken away between the check and the post
    @Suppress("MissingPermission")
    private fun post(id: Int, notification: Notification) {
        runCatching { manager.notify(id, notification) }
    }

    private fun channel(id: String, name: Int, description: Int) =
        NotificationChannelCompat.Builder(id, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName(context.getString(name))
            .setDescription(context.getString(description))
            .setShowBadge(false)
            .setVibrationEnabled(false)
            .setSound(null, null)
            .build()

    private companion object {
        const val CHANNEL_NEW_CHAPTERS = "new_chapters"
        const val CHANNEL_DOWNLOADS_DONE = "downloads_done"
        const val GROUP_NEW_CHAPTERS = "com.romanianguy.klover.NEW_CHAPTERS"
        const val NEW_BASE = 0x100000
        const val DONE_BASE = 0x200000
        const val SUMMARY_NEW_CHAPTERS = 0x0FFFFF
        const val ID_MASK = 0xFFFFF
        const val INBOX_LINES = 6
    }
}
