package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.calendar.HijriCalendarUtils
import com.example.calendar.PersianCalendarHelper
import com.example.prayer.FajrAlarmManager
import com.example.prayer.PrayerTimesCalculator
import java.util.Calendar

class CalendarPrayerWidgetProvider : AppWidgetProvider() {

    companion object {
        private val ISLAMIC_MONTH_NAMES = listOf(
            "محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی",
            "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان",
            "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه"
        )

        fun updateAllWidgets(context: Context) {
            try {
                val manager = AppWidgetManager.getInstance(context)
                val component = ComponentName(context, CalendarPrayerWidgetProvider::class.java)
                val ids = manager.getAppWidgetIds(component)
                if (ids.isNotEmpty()) {
                    for (appWidgetId in ids) {
                        updateAppWidget(context, manager, appWidgetId)
                    }
                }
            } catch (_: Exception) {}
        }

        internal fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_calendar_prayer)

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
            val hijri = HijriCalendarUtils.persianToIslamic(
                todayJalali.year,
                todayJalali.month,
                todayJalali.day
            )
            val hijriMonth = ISLAMIC_MONTH_NAMES.getOrElse(hijri.month - 1) { "" }
            val hijriText = PersianCalendarHelper.toPersianDigits("${hijri.day} $hijriMonth ${hijri.year}")
            val gregorianText = "${todayGregorian.day} ${todayGregorian.monthName}"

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
                "${nextPrayer.name}: ${nextPrayer.time}"
            )

            views.setTextViewText(R.id.widget_city_name, city.nameFa)
            views.setTextViewText(R.id.widget_jalali_date, jalaliTitle)
            views.setTextViewText(R.id.widget_sub_date, "$hijriText  |  $gregorianText")
            views.setTextViewText(R.id.widget_next_prayer, nextPrayerText)

            views.setTextViewText(R.id.widget_fajr, PersianCalendarHelper.toPersianDigits(prayerTimes.fajr))
            views.setTextViewText(R.id.widget_sunrise, PersianCalendarHelper.toPersianDigits(prayerTimes.sunrise))
            views.setTextViewText(R.id.widget_dhuhr, PersianCalendarHelper.toPersianDigits(prayerTimes.dhuhr))
            views.setTextViewText(R.id.widget_sunset, PersianCalendarHelper.toPersianDigits(prayerTimes.sunset))
            views.setTextViewText(R.id.widget_maghrib, PersianCalendarHelper.toPersianDigits(prayerTimes.maghrib))

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                9910,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        super.onReceive(context, intent)
        val action = intent?.action
        if (action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED
        ) {
            updateAllWidgets(context)
        }
    }
}
