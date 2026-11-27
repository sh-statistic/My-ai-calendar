package com.example.widget

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.calendar.HijriCalendarUtils
import com.example.calendar.PersianCalendarHelper
import com.example.calendar.PersianOccasionsHelper
import com.example.prayer.FajrAlarmManager
import com.example.prayer.PrayerTimesCalculator
import java.util.Calendar

object PersistentCalendarNotifier {

    private const val PREFS_NAME = "persistent_calendar_notif_prefs"
    private const val KEY_ENABLED = "enabled"

    private const val TAG = "PersistentCalendarNotif"
    const val CHANNEL_ID = "persistent_calendar_v2"
    const val NOTIFICATION_ID = 9920
    const val ACTION_REFRESH = "com.example.ACTION_REFRESH_PERSISTENT_NOTIF"

    private val ISLAMIC_MONTH_NAMES = listOf(
        "محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی",
        "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان",
        "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه"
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

            val todayJalali = PersianCalendarHelper.getCurrentJalaliDate()
            val dowIndex = PersianCalendarHelper.getPersianDayOfWeek(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            )
            val weekdayName = PersianCalendarHelper.WEEKDAY_NAMES_PERSIAN.getOrElse(dowIndex) { "" }
            val jalaliTitle = PersianCalendarHelper.toPersianDigits(
                "$weekdayName ${todayJalali.day} ${todayJalali.monthName} ${todayJalali.year}"
            )

            val todayGregorian = PersianCalendarHelper.getCurrentGregorianDate()
            val hijri = PersianOccasionsHelper.getHijriDate(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            ) ?: HijriCalendarUtils.persianToIslamic(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            )
            val hijriMonth = ISLAMIC_MONTH_NAMES.getOrElse(hijri.month - 1) { "" }
            val hijriShort = PersianCalendarHelper.toPersianDigits("${hijri.day} $hijriMonth")
            val hijriFull = PersianCalendarHelper.toPersianDigits("${hijri.day} $hijriMonth ${hijri.year}")
            val gregorianShort = "${todayGregorian.day} ${todayGregorian.monthName.take(3)}"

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
            val nextPrayerText = PersianCalendarHelper.toPersianDigits(
                "${nextPrayer.name} ${nextPrayer.time}"
            )

            val collapsedViews = RemoteViews(context.packageName, R.layout.notification_calendar_collapsed).apply {
                setTextViewText(R.id.notif_jalali_date, jalaliTitle)
                setTextViewText(R.id.notif_sub_info, "${city.nameFa}  •  $hijriShort  •  $gregorianShort")
                setTextViewText(R.id.notif_next_prayer, nextPrayerText)
            }

            val expandedViews = RemoteViews(context.packageName, R.layout.notification_calendar_expanded).apply {
                setTextViewText(R.id.notif_exp_jalali_date, jalaliTitle)
                setTextViewText(R.id.notif_exp_sub_info, "${city.nameFa}  •  $hijriFull  •  $gregorianShort")
                setTextViewText(R.id.notif_exp_next_prayer, nextPrayerText)

                setTextViewText(R.id.notif_fajr, PersianCalendarHelper.toPersianDigits(prayerTimes.fajr))
                setTextViewText(R.id.notif_sunrise, PersianCalendarHelper.toPersianDigits(prayerTimes.sunrise))
                setTextViewText(R.id.notif_dhuhr, PersianCalendarHelper.toPersianDigits(prayerTimes.dhuhr))
                setTextViewText(R.id.notif_sunset, PersianCalendarHelper.toPersianDigits(prayerTimes.sunset))
                setTextViewText(R.id.notif_maghrib, PersianCalendarHelper.toPersianDigits(prayerTimes.maghrib))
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

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_calendar)
                .setContentTitle(jalaliTitle)
                .setContentText("${city.nameFa} • $nextPrayerText")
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
                .build()

            nm.notify(NOTIFICATION_ID, notification)
            scheduleNextRefresh(context, prayerTimes, now)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to post persistent notification: ${e.message}", e)
        }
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

    private fun scheduleNextRefresh(
        context: Context,
        prayerTimes: com.example.prayer.PrayerTimes,
        now: Calendar
    ) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val nowMs = now.timeInMillis

            // Candidate refresh times: 1 minute after each prayer time today, plus midnight (00:00:05 tomorrow)
            val candidates = mutableListOf<Long>()
            val times = listOf(
                prayerTimes.fajr,
                prayerTimes.sunrise,
                prayerTimes.dhuhr,
                prayerTimes.sunset,
                prayerTimes.maghrib
            )
            for (t in times) {
                val parts = t.split(":")
                if (parts.size == 2) {
                    val h = parts[0].toIntOrNull() ?: continue
                    val m = parts[1].toIntOrNull() ?: continue
                    val cal = (now.clone() as Calendar).apply {
                        set(Calendar.HOUR_OF_DAY, h)
                        set(Calendar.MINUTE, m)
                        set(Calendar.SECOND, 5)
                        set(Calendar.MILLISECOND, 0)
                        add(Calendar.MINUTE, 1)
                    }
                    if (cal.timeInMillis > nowMs + 5000L) {
                        candidates.add(cal.timeInMillis)
                    }
                }
            }

            // Midnight tomorrow
            val midnight = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
            }
            candidates.add(midnight.timeInMillis)

            val nextTrigger = candidates.minOrNull() ?: return
            val pi = refreshPendingIntent(context)
            alarmManager.set(AlarmManager.RTC, nextTrigger, pi)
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
