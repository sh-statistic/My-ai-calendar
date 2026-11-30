package com.example.announce

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.settings.AppPreferences

/**
 * Shows an announcement as a heads-up notification: the developer's text
 * with one action button per option. Tapping the body opens the app;
 * tapping an option casts the vote (see AnnouncementVoteReceiver).
 */
object AnnouncementNotifier {

    const val CHANNEL_ID = "announcements_channel"
    // PendingIntent request codes and notification ids are derived per
    // announcement (see below) from a high range: 9911/9912 belong to the
    // update reminder, and several announcements can sit in the shade at
    // the same time without overwriting or cross-wiring each other.

    /** Stable per-announcement notification id, so announcements stack instead of replacing each other. */
    fun notificationIdFor(id: String): Int = 100_000 + (id.hashCode() and 0x3FFFFF)

    private fun openRequestCodeFor(id: String): Int = 3_000_000 + (id.hashCode() and 0xFFFFF)

    private fun dismissRequestCodeFor(id: String): Int = 4_000_000 + (id.hashCode() and 0xFFFFF)

    private fun linkRequestCodeFor(id: String): Int = 6_000_000 + (id.hashCode() and 0xFFFFF)

    private fun voteRequestCodeFor(id: String, index: Int): Int =
        5_000_000 + (id.hashCode() and 0xFFFFF) * 4 + index

    fun show(context: Context, announcement: Announcement) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE)
            as? NotificationManager ?: return
        val isFa = AppPreferences.getAppLanguage(context) == "fa"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                if (isFa) "اعلان‌های برنامه" else "App announcements",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = if (isFa) "پیام‌ها و نظرسنجی‌های سازنده برنامه" else "Messages and polls from the app developer"
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            openRequestCodeFor(announcement.id),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(context, AnnouncementVoteReceiver::class.java).apply {
            action = AnnouncementVoteReceiver.ACTION_DISMISS
            putExtra(AnnouncementVoteReceiver.EXTRA_ANN_ID, announcement.id)
            putExtra(AnnouncementVoteReceiver.EXTRA_ANN_TEXT, announcement.text)
        }
        val deletePendingIntent = PendingIntent.getBroadcast(
            context,
            dismissRequestCodeFor(announcement.id),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val firstUrl = extractFirstUrl(announcement.text)
        val displayText = if (firstUrl != null) {
            stripUrls(announcement.text).ifBlank {
                if (isFa) "برای مشاهده و دانلود روی پیام بزنید." else "Tap to open the link."
            }
        } else {
            announcement.text
        }
        val urlPendingIntent = firstUrl?.let { url ->
            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            PendingIntent.getActivity(
                context,
                linkRequestCodeFor(announcement.id),
                viewIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_calendar)
            .setColor(0xFFD97706.toInt())
            .setContentTitle(if (isFa) "\u200Fپیام از تقویم همگام" else "Message from Hamgam Calendar")
            .setContentText(rtl(displayText))
            .setStyle(NotificationCompat.BigTextStyle().bigText(rtl(displayText)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(if (announcement.options.isEmpty() && urlPendingIntent != null) urlPendingIntent else contentPendingIntent)
            .setDeleteIntent(deletePendingIntent)

        announcement.options.forEachIndexed { index, label ->
            val voteIntent = Intent(context, AnnouncementVoteReceiver::class.java).apply {
                action = AnnouncementVoteReceiver.ACTION_VOTE
                putExtra(AnnouncementVoteReceiver.EXTRA_ANN_ID, announcement.id)
                putExtra(AnnouncementVoteReceiver.EXTRA_OPTION, index)
            }
            val votePendingIntent = PendingIntent.getBroadcast(
                context,
                voteRequestCodeFor(announcement.id, index),
                voteIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(thumbIconFor(label), label, votePendingIntent)
        }

        if (urlPendingIntent != null && announcement.options.size < 3) {
            builder.addAction(
                0,
                if (isFa) "🔗 باز کردن لینک" else "🔗 Open link",
                urlPendingIntent
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationIdFor(announcement.id), builder.build())
        } catch (e: SecurityException) {
            // Notification permission vanished between the check and the
            // post; the caller has already marked it seen.
        }
    }

    private fun extractFirstUrl(text: String): String? {
        val raw = Regex("https?://\\S+").find(text)?.value ?: return null
        return raw.trimEnd('.', ',', ';', ')', ']', '>', '"', '\'', '،', '؛')
    }

    private fun stripUrls(text: String): String =
        text.replace(Regex("https?://\\S+"), "")
            .replace(Regex("[ \\t]+\\n"), "\n")
            .replace(Regex("\\n{3,}"), "\n\n")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()

    /**
     * True when a notification can actually reach the user right now:
     * the app's notifications are enabled and this channel is not muted.
     * The check worker only counts an announcement as seen when this is
     * true, so an announcement fetched while notifications were off is
     * not lost — it is shown by a later check once they are on.
     */
    fun canPost(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE)
                as? NotificationManager ?: return false
            val channel = manager.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    /** Right-to-left mark first, so Persian text renders right-aligned. */
    private fun rtl(text: String): String = "\u200F" + text

    /** Thumb icons for like/dislike options; other labels are text-only. */
    private fun thumbIconFor(label: String): Int = when {
        label.contains("دیسلایک") || label.contains("👎") -> R.drawable.ic_thumb_down
        label.contains("لایک") || label.contains("👍") -> R.drawable.ic_thumb_up
        else -> 0
    }
}
