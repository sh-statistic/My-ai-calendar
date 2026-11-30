package com.example.feedback

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.settings.AppPreferences

object CrashReportPrompt {

    const val CHANNEL_ID = "crash_report_prompt_channel"
    const val NOTIFICATION_ID = 9930

    const val ACTION_SEND = "com.example.feedback.ACTION_SEND_CRASH"
    const val ACTION_DISMISS = "com.example.feedback.ACTION_DISMISS_CRASH"

    fun show(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val isFa = AppPreferences.getAppLanguage(context) == "fa"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        if (isFa) "گزارش خطای برنامه" else "App Crash Reports",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = if (isFa) "درخواست اجازه کاربر برای ارسال گزارش خطا پس از بسته شدن ناگهانی" else "Asks permission to send a crash report after an unexpected close"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            }

            val sendIntent = Intent(context, CrashActionReceiver::class.java).apply { action = ACTION_SEND }
            val sendPendingIntent = PendingIntent.getBroadcast(
                context,
                9931,
                sendIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dismissIntent = Intent(context, CrashActionReceiver::class.java).apply { action = ACTION_DISMISS }
            val dismissPendingIntent = PendingIntent.getBroadcast(
                context,
                9932,
                dismissIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPendingIntent = PendingIntent.getActivity(
                context,
                9933,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val title = if (isFa) "\u200Fبرنامه همگام متوقف شد" else "Hamgam closed unexpectedly"
            val body = if (isFa) {
                "آیا مایلید گزارش فنی خطا (بدون هیچ اطلاعات شخصی) برای رفع مشکل ارسال شود؟"
            } else {
                "Would you like to send the technical crash report (no personal data) to help fix it?"
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_calendar)
                .setColor(0xFFD97706.toInt())
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)
                .setDeleteIntent(dismissPendingIntent)
                .addAction(0, if (isFa) "ارسال گزارش" else "Send report", sendPendingIntent)
                .addAction(0, if (isFa) "خیر" else "No", dismissPendingIntent)
                .build()

            nm.notify(NOTIFICATION_ID, notification)
        } catch (_: Exception) {}
    }

    fun cancel(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {}
    }
}

class CrashActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        CrashReportPrompt.cancel(context)
        val isFa = AppPreferences.getAppLanguage(context) == "fa"

        when (action) {
            CrashReportPrompt.ACTION_SEND -> {
                val pendingResult = goAsync()
                Thread {
                    try {
                        if (CrashLogStore.queueStoredReport(context.applicationContext)) {
                            FeedbackOutbox.scheduleFlush(context.applicationContext)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }.start()
                Toast.makeText(
                    context,
                    if (isFa) "با سپاس، گزارش خطا در صف ارسال قرار گرفت." else "Thank you, crash report queued to send.",
                    Toast.LENGTH_SHORT
                ).show()
            }
            CrashReportPrompt.ACTION_DISMISS -> {
                CrashLogStore.discard(context.applicationContext)
            }
        }
    }
}
