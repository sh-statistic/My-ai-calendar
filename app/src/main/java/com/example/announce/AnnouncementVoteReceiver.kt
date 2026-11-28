package com.example.announce

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.feedback.FeedbackOutbox

/**
 * Receives a tap on one of an announcement notification's option buttons
 * or a swipe-dismiss by the user without answering:
 * - Vote: notification is dismissed at once and delivered via [AnnouncementVoteWorker].
 * - Dismiss without answering: device info, app version, and dismissal notice are
 *   queued via [FeedbackOutbox] and delivered to Telegram.
 */
class AnnouncementVoteReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_VOTE = "com.example.announce.VOTE"
        const val ACTION_DISMISS = "com.example.announce.DISMISS"
        const val EXTRA_ANN_ID = "ann_id"
        const val EXTRA_ANN_TEXT = "ann_text"
        const val EXTRA_OPTION = "option"

        private const val PREFS_NAME = "announcement_response_prefs"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ANN_ID) ?: return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        when (intent.action) {
            ACTION_VOTE -> {
                val option = intent.getIntExtra(EXTRA_OPTION, -1)
                if (option < 0) return
                prefs.edit().putBoolean("voted_$id", true).apply()
                NotificationManagerCompat.from(context).cancel(AnnouncementNotifier.notificationIdFor(id))
                AnnouncementVoteWorker.enqueue(context, id, option)
            }

            ACTION_DISMISS -> {
                val alreadyVoted = prefs.getBoolean("voted_$id", false)
                val alreadyDismissed = prefs.getBoolean("dismissed_$id", false)
                if (alreadyVoted || alreadyDismissed) return

                prefs.edit().putBoolean("dismissed_$id", true).apply()
                val annText = intent.getStringExtra(EXTRA_ANN_TEXT).orEmpty().trim()
                val preview = if (annText.isNotEmpty()) "\nمتن پیام: ${annText.take(120)}" else ""
                val reportText = "🚫 کاربر اعلان پیام برنامه را بدون پاسخ رد کرد (Swipe/Dismiss)\nشناسه پیام: $id$preview"

                FeedbackOutbox.enqueue(
                    context = context,
                    text = reportText,
                    contact = "announcement-dismiss",
                    photoJpeg = null
                )
                FeedbackOutbox.scheduleFlush(context)
            }
        }
    }
}
