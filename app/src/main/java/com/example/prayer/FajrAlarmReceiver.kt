package com.example.prayer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity

class FajrAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_FAJR_ALARM = "com.example.ACTION_FAJR_ALARM"
        private const val CHANNEL_ID = "hamgam_fajr_alarm_channel"
        private const val NOTIFICATION_ID = 9901
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action

        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            // Reschedule alarm after device restart
            FajrAlarmManager.scheduleAllEnabledAlarms(context)
            return
        }

        if (action == ACTION_FAJR_ALARM) {
            val cityName = intent.getStringExtra("cityName") ?: "شهر شما"
            val offsetMinutes = intent.getIntExtra("offsetMinutes", 5)
            val prayerType = intent.getStringExtra("prayerType") ?: "fajr"
            val prayerTitle = intent.getStringExtra("prayerTitle") ?: "اذان صبح"
            val alarmMode = intent.getStringExtra("alarmMode") ?: FajrAlarmSettings.MODE_FULLSCREEN
            val ringtoneUri = intent.getStringExtra("ringtoneUri") ?: ""

            if (alarmMode == FajrAlarmSettings.MODE_NOTIFICATION) {
                com.example.data.AppLogger.log(
                    context,
                    prayerTitle,
                    "ارسال اعلان یادآوری $prayerTitle به افق $cityName"
                )
                showSimplePrayerNotification(context, cityName, prayerTitle, prayerType, ringtoneUri)
                FajrAlarmManager.scheduleAllEnabledAlarms(context)
                return
            }

            com.example.data.AppLogger.log(
                context,
                prayerTitle,
                "زمان یادآوری تمام‌صفحه فرارسید ($prayerTitle - شهر: $cityName)."
            )

            // Open full-screen alarm activity on lock screen immediately
            try {
                val fullScreenIntent = Intent(context, FajrAlarmActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    putExtra("cityName", cityName)
                    putExtra("offsetMinutes", offsetMinutes)
                    putExtra("prayerTitle", prayerTitle)
                }
                context.startActivity(fullScreenIntent)
            } catch (e: Exception) {
                com.example.data.AppLogger.log(
                    context,
                    prayerTitle,
                    "خطا در باز کردن صفحه بیدارباش: ${e.message}",
                    isSuccess = false
                )
            }

            // Start foreground continuous alarm service with looping ringtone
            val serviceIntent = Intent(context, FajrAlarmService::class.java).apply {
                this.action = FajrAlarmService.ACTION_START_ALARM
                putExtra("cityName", cityName)
                putExtra("offsetMinutes", offsetMinutes)
                putExtra("prayerTitle", prayerTitle)
                putExtra("ringtoneUri", ringtoneUri)
            }

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } catch (e: Exception) {
                com.example.data.AppLogger.log(
                    context,
                    prayerTitle,
                    "محدودیت اجرای سرویس پس‌زمینه؛ پخش زنگ از طریق اعلان سیستم: ${e.message}",
                    isSuccess = false
                )
                // Fallback to simple notification if background service start fails
                showAlarmNotification(context, cityName, offsetMinutes)
            }

            // Automatically reschedule tomorrow's alarm dynamically
            FajrAlarmManager.scheduleAllEnabledAlarms(context)
        }
    }

    private fun showSimplePrayerNotification(
        context: Context,
        cityName: String,
        prayerTitle: String,
        prayerType: String,
        customRingtoneUri: String = ""
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val soundUri = customRingtoneUri.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) }
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val simpleChannelId = if (customRingtoneUri.isNotBlank()) {
            "hamgam_prayer_simple_${prayerType}_${customRingtoneUri.hashCode()}"
        } else {
            "hamgam_prayer_simple_channel"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                simpleChannelId,
                "یادآوری ساده اوقات شرعی",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "اعلان ساده هنگام فرارسیدن وقت اذان"
                enableVibration(true)
                setSound(soundUri, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
            }
            notificationManager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            prayerType.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, simpleChannelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("🕌 وقت $prayerTitle")
            .setContentText("وقت $prayerTitle به افق $cityName فرارسید.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setContentIntent(pendingIntent)
            .build()

        val notifId = when (prayerType) {
            "dhuhr" -> 9902
            "maghrib" -> 9903
            else -> 9904
        }
        notificationManager.notify(notifId, notif)
    }

    private fun showAlarmNotification(context: Context, cityName: String, offsetMinutes: Int) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        // Create notification channel for Android O+ with strict ALARM audio attributes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                "هشدار و بیدارباش اذان صبح",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "یادآوری و بیدارباش هوشمند اذان صبح"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 1000, 400, 1000, 400, 1500)
                setSound(soundUri, audioAttributes)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            notificationManager.createNotificationChannel(channel)
        }

        val openAlarmIntent = Intent(context, FajrAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("cityName", cityName)
            putExtra("offsetMinutes", offsetMinutes)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAlarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val message = when {
            offsetMinutes > 0 -> "$offsetMinutes دقیقه تا اذان صبح در $cityName باقی مانده است. وقت بیداری و مناجات سحرگاهی!"
            offsetMinutes < 0 -> {
                val after = -offsetMinutes
                if (after == 60) "۱ ساعت از اذان صبح در $cityName گذشته است. وقت بیداری و شروع روز!"
                else "$after دقیقه از اذان صبح در $cityName گذشته است. وقت بیداری و شروع روز!"
            }
            else -> "وقت اذان صبح به افق $cityName فرارسیده است. التماس دعا!"
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ بیدارباش هوشمند اذان صبح")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 1000, 400, 1000, 400, 1500))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }
}
