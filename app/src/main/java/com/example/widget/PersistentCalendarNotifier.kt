package com.example.widget

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.calendar.HijriCalendarUtils
import com.example.calendar.PersianCalendarHelper
import com.example.calendar.PersianOccasionsHelper
import com.example.prayer.FajrAlarmManager
import com.example.prayer.PrayerTimesCalculator
import com.example.settings.AppPreferences
import java.util.Calendar

object PersistentCalendarNotifier {

    private const val PREFS_NAME = "persistent_calendar_notif_prefs"
    private const val KEY_ENABLED = "enabled"

    private const val TAG = "PersistentCalendarNotif"
    const val CHANNEL_ID = "persistent_calendar_v2"
    const val NOTIFICATION_ID = 9920
    const val ACTION_REFRESH = "com.example.ACTION_REFRESH_PERSISTENT_NOTIF"

    private val ISLAMIC_MONTH_NAMES_EN = listOf(
        "Muharram", "Safar", "Rabi' I", "Rabi' II",
        "Jumada I", "Jumada II", "Rajab", "Sha'ban",
        "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
    )

    private val WEEKDAY_NAMES_EN = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")

    private val PERSIAN_MONTH_NAMES_EN = listOf(
        "Farvardin", "Ordibehesht", "Khordad", "Tir", "Mordad", "Shahrivar",
        "Mehr", "Aban", "Azar", "Dey", "Bahman", "Esfand"
    )

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply()
        if (enabled) {
            refresh(context)
        } else {
            cancel(context)
        }
    }

    /**
     * Checks whether notifications are allowed for this app (and its persistent channel on Android 8+)
     * at the Android OS level.
     */
    fun areSystemNotificationsEnabled(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val channel = nm?.getNotificationChannel(CHANNEL_ID)
            if (channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE) {
                return false
            }
        }
        return true
    }

    /**
     * Opens the Android system notification settings screen for this app.
     */
    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent("android.settings.APP_NOTIFICATION_SETTINGS").apply {
                putExtra("app_package", context.packageName)
                putExtra("app_uid", context.applicationInfo.uid)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(fallback)
            } catch (_: Exception) {}
        }
    }

    fun cancel(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(NOTIFICATION_ID)
            cancelScheduledRefresh(context)
        } catch (_: Exception) {}
    }

    fun refresh(context: Context) {
        try {
            if (!isEnabled(context)) {
                cancel(context)
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureChannel(nm)

            val isFa = AppPreferences.getAppLanguage(context) == "fa"
            val todayJalali = PersianCalendarHelper.getCurrentJalaliDate()
            val dowIndex = PersianCalendarHelper.getPersianDayOfWeek(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            )
            val weekdayName = if (isFa) {
                PersianCalendarHelper.WEEKDAY_NAMES_PERSIAN.getOrElse(dowIndex) { "" }
            } else {
                WEEKDAY_NAMES_EN.getOrElse(dowIndex) { "" }
            }
            val todayGregorian = PersianCalendarHelper.getCurrentGregorianDate()
            val jalaliTitle = if (isFa) {
                PersianCalendarHelper.toPersianDigits(
                    "$weekdayName ${todayJalali.day} ${todayJalali.monthName} ${todayJalali.year}"
                )
            } else {
                val pMonthEn = PERSIAN_MONTH_NAMES_EN.getOrElse(todayJalali.month - 1) { todayJalali.monthName }
                "$weekdayName, ${todayGregorian.day} ${todayGregorian.monthName.take(3)} (${todayJalali.day} $pMonthEn)"
            }

            val hijri = PersianOccasionsHelper.getHijriDate(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            ) ?: HijriCalendarUtils.persianToIslamic(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            )
            val islamicMonths = listOf(
                "محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی",
                "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان",
                "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه"
            )
            val hijriFull = if (isFa) {
                val hMonth = islamicMonths.getOrElse(hijri.month - 1) { "" }
                PersianCalendarHelper.toPersianDigits("${hijri.day} $hMonth ${hijri.year}")
            } else {
                val hMonthEn = ISLAMIC_MONTH_NAMES_EN.getOrElse(hijri.month - 1) { "" }
                "${hijri.day} $hMonthEn ${hijri.year}"
            }
            val gregorianShort = "\u202A${todayGregorian.day} ${todayGregorian.monthName.take(3)} ${todayGregorian.year}\u202C"

            val cityName = FajrAlarmManager.getSettings(context).cityName
            val city = PrayerTimesCalculator.getCityByName(cityName)
            val prayerTimes = PrayerTimesCalculator.calculatePrayerTimes(
                city.latitude,
                city.longitude,
                todayGregorian.year,
                todayGregorian.month,
                todayGregorian.day
            )

            val now = Calendar.getInstance()
            val nextPrayer = PrayerTimesCalculator.getNextPrayer(
                prayerTimes,
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE)
            )
            val remainingText = formatRemainingText(nextPrayer.name, nextPrayer.remainingMinutes, isFa)

            val collapsedViews = RemoteViews(context.packageName, R.layout.notification_calendar_collapsed).apply {
                setTextViewText(R.id.notif_jalali_date, jalaliTitle)
                setTextViewText(R.id.notif_next_prayer, remainingText)
            }

            val expandedViews = RemoteViews(context.packageName, R.layout.notification_calendar_expanded).apply {
                setTextViewText(R.id.notif_exp_jalali_date, jalaliTitle)
                setTextViewText(R.id.notif_exp_sub_info, "$hijriFull  •  $gregorianShort")
                setTextViewText(R.id.notif_exp_next_prayer, remainingText)

                setTextViewText(R.id.notif_lbl_fajr, if (isFa) "صبح" else "Fajr")
                setTextViewText(R.id.notif_lbl_sunrise, if (isFa) "طلوع" else "Sunrise")
                setTextViewText(R.id.notif_lbl_dhuhr, if (isFa) "ظهر" else "Dhuhr")
                setTextViewText(R.id.notif_lbl_sunset, if (isFa) "غروب" else "Sunset")
                setTextViewText(R.id.notif_lbl_maghrib, if (isFa) "مغرب" else "Maghrib")
                setTextViewText(R.id.notif_lbl_midnight, if (isFa) "نیمه‌شب" else "Midnight")

                setTextViewText(R.id.notif_fajr, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.fajr) else prayerTimes.fajr)
                setTextViewText(R.id.notif_sunrise, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.sunrise) else prayerTimes.sunrise)
                setTextViewText(R.id.notif_dhuhr, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.dhuhr) else prayerTimes.dhuhr)
                setTextViewText(R.id.notif_sunset, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.sunset) else prayerTimes.sunset)
                setTextViewText(R.id.notif_maghrib, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.maghrib) else prayerTimes.maghrib)
                setTextViewText(R.id.notif_midnight, if (isFa) PersianCalendarHelper.toPersianDigits(prayerTimes.midnight) else prayerTimes.midnight)
            }

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPendingIntent = PendingIntent.getActivity(
                context,
                9921,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dayIcon = createDayNumberIcon(todayJalali.day, isFa)

            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(dayIcon)
                .setColor(0xFFD97706.toInt())
                .setContentTitle(jalaliTitle)
                .setContentText(remainingText)
                .setOngoing(true)
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(collapsedViews)
                .setCustomBigContentView(expandedViews)
                .setContentIntent(openAppPendingIntent)

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                // On Android 6 (pre-DecoratedCustomViewStyle), provide a matching amber circle largeIcon
                // so the left icon slot isn't left blank.
                builder.setLargeIcon(createCircleDayBitmap(todayJalali.day, isFa))
            }

            val notification = builder.build()

            nm.notify(NOTIFICATION_ID, notification)
            scheduleNextRefresh(context, now)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post persistent notification: ${e.message}", e)
        }
    }

    private fun createDayNumberIcon(day: Int, isFa: Boolean): IconCompat {
        val size = 72
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val text = if (isFa) PersianCalendarHelper.toPersianDigits(day.toString()) else day.toString()

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (text.length == 1) 58f else 46f
        }
        val fm = paint.fontMetrics
        val y = (size - (fm.ascent + fm.descent)) / 2f
        canvas.drawText(text, size / 2f, y, paint)
        return IconCompat.createWithBitmap(bitmap)
    }

    private fun createCircleDayBitmap(day: Int, isFa: Boolean): Bitmap {
        val size = 128
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD97706.toInt()
        }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 4f, bgPaint)
        val text = if (isFa) PersianCalendarHelper.toPersianDigits(day.toString()) else day.toString()
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = if (text.length == 1) 70f else 56f
        }
        val fm = textPaint.fontMetrics
        val y = (size - (fm.ascent + fm.descent)) / 2f
        canvas.drawText(text, size / 2f, y, textPaint)
        return bitmap
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Remove old low-importance channel if present
            if (nm.getNotificationChannel("persistent_calendar_status") != null) {
                nm.deleteNotificationChannel("persistent_calendar_status")
            }
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "نوار دائمی تاریخ و اوقات شرعی",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "نمایش دائمی تاریخ روز و اوقات شرعی در نوار اعلان بالای گوشی"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun formatRemainingText(prayerName: String, remainingMinutes: Int, isFa: Boolean): String {
        val shortName = if (isFa) {
            when {
                prayerName.contains("صبح") -> "صبح"
                prayerName.contains("طلوع") -> "طلوع"
                prayerName.contains("ظهر") -> "ظهر"
                prayerName.contains("غروب") -> "غروب"
                prayerName.contains("مغرب") -> "مغرب"
                prayerName.contains("نیمه‌شب") -> "نیمه‌شب"
                else -> prayerName
            }
        } else {
            when {
                prayerName.contains("صبح") -> "Fajr"
                prayerName.contains("طلوع") -> "Sunrise"
                prayerName.contains("ظهر") -> "Dhuhr"
                prayerName.contains("غروب") -> "Sunset"
                prayerName.contains("مغرب") -> "Maghrib"
                prayerName.contains("نیمه‌شب") -> "Midnight"
                else -> prayerName
            }
        }
        return if (isFa) {
            val raw = when {
                remainingMinutes <= 0 -> "هم‌اکنون $shortName"
                remainingMinutes < 60 -> "$remainingMinutes د تا $shortName"
                else -> {
                    val h = remainingMinutes / 60
                    val m = remainingMinutes % 60
                    String.format(java.util.Locale.US, "%d:%02d تا %s", h, m, shortName)
                }
            }
            PersianCalendarHelper.toPersianDigits(raw)
        } else {
            when {
                remainingMinutes <= 0 -> "Now: $shortName"
                remainingMinutes < 60 -> "${remainingMinutes}m to $shortName"
                else -> {
                    val h = remainingMinutes / 60
                    val m = remainingMinutes % 60
                    String.format(java.util.Locale.US, "%d:%02d to %s", h, m, shortName)
                }
            }
        }
    }

    private fun scheduleNextRefresh(
        context: Context,
        now: Calendar
    ) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val nextMinute = (now.clone() as Calendar).apply {
                set(Calendar.SECOND, 2)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.MINUTE, 1)
            }
            val pi = refreshPendingIntent(context)
            alarmManager.set(AlarmManager.RTC, nextMinute.timeInMillis, pi)
        } catch (_: Exception) {}
    }

    private fun cancelScheduledRefresh(context: Context) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            alarmManager.cancel(refreshPendingIntent(context))
        } catch (_: Exception) {}
    }

    private fun refreshPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, PersistentCalendarRefreshReceiver::class.java).apply {
            action = ACTION_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            9922,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
