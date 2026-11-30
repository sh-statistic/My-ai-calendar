package com.example.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import java.util.Calendar
import java.util.TimeZone

data class FajrAlarmSettings(
    val isEnabled: Boolean = false,
    val cityName: String = "تهران",
    val offsetMinutesBefore: Int = 5, // Default 5 minutes before Fajr
    val nextAlarmTimestamp: Long = 0L,
    val fajrMode: String = MODE_FULLSCREEN,
    val fajrRingtoneUri: String = "",
    val fajrRingtoneTitle: String = "",
    val dhuhrEnabled: Boolean = false,
    val dhuhrOffsetMinutes: Int = 0,
    val dhuhrMode: String = MODE_NOTIFICATION,
    val dhuhrRingtoneUri: String = "",
    val dhuhrRingtoneTitle: String = "",
    val maghribEnabled: Boolean = false,
    val maghribOffsetMinutes: Int = 0,
    val maghribMode: String = MODE_NOTIFICATION,
    val maghribRingtoneUri: String = "",
    val maghribRingtoneTitle: String = ""
) {
    companion object {
        const val MODE_FULLSCREEN = "fullscreen"
        const val MODE_NOTIFICATION = "notification"
    }
}

object FajrAlarmManager {

    private const val PREFS_NAME = "hamgam_prayer_prefs"
    private const val KEY_ENABLED = "fajr_alarm_enabled"
    private const val KEY_CITY = "fajr_alarm_city"
    private const val KEY_OFFSET = "fajr_alarm_offset_minutes"
    private const val KEY_NEXT_TIMESTAMP = "fajr_alarm_next_timestamp"
    private const val KEY_FAJR_MODE = "fajr_alarm_mode"
    private const val KEY_FAJR_RINGTONE_URI = "fajr_ringtone_uri"
    private const val KEY_FAJR_RINGTONE_TITLE = "fajr_ringtone_title"
    private const val KEY_DHUHR_ENABLED = "dhuhr_alarm_enabled"
    private const val KEY_DHUHR_OFFSET = "dhuhr_alarm_offset_minutes"
    private const val KEY_DHUHR_MODE = "dhuhr_alarm_mode"
    private const val KEY_DHUHR_RINGTONE_URI = "dhuhr_ringtone_uri"
    private const val KEY_DHUHR_RINGTONE_TITLE = "dhuhr_ringtone_title"
    private const val KEY_MAGHRIB_ENABLED = "maghrib_alarm_enabled"
    private const val KEY_MAGHRIB_OFFSET = "maghrib_alarm_offset_minutes"
    private const val KEY_MAGHRIB_MODE = "maghrib_alarm_mode"
    private const val KEY_MAGHRIB_RINGTONE_URI = "maghrib_ringtone_uri"
    private const val KEY_MAGHRIB_RINGTONE_TITLE = "maghrib_ringtone_title"
    private const val ALARM_REQUEST_CODE = 8801
    private const val DHUHR_REQUEST_CODE = 8802
    private const val MAGHRIB_REQUEST_CODE = 8803

    fun getSettings(context: Context): FajrAlarmSettings {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return FajrAlarmSettings(
            isEnabled = prefs.getBoolean(KEY_ENABLED, false),
            cityName = prefs.getString(KEY_CITY, "تهران") ?: "تهران",
            offsetMinutesBefore = prefs.getInt(KEY_OFFSET, 5),
            // A backup restore can store this Long as an Int (JSON drops the
            // type for small numbers); getLong() would then throw
            // ClassCastException on every launch. Read it leniently instead.
            nextAlarmTimestamp = (prefs.all[KEY_NEXT_TIMESTAMP] as? Number)?.toLong() ?: 0L,
            fajrMode = prefs.getString(KEY_FAJR_MODE, FajrAlarmSettings.MODE_FULLSCREEN) ?: FajrAlarmSettings.MODE_FULLSCREEN,
            fajrRingtoneUri = prefs.getString(KEY_FAJR_RINGTONE_URI, "") ?: "",
            fajrRingtoneTitle = prefs.getString(KEY_FAJR_RINGTONE_TITLE, "") ?: "",
            dhuhrEnabled = prefs.getBoolean(KEY_DHUHR_ENABLED, false),
            dhuhrOffsetMinutes = prefs.getInt(KEY_DHUHR_OFFSET, 0),
            dhuhrMode = prefs.getString(KEY_DHUHR_MODE, FajrAlarmSettings.MODE_NOTIFICATION) ?: FajrAlarmSettings.MODE_NOTIFICATION,
            dhuhrRingtoneUri = prefs.getString(KEY_DHUHR_RINGTONE_URI, "") ?: "",
            dhuhrRingtoneTitle = prefs.getString(KEY_DHUHR_RINGTONE_TITLE, "") ?: "",
            maghribEnabled = prefs.getBoolean(KEY_MAGHRIB_ENABLED, false),
            maghribOffsetMinutes = prefs.getInt(KEY_MAGHRIB_OFFSET, 0),
            maghribMode = prefs.getString(KEY_MAGHRIB_MODE, FajrAlarmSettings.MODE_NOTIFICATION) ?: FajrAlarmSettings.MODE_NOTIFICATION,
            maghribRingtoneUri = prefs.getString(KEY_MAGHRIB_RINGTONE_URI, "") ?: "",
            maghribRingtoneTitle = prefs.getString(KEY_MAGHRIB_RINGTONE_TITLE, "") ?: ""
        )
    }

    fun saveSettings(context: Context, settings: FajrAlarmSettings) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_ENABLED, settings.isEnabled)
            .putString(KEY_CITY, settings.cityName)
            .putInt(KEY_OFFSET, settings.offsetMinutesBefore)
            .putLong(KEY_NEXT_TIMESTAMP, settings.nextAlarmTimestamp)
            .putString(KEY_FAJR_MODE, settings.fajrMode)
            .putString(KEY_FAJR_RINGTONE_URI, settings.fajrRingtoneUri)
            .putString(KEY_FAJR_RINGTONE_TITLE, settings.fajrRingtoneTitle)
            .putBoolean(KEY_DHUHR_ENABLED, settings.dhuhrEnabled)
            .putInt(KEY_DHUHR_OFFSET, settings.dhuhrOffsetMinutes)
            .putString(KEY_DHUHR_MODE, settings.dhuhrMode)
            .putString(KEY_DHUHR_RINGTONE_URI, settings.dhuhrRingtoneUri)
            .putString(KEY_DHUHR_RINGTONE_TITLE, settings.dhuhrRingtoneTitle)
            .putBoolean(KEY_MAGHRIB_ENABLED, settings.maghribEnabled)
            .putInt(KEY_MAGHRIB_OFFSET, settings.maghribOffsetMinutes)
            .putString(KEY_MAGHRIB_MODE, settings.maghribMode)
            .putString(KEY_MAGHRIB_RINGTONE_URI, settings.maghribRingtoneUri)
            .putString(KEY_MAGHRIB_RINGTONE_TITLE, settings.maghribRingtoneTitle)
            .apply()

        if (settings.isEnabled) {
            scheduleFajrAlarm(context)
        } else {
            cancelFajrAlarm(context)
        }
        if (settings.dhuhrEnabled) {
            scheduleSinglePrayerAlarm(context, "dhuhr", "اذان ظهر", DHUHR_REQUEST_CODE, settings.cityName, settings.dhuhrOffsetMinutes, settings.dhuhrMode, settings.dhuhrRingtoneUri)
        } else {
            cancelSinglePrayerAlarm(context, DHUHR_REQUEST_CODE, "dhuhr")
        }
        if (settings.maghribEnabled) {
            scheduleSinglePrayerAlarm(context, "maghrib", "اذان مغرب", MAGHRIB_REQUEST_CODE, settings.cityName, settings.maghribOffsetMinutes, settings.maghribMode, settings.maghribRingtoneUri)
        } else {
            cancelSinglePrayerAlarm(context, MAGHRIB_REQUEST_CODE, "maghrib")
        }
        com.example.widget.PersistentCalendarNotifier.refresh(context)
    }

    fun scheduleFajrAlarm(context: Context) {
        val settings = getSettings(context)
        if (!settings.isEnabled) return

        val city = PrayerTimesCalculator.getCityByName(settings.cityName)
        val now = Calendar.getInstance()
        val currentYear = now.get(Calendar.YEAR)
        val currentMonth = now.get(Calendar.MONTH) + 1
        val currentDay = now.get(Calendar.DAY_OF_MONTH)

        val timesToday = PrayerTimesCalculator.calculatePrayerTimes(
            city.latitude, city.longitude, currentYear, currentMonth, currentDay
        )

        // Convert Fajr time into Calendar instance
        val todayFajrTotalMinutes = (timesToday.fajrHour * 60.0).toInt()
        val alarmMinutesToday = todayFajrTotalMinutes - settings.offsetMinutesBefore

        val alarmCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarmMinutesToday / 60)
            set(Calendar.MINUTE, alarmMinutesToday % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // If today's alarm time has already passed, schedule for tomorrow
        if (alarmCal.timeInMillis <= System.currentTimeMillis()) {
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
            val timesTomorrow = PrayerTimesCalculator.calculatePrayerTimes(
                city.latitude, city.longitude,
                tomorrow.get(Calendar.YEAR),
                tomorrow.get(Calendar.MONTH) + 1,
                tomorrow.get(Calendar.DAY_OF_MONTH)
            )
            val tomorrowFajrTotalMinutes = (timesTomorrow.fajrHour * 60.0).toInt()
            val alarmMinutesTomorrow = tomorrowFajrTotalMinutes - settings.offsetMinutesBefore

            alarmCal.timeInMillis = tomorrow.timeInMillis
            alarmCal.set(Calendar.HOUR_OF_DAY, alarmMinutesTomorrow / 60)
            alarmCal.set(Calendar.MINUTE, alarmMinutesTomorrow % 60)
            alarmCal.set(Calendar.SECOND, 0)
            alarmCal.set(Calendar.MILLISECOND, 0)
        }

        val triggerTimeMs = alarmCal.timeInMillis

        // Update stored next timestamp
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_NEXT_TIMESTAMP, triggerTimeMs).apply()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, FajrAlarmReceiver::class.java).apply {
            action = FajrAlarmReceiver.ACTION_FAJR_ALARM
            putExtra("cityName", settings.cityName)
            putExtra("offsetMinutes", settings.offsetMinutesBefore)
            putExtra("prayerType", "fajr")
            putExtra("prayerTitle", "اذان صبح")
            putExtra("alarmMode", settings.fajrMode)
            putExtra("ringtoneUri", settings.fajrRingtoneUri)
        }

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                val showIntent = Intent(context, com.example.MainActivity::class.java).apply {
                    setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                val showPendingIntent = PendingIntent.getActivity(
                    context,
                    ALARM_REQUEST_CODE + 1,
                    showIntent,
                    flags
                )
                val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerTimeMs, showPendingIntent)
                alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMs, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTimeMs, pendingIntent)
            }
            Log.d("FajrAlarmManager", "Fajr alarm scheduled for ${alarmCal.time}")
            val timeFormat = java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.getDefault()).format(alarmCal.time)
            val offsetDesc = when {
                settings.offsetMinutesBefore > 0 -> "${settings.offsetMinutesBefore} دقیقه قبل از اذان"
                settings.offsetMinutesBefore < 0 -> {
                    val after = -settings.offsetMinutesBefore
                    if (after == 60) "۱ ساعت بعد از اذان" else "$after دقیقه بعد از اذان"
                }
                else -> "همزمان با اذان"
            }
            com.example.data.AppLogger.log(
                context,
                "اذان صبح",
                "تنظیم زنگ بیدارباش برای ساعت ${com.example.calendar.PersianCalendarHelper.toPersianDigits(timeFormat)} ($offsetDesc) به افق ${settings.cityName}"
            )
        } catch (e: Exception) {
            Log.e("FajrAlarmManager", "Failed to schedule exact alarm: ${e.message}")
            com.example.data.AppLogger.log(
                context,
                "اذان صبح",
                "خطا در زمان‌بندی آلارم: ${e.message}",
                isSuccess = false
            )
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMs, pendingIntent)
                }
            } catch (_: Exception) {}
        }
    }

    fun cancelFajrAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, FajrAlarmReceiver::class.java).apply {
            action = FajrAlarmReceiver.ACTION_FAJR_ALARM
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
        alarmManager.cancel(pendingIntent)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong(KEY_NEXT_TIMESTAMP, 0L).apply()

        com.example.data.AppLogger.log(
            context,
            "اذان صبح",
            "زنگ بیدارباش اذان صبح غیرفعال شد"
        )
    }

    fun scheduleAllEnabledAlarms(context: Context) {
        val settings = getSettings(context)
        if (settings.isEnabled) scheduleFajrAlarm(context)
        if (settings.dhuhrEnabled) {
            scheduleSinglePrayerAlarm(context, "dhuhr", "اذان ظهر", DHUHR_REQUEST_CODE, settings.cityName, settings.dhuhrOffsetMinutes, settings.dhuhrMode, settings.dhuhrRingtoneUri)
        }
        if (settings.maghribEnabled) {
            scheduleSinglePrayerAlarm(context, "maghrib", "اذان مغرب", MAGHRIB_REQUEST_CODE, settings.cityName, settings.maghribOffsetMinutes, settings.maghribMode, settings.maghribRingtoneUri)
        }
    }

    fun scheduleSinglePrayerAlarm(
        context: Context,
        prayerType: String,
        prayerTitle: String,
        requestCode: Int,
        cityName: String,
        offsetMinutes: Int,
        alarmMode: String,
        ringtoneUri: String = ""
    ) {
        val city = PrayerTimesCalculator.getCityByName(cityName)
        val now = Calendar.getInstance()
        val timesToday = PrayerTimesCalculator.calculatePrayerTimes(
            city.latitude, city.longitude,
            now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH)
        )
        val hourDouble = when (prayerType) {
            "dhuhr" -> timesToday.dhuhrHour
            "maghrib" -> timesToday.maghribHour
            else -> timesToday.fajrHour
        }
        val alarmMinutesToday = (hourDouble * 60.0).toInt() - offsetMinutes
        val alarmCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, alarmMinutesToday / 60)
            set(Calendar.MINUTE, alarmMinutesToday % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (alarmCal.timeInMillis <= System.currentTimeMillis()) {
            val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1) }
            val timesTomorrow = PrayerTimesCalculator.calculatePrayerTimes(
                city.latitude, city.longitude,
                tomorrow.get(Calendar.YEAR), tomorrow.get(Calendar.MONTH) + 1, tomorrow.get(Calendar.DAY_OF_MONTH)
            )
            val tHour = when (prayerType) {
                "dhuhr" -> timesTomorrow.dhuhrHour
                "maghrib" -> timesTomorrow.maghribHour
                else -> timesTomorrow.fajrHour
            }
            val alarmMinutesTomorrow = (tHour * 60.0).toInt() - offsetMinutes
            alarmCal.timeInMillis = tomorrow.timeInMillis
            alarmCal.set(Calendar.HOUR_OF_DAY, alarmMinutesTomorrow / 60)
            alarmCal.set(Calendar.MINUTE, alarmMinutesTomorrow % 60)
            alarmCal.set(Calendar.SECOND, 0)
            alarmCal.set(Calendar.MILLISECOND, 0)
        }

        val triggerTimeMs = alarmCal.timeInMillis
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, FajrAlarmReceiver::class.java).apply {
            action = FajrAlarmReceiver.ACTION_FAJR_ALARM
            putExtra("cityName", cityName)
            putExtra("offsetMinutes", offsetMinutes)
            putExtra("prayerType", prayerType)
            putExtra("prayerTitle", prayerTitle)
            putExtra("alarmMode", alarmMode)
            putExtra("ringtoneUri", ringtoneUri)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerTimeMs, pendingIntent)
            } else {
                alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerTimeMs, pendingIntent)
            }
        } catch (_: Exception) {}
    }

    private fun cancelSinglePrayerAlarm(context: Context, requestCode: Int, prayerType: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, FajrAlarmReceiver::class.java).apply {
            action = FajrAlarmReceiver.ACTION_FAJR_ALARM
            putExtra("prayerType", prayerType)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getBroadcast(context, requestCode, intent, flags)
        alarmManager.cancel(pendingIntent)
    }
}
