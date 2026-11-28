package com.example.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object AppLogger {
    fun log(context: Context, source: String, details: String, isSuccess: Boolean = true) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getInstance(context.applicationContext)
                db.syncLogDao().insertLog(
                    SyncLogEntity(
                        source = source,
                        details = details,
                        isSuccess = isSuccess
                    )
                )
            } catch (_: Exception) {}
        }
    }

    fun toLatinDigits(text: String): String {
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val arabic = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val idxP = persian.indexOf(ch)
            val idxA = arabic.indexOf(ch)
            when {
                idxP >= 0 -> sb.append(('0'.code + idxP).toChar())
                idxA >= 0 -> sb.append(('0'.code + idxA).toChar())
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun localizeSource(source: String, isFa: Boolean): String {
        if (isFa) return source
        return when (source.trim()) {
            "یادآور رویداد" -> "Event Reminder"
            "اذان صبح" -> "Fajr Alarm"
            "سیستم" -> "System"
            "همگام‌سازی", "همگام سازی" -> "Sync"
            "پشتیبان‌گیری", "بکاپ" -> "Backup"
            "آپدیت" -> "Update"
            else -> toLatinDigits(source)
        }
    }

    fun localizeDetails(details: String, isFa: Boolean): String {
        if (isFa) return details
        val s = toLatinDigits(details)

        return when {
            s.startsWith("دریافت آلارم برای رویداد «") -> {
                val title = s.substringAfter("«").substringBefore("»")
                "Alarm triggered for event \"$title\""
            }
            s.startsWith("پخش زنگ پیوسته برای رویداد «") -> {
                val title = s.substringAfter("«").substringBefore("»")
                "Continuous reminder alarm started for \"$title\""
            }
            s.startsWith("تنظیم زنگ برای «") -> {
                val title = s.substringAfter("«").substringBefore("»")
                val timePart = s.substringAfter("» در ", "")
                if (timePart.isNotEmpty()) "Scheduled alarm for \"$title\" at $timePart"
                else "Scheduled alarm for \"$title\""
            }
            s.startsWith("خطا در تنظیم زنگ «") -> {
                val title = s.substringAfter("«").substringBefore("»")
                val err = s.substringAfter(": ", "")
                "Failed to schedule alarm for \"$title\": $err"
            }
            s.startsWith("بازآرایی زنگ یادآور برای ") -> {
                val count = Regex("\\d+").find(s)?.value ?: "0"
                "Re-armed reminder alarms for $count active events"
            }
            s.startsWith("خطا در اجرای سرویس زنگ، نمایش اعلان جایگزین:") ->
                "Alarm service error; showing fallback notification: ${s.substringAfter(": ")}"
            s.startsWith("خطا در بارگذاری مدیاپلیر:") ->
                "MediaPlayer load error: ${s.substringAfter(": ")}"
            s.startsWith("خطا در اجرای رینگتون جایگزین:") ->
                "Fallback ringtone error: ${s.substringAfter(": ")}"
            s.startsWith("خطا در فال‌بک مدیاپلیر:") ->
                "MediaPlayer fallback error: ${s.substringAfter(": ")}"
            s.startsWith("خطا در اجرای فال‌بک رینگتون:") ->
                "Ringtone fallback error: ${s.substringAfter(": ")}"
            s == "زنگ بیدارباش اذان صبح غیرفعال شد" ->
                "Fajr wake-up alarm disabled"
            s == "زنگ بیدارباش اذان صبح متوقف شد" ->
                "Fajr wake-up alarm stopped"
            s.startsWith("زنگ یادآور") && s.contains("متوقف شد") ->
                "Event reminder alarm stopped"
            s.startsWith("تنظیم زنگ بیدارباش برای ساعت ") -> {
                val rest = s.removePrefix("تنظیم زنگ بیدارباش برای ساعت ")
                    .replace("دقیقه قبل از اذان", "min before Fajr")
                    .replace("دقیقه بعد از اذان", "min after Fajr")
                    .replace("همزمان با اذان", "at Fajr")
                    .replace(" به افق ", " • City: ")
                "Fajr alarm set for $rest"
            }
            s.startsWith("خطا در زمان‌بندی آلارم:") ->
                "Alarm scheduling error: ${s.substringAfter(": ")}"
            s.startsWith("زمان بیدارباش فرارسید") -> {
                val city = s.substringAfter("شهر: ", "").substringBefore(")")
                if (city.isNotEmpty()) "Fajr wake-up time reached (City: $city). Starting alarm service..."
                else "Fajr wake-up time reached. Starting alarm service..."
            }
            s.startsWith("خطا در باز کردن صفحه بیدارباش:") ->
                "Failed to open wake-up screen: ${s.substringAfter(": ")}"
            s.startsWith("محدودیت اجرای سرویس پس‌زمینه") ->
                "Background service restriction; playing via system notification: ${s.substringAfter(": ")}"
            s.startsWith("همگام‌سازی ") && s.contains("مورد با شناسه مبدأ") -> {
                val count = Regex("\\d+").find(s)?.value ?: "0"
                val srcId = s.substringAfter("شناسه مبدأ ").trim()
                "Synced $count items from source ID $srcId"
            }
            else -> s
        }
    }
}
