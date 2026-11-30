package com.example.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.AppLogger

class EventAlarmService : Service() {

    companion object {
        const val ACTION_START_ALARM = "com.example.alarm.ACTION_START_EVENT_ALARM"
        const val ACTION_STOP_ALARM = "com.example.alarm.ACTION_STOP_EVENT_ALARM"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_EVENT_TITLE = "event_title"
        const val EXTRA_EVENT_DESC = "event_desc"

        private const val CHANNEL_ID = "hamgam_event_continuous_alarm_channel"
        private const val NOTIFICATION_ID = 9903
        private const val AUTO_STOP_DELAY_MS = 3 * 60 * 1000L // 3 minutes safety timeout

        @Volatile
        var isRinging: Boolean = false
            private set

        fun stopAlarm(context: Context) {
            val intent = Intent(context, EventAlarmService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }
    }

    private var mediaPlayer: MediaPlayer? = null
    private var fallbackRingtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStopRunnable = Runnable {
        stopAlarmAndSelf("توقف خودکار زنگ یادآور پس از پایان زمان")
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action

        if (action == ACTION_STOP_ALARM) {
            stopAlarmAndSelf("زنگ یادآور توسط کاربر متوقف شد")
            return START_NOT_STICKY
        }

        if (action == ACTION_START_ALARM) {
            val eventId = intent.getStringExtra(EXTRA_EVENT_ID) ?: "0"
            val title = intent.getStringExtra(EXTRA_EVENT_TITLE) ?: "یادآور رویداد"
            val message = intent.getStringExtra(EXTRA_EVENT_DESC) ?: "زمان فرا رسیدن رویداد ثبت‌شده در تقویم"

            acquireWakeLock()
            ensureAlarmVolumeIsAdequate()
            startContinuousRingtone()
            startContinuousVibration()

            val notification = buildAlarmNotification(eventId, title, message)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            isRinging = true
            AppLogger.log(
                this,
                "یادآور رویداد",
                "پخش زنگ پیوسته برای رویداد «$title» آغاز شد"
            )

            handler.removeCallbacks(autoStopRunnable)
            handler.postDelayed(autoStopRunnable, AUTO_STOP_DELAY_MS)
        }

        return START_NOT_STICKY
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                        PowerManager.ACQUIRE_CAUSES_WAKEUP or
                        PowerManager.ON_AFTER_RELEASE,
                "Hamgam:EventAlarmServiceWakeLock"
            )?.apply {
                acquire(AUTO_STOP_DELAY_MS)
            }
        }
    }

    private fun ensureAlarmVolumeIsAdequate() {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
            val minTargetVol = ((maxVol * 0.7f).toInt()).coerceAtLeast(1)
            if (currentVol < minTargetVol) {
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, minTargetVol, 0)
            }
        } catch (_: Exception) {}
    }

    private fun startContinuousRingtone() {
        if (mediaPlayer != null || fallbackRingtone != null) return

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setFlags(AudioAttributes.FLAG_AUDIBILITY_ENFORCED)
            .build()

        val alarmUri: Uri? = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        var playerInitialized = false

        if (alarmUri != null) {
            try {
                mediaPlayer = MediaPlayer().apply {
                    @Suppress("DEPRECATION")
                    setAudioStreamType(AudioManager.STREAM_ALARM)
                    setAudioAttributes(audioAttributes)
                    setDataSource(applicationContext, alarmUri)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    prepare()
                    start()
                }
                playerInitialized = true
            } catch (e: Exception) {
                AppLogger.log(this, "یادآور رویداد", "خطا در بارگذاری مدیاپلیر: ${e.message}", isSuccess = false)
            }
        }

        if (!playerInitialized) {
            try {
                val targetUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) ?: alarmUri
                if (targetUri != null) {
                    fallbackRingtone = RingtoneManager.getRingtone(applicationContext, targetUri)?.apply {
                        @Suppress("DEPRECATION")
                        streamType = AudioManager.STREAM_ALARM
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                            this.audioAttributes = audioAttributes
                        }
                        play()
                    }
                }
            } catch (e: Exception) {
                AppLogger.log(this, "یادآور رویداد", "خطا در اجرای رینگتون جایگزین: ${e.message}", isSuccess = false)
            }
        }
    }

    private fun startContinuousVibration() {
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            val pattern = longArrayOf(0, 800, 400, 800, 400, 1000)
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(pattern, 0)
                vibrator?.vibrate(effect, audioAttributes)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0, audioAttributes)
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {}
    }

    private fun buildAlarmNotification(eventId: String, title: String, message: String): Notification {
        createNotificationChannel()

        val stopIntent = Intent(this, EventAlarmService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            201,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = Intent(this, EventAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            putExtra(EXTRA_EVENT_ID, eventId)
            putExtra(EXTRA_EVENT_TITLE, title)
            putExtra(EXTRA_EVENT_DESC, message)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            eventId.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("⏰ $title")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(contentPendingIntent, true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "⛔ توقف زنگ",
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "زنگ پیوسته یادآور رویدادها",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "پخش پیوسته زنگ یادآور رویدادها تا زمان توقف"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            notificationManager?.createNotificationChannel(channel)
        }
    }

    private fun stopAlarmAndSelf(logReason: String) {
        isRinging = false
        handler.removeCallbacks(autoStopRunnable)

        try {
            mediaPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        } catch (_: Exception) {}
        mediaPlayer = null

        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {}
        fallbackRingtone = null

        try {
            vibrator?.cancel()
        } catch (_: Exception) {}

        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        wakeLock = null

        AppLogger.log(this, "یادآور رویداد", logReason)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        isRinging = false
        handler.removeCallbacks(autoStopRunnable)
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {}
        try {
            fallbackRingtone?.stop()
        } catch (_: Exception) {}
        try {
            vibrator?.cancel()
        } catch (_: Exception) {}
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {}
        super.onDestroy()
    }
}
