package com.example.calendar

import kotlin.math.ceil
import kotlin.math.floor

/**
 * مبدّل تقویم هجری قمری ↔ هجری شمسی (جلالی)
 *
 * مناسبت‌های مذهبی بر اساس تاریخ قمری ثابت هستند (مثلاً عاشورا همیشه ۱۰ محرم است).
 * این کلاس تاریخ‌های قمری را برای هر سال شمسی به صورت خودکار محاسبه می‌کند
 * و دیگر نیازی به آپدیت دستی نیست.
 *
 * از الگوریتم تقویم جدولی اسلامی (Tabular Islamic Calendar) استفاده می‌کند.
 * توجه: تقویم رسمی ایران رصدی (بر اساس رؤیت هلال ماه) است و ممکن است
 * تا ±۱ روز با محاسبات جدولی تفاوت داشته باشد.
 */
object HijriCalendarUtils {

    data class SimpleDate(val year: Int, val month: Int, val day: Int)

    // ========== ثوابت تقویمی ==========
    // Persian (Jalali) epoch: JDN of reference point for the 2820-year cycle
    private const val PERSIAN_EPOCH = 1948320L
    // Islamic (Hijri) epoch: JDN for 1 Muharram 1 AH
    private const val ISLAMIC_EPOCH = 1948439L

    // ========== مناسبت‌های مذهبی بر اساس تاریخ ثابت قمری ==========

    data class HijriOccasion(
        val hijriMonth: Int,   // ماه قمری (۱=محرم ... ۱۲=ذی‌الحجه)
        val hijriDay: Int,     // روز قمری
        val title: String,
        val isHoliday: Boolean = true,
        val startYear: Int = 0 // سال شمسی شروع اعتبار مناسبت (۰ یعنی همیشه معتبر)
    )

    /**
     * لیست مناسبت‌های مذهبی بر اساس تاریخ ثابت قمری؛ تعطیل‌های رسمی با isHoliday = true
     * و مناسبت‌های غیرتعطیل با isHoliday = false مشخص شده‌اند.
     */
    val HIJRI_OCCASIONS = listOf(
        // ─── محرم (ماه ۱) ───
        HijriOccasion(1, 9, "تاسوعای حسینی"),
        HijriOccasion(1, 10, "عاشورای حسینی"),
        HijriOccasion(1, 12, "شهادت حضرت امام زین‌العابدین (ع)", isHoliday = false), // مناسبت است، تعطیل رسمی نیست

        // ─── صفر (ماه ۲) ───
        HijriOccasion(2, 20, "اربعین حسینی"),
        HijriOccasion(2, 28, "رحلت حضرت رسول اکرم (ص) و شهادت امام حسن مجتبی (ع)"),
        // شهادت امام رضا (ع) در آخرین روز ماه صفر (۲۹ یا ۳۰) به صورت پویا در getOccasionsForYear محاسبه می‌شود

        // ─── ربیع‌الاول (ماه ۳) ───
        HijriOccasion(3, 8, "شهادت حضرت امام حسن عسکری (ع) و آغاز امامت حضرت مهدی (عج)"),
        HijriOccasion(3, 17, "میلاد حضرت رسول اکرم (ص) و امام جعفر صادق (ع) / هفته وحدت"),

        // ─── جمادی‌الثانی (ماه ۶) ───
        HijriOccasion(6, 3, "شهادت حضرت فاطمه زهرا (س)"),

        // ─── رجب (ماه ۷) ───
        HijriOccasion(7, 13, "ولادت حضرت امام علی (ع) و روز پدر"),
        HijriOccasion(7, 27, "مبعث حضرت رسول اکرم (ص)"),

        // ─── شعبان (ماه ۸) ───
        HijriOccasion(8, 15, "ولادت با سعادت حضرت قائم عجل‌الله تعالی فرجه (نیمه شعبان)"),

        // ─── رمضان (ماه ۹) ───
        HijriOccasion(9, 21, "شهادت حضرت علی (ع)"),

        // ─── شوال (ماه ۱۰) ───
        HijriOccasion(10, 1, "عید سعید فطر"),
        HijriOccasion(10, 2, "تعطیلی به مناسبت عید سعید فطر"),
        HijriOccasion(10, 25, "شهادت حضرت امام جعفر صادق (ع)"),

        // ─── ذی‌الحجه (ماه ۱۲) ───
        HijriOccasion(12, 10, "عید سعید قربان"),
        HijriOccasion(12, 18, "عید سعید غدیر خم"),

        // ─── مناسبت‌های غیرتعطیل (از تقویم رسمی) ───
        // ─── محرم (غیرتعطیل) ───
        HijriOccasion(1, 1, "آغاز سال هجری قمری", isHoliday = false),
        HijriOccasion(1, 1, "روز شعر و ادبیات آیینی", isHoliday = false),
        HijriOccasion(1, 1, "روز بزرگداشت محتشم کاشانی", isHoliday = false),
        HijriOccasion(1, 2, "ورود امام حسین علیه السلام به کربلا (61 هـ ق)", isHoliday = false),
        HijriOccasion(1, 2, "روز امر به معروف و نهی از منکر", isHoliday = false),
        HijriOccasion(1, 11, "روز تجلیل از اسرا و مفقودان", isHoliday = false),
        HijriOccasion(1, 12, "ورود اسیران کربلا به کوفه(61 هـ ق)", isHoliday = false),
        HijriOccasion(1, 25, "شهادت حضرت امام زین العابدین علیه السلام (95 هـ ق - به روایتی)", isHoliday = false),
        HijriOccasion(1, 25, "یادروز قیام مردم سیستان به خون خواهی شهدای کربلا (62 هـ ق)", isHoliday = false),
        // ─── صفر (غیرتعطیل) ───
        HijriOccasion(2, 3, "ولادت حضرت امام محمدباقر علیه السلام( 57 هـ ق - به روایتی)", isHoliday = false),
        HijriOccasion(2, 5, "شهادت حضرت رقیه (س) دختر سه ساله امام حسین علیه السلام(61 هـ ق)", isHoliday = false),
        HijriOccasion(2, 7, "شهادت حضرت امام حسن مجتبی علیه السلام (50 هـ ق) (به روایتی)", isHoliday = false),
        HijriOccasion(2, 7, "روز بزرگداشت سلمان فارسی", isHoliday = false),
        HijriOccasion(2, 9, "شهادت عمار بن یاسر(37 هـ ق)", isHoliday = false),
        HijriOccasion(2, 20, "ورود جابربن عبدالله انصاری به کربلا (61 هـ ق)", isHoliday = false),
        // ─── ربیع‌الاول (غیرتعطیل) ───
        HijriOccasion(3, 1, "هجرت حضرت رسول اکرم صلی الله علیه و آله از مکه به مدینه", isHoliday = false),
        HijriOccasion(3, 1, "شهادت حضرت امام حسن عسکری علیه السلام (به روایتی)", isHoliday = false),
        HijriOccasion(3, 4, "خروج حضرت رسول اکرم صلی الله علیه و آله از غار(ثور) و حرکت به سوی مدینه (1 هـ ق)", isHoliday = false),
        HijriOccasion(3, 5, "وفات سکینه خاتون دختر امام حسین علیه السلام (117 هـ ق)", isHoliday = false),
        HijriOccasion(3, 10, "ازدواج رسول اکرم صلی الله علیه و آله با حضرت خدیجه کبری سلام الله علیها", isHoliday = false),
        HijriOccasion(3, 12, "ولادت حضرت رسول اکرم صلی الله علیه و آله به روایت اهل سنت(53 سال قبل از هجرت) -  آغاز هفته وحدت", isHoliday = false),
        HijriOccasion(3, 16, "روز وقف", isHoliday = false),
        HijriOccasion(3, 22, "غزوه بنی النضیر", isHoliday = false),
        HijriOccasion(3, 26, "صلح حضرت امام حسن مجتبی علیه السلام (41 هـ ق)", isHoliday = false),
        // ─── ربیع‌الثانی (غیرتعطیل) ───
        HijriOccasion(4, 4, "ولادت حضرت عبدالعظیم حسنی علیه السلام", isHoliday = false),
        HijriOccasion(4, 8, "ولادت حضرت امام حسن عسکری علیه السلام (232 هـ ق)", isHoliday = false),
        HijriOccasion(4, 10, "وفات حضرت معصومه سلام الله علیها (201 هـ ق)", isHoliday = false),
        HijriOccasion(4, 10, "میلاد حضرت امام حسن عسکری علیه السلام به روایتی (232 هـ ق)", isHoliday = false),
        // ─── جمادی‌الاول (غیرتعطیل) ───
        HijriOccasion(5, 5, "ولادت حضرت زینب سلام الله علیها (5 هـ ق) و روز پرستار", isHoliday = false),
        HijriOccasion(5, 10, "جنگ جمل(36 هـ ق)", isHoliday = false),
        HijriOccasion(5, 13, "شهادت حضرت فاطمة زهرا سلام االله علیها (11 هـ ق) به روایتی", isHoliday = false),
        HijriOccasion(5, 15, "ولادت حضرت سجاد علیه السلام به روایتی (38 هـ ق)", isHoliday = false),
        HijriOccasion(5, 27, "رحلت حضرت عبدالمطلب (ع) جد پیامبر اکرم حضرت محمد صلی الله علیه و آله", isHoliday = false),
        // ─── جمادی‌الثانی (غیرتعطیل) ───
        HijriOccasion(6, 13, "سالروز وفات حضرت ام البنین سلام الله علیها", isHoliday = false),
        HijriOccasion(6, 13, "روز تکریم مادران و همسران شهدا", isHoliday = false),
        HijriOccasion(6, 20, "ولادت حضرت فاطمه زهرا سلام الله علیها (هشتم قبل از هجرت) و روز زن", isHoliday = false),
        HijriOccasion(6, 20, "تولد حضرت امام خمینی(رحمة الله علیه) رهبر کبیر انقلاب اسلامی(1320 هـ ق)", isHoliday = false),
        HijriOccasion(6, 29, "رحلت حضرت ام کلثوم سلام الله علیها، دختر بزرگوار امام علی علیه اسلام و حضرت فاطمه زهرا سلام الله علیها", isHoliday = false),
        // ─── رجب (غیرتعطیل) ───
        HijriOccasion(7, 1, "ولادت حضرت امام محمد باقر علیه السلام (57 هـ ق)", isHoliday = false),
        HijriOccasion(7, 1, "شروع ماه رجب", isHoliday = false),
        HijriOccasion(7, 3, "شهادت حضرت امام علی النقی الهادی علیه السلام (254 هـ ق)", isHoliday = false),
        // لیلة الرغائب (اولین پنجشنبه ماه رجب) به صورت پویا در getOccasionsForYear محاسبه می‌شود
        HijriOccasion(7, 10, "ولادت حضرت امام محمد تقی علیه السلام (جواد الائمه) (195 هـ ق)", isHoliday = false),
        HijriOccasion(7, 13, "آغاز ایام البیض (اعتکاف)", isHoliday = false),
        HijriOccasion(7, 15, "ارتحال حضرت زینب سلام الله علیها (62 هـ ق)", isHoliday = false),
        HijriOccasion(7, 15, "تغییر قبله مسلمین از بیت المقدس به مکه معظمه(2 هـ ق)", isHoliday = false),
        HijriOccasion(7, 18, "وفات ابراهیم فرزند پیامبر اکرم صلی الله علیه و آله (10 هـ ق)", isHoliday = false),
        HijriOccasion(7, 24, "فتح خیبر توسط حضرت امیرالمومنین علی علیه السلام (7 هـ ق)", isHoliday = false),
        HijriOccasion(7, 25, "شهادت حضرت امام موسی کاظم علیه السلام (183 هـ ق)", isHoliday = false),
        HijriOccasion(7, 26, "وفات حضرت ابوطالب عموی پیامبر اکرم (صلی الله علیه و آله) و پدر امیرالمومنین علیه السلام (3 سال قبل از هجرت)", isHoliday = false),
        // ─── شعبان (غیرتعطیل) ───
        HijriOccasion(8, 3, "ولادت حضرت امام حسین علیه السلام ( 4 هـ ق) و روز پاسدار", isHoliday = false),
        HijriOccasion(8, 4, "ولادت حضرت ابوالفضل العباس علیه السلام ( 26 هـ ق) و روز جانباز", isHoliday = false),
        HijriOccasion(8, 5, "ولادت حضرت امام زین العابدین علیه السلام 38 ه ق- روز صحیفه سجادیه", isHoliday = false),
        HijriOccasion(8, 11, "ولادت حضرت علی اکبر علیه السلام (33 هـ ق) و روز جوان", isHoliday = false),
        HijriOccasion(8, 15, "روز جهانی مستضعفان", isHoliday = false),
        HijriOccasion(8, 15, "روز سربازان گمنام امام زمان(عجل الله تعالی فرجه)", isHoliday = false),
        HijriOccasion(8, 19, "غزوه بنی المصطلق(6 هـ ق)", isHoliday = false),
        // ─── رمضان (غیرتعطیل) ───
        HijriOccasion(9, 1, "شروع ماه رمضان", isHoliday = false),
        HijriOccasion(9, 10, "وفات حضرت خدیجه کبری سلام الله علیها (3 سال قبل از هجرت)", isHoliday = false),
        HijriOccasion(9, 15, "ولادت حضرت امام حسن مجتبی علیه السلام (3هـ ق)", isHoliday = false),
        HijriOccasion(9, 15, "روز اکرام و تکریم خیرین", isHoliday = false),
        HijriOccasion(9, 17, "معراج رسول اکرم (صلی الله علیه و آله)  (6 ماه قبل از هجرت)", isHoliday = false),
        HijriOccasion(9, 17, "جنگ بدر(2 هـ ق)", isHoliday = false),
        HijriOccasion(9, 18, "اولین شب قدر", isHoliday = false),
        HijriOccasion(9, 19, "ضربت خوردن حضرت علی علیه السلام (40 هـ ق)", isHoliday = false),
        HijriOccasion(9, 19, "روز نهج البلاغه", isHoliday = false),
        HijriOccasion(9, 20, "فتح مکه(8 هـ ق)", isHoliday = false),
        HijriOccasion(9, 20, "دومین شب قدر", isHoliday = false),
        HijriOccasion(9, 22, "سومین شب قدر", isHoliday = false),
        // ─── شوال (غیرتعطیل) ───
        HijriOccasion(10, 5, "ورود جناب مسلم ابن عقیل به کوفه(60 هـ ق)", isHoliday = false),
        HijriOccasion(10, 8, "تخریب قبور ائمه بقیع علیهم السلام", isHoliday = false),
        HijriOccasion(10, 15, "شهادت حضرت حمزه (3 هـ ق)", isHoliday = false),
        HijriOccasion(10, 15, "وفات حضرت عبدالعظیم حسنی (252 هـ ق)", isHoliday = false),
        HijriOccasion(10, 17, "غزوه خندق (5 هـ ق)", isHoliday = false),
        HijriOccasion(10, 17, "روز فرهنگ پهلوانی و ورزش زورخانه ای", isHoliday = false),
        HijriOccasion(10, 21, "فتح اندلس به دست مسلمانان (92 هـ ق)", isHoliday = false),
        // ─── ذی‌القعده (غیرتعطیل) ───
        HijriOccasion(11, 1, "روز میلاد حضرت معصومه (س) و روز دختران - آغاز دهه کرامت", isHoliday = false),
        HijriOccasion(11, 5, "روز تجلیل از امامزادگان و بقاع متبرکه", isHoliday = false),
        HijriOccasion(11, 5, "روز بزرگداشت حضرت صالح بن موسی کاظم علیه السلام", isHoliday = false),
        HijriOccasion(11, 6, "روز بزرگداشت حضرت احمدبن موسی شاهچراغ علیه السلام", isHoliday = false),
        HijriOccasion(11, 11, "ولادت حضرت امام رضا علیه السلام (148 هـ ق)", isHoliday = false),
        HijriOccasion(11, 23, "شهادت حضرت امام رضا علیه السلام به روایتی (202 هـ ق)", isHoliday = false),
        HijriOccasion(11, 23, "غزوه بنی قریظه", isHoliday = false),
        HijriOccasion(11, 25, "روز دحوالارض-حرکت امام رضا از مدینه به سمت خراسان(200 هـ ق)", isHoliday = false),
        // شهادت امام جواد (ع) در آخرین روز ماه ذی‌القعده (۲۹ یا ۳۰) به صورت پویا در getOccasionsForYear محاسبه می‌شود
        // ─── ذی‌الحجه (غیرتعطیل) ───
        HijriOccasion(12, 1, "روز ازدواج", isHoliday = false),
        HijriOccasion(12, 1, "سالروز ازدواج حضرت امام علی علیه السلام و حضرت فاطمه سلام االله علیها ( 2 هـ ق)", isHoliday = false),
        HijriOccasion(12, 3, "ورود پیامبر اکرم (صلی الله علیه و آله)به مکه در سفر حجه الوداع(10 هـ ق)", isHoliday = false),
        HijriOccasion(12, 6, "شهادت مظلومانه زائران خانه خدا به دست ماموران آل سعود (1366 ه ش برابر با 6 ذی الحجه 1407 هـ ق)", isHoliday = false, startYear = 1366),
        HijriOccasion(12, 7, "شهادت حضرت  امام محمد باقر علیه السلام (114 هـ ق)", isHoliday = false),
        HijriOccasion(12, 8, "حرکت حضرت امام حسین علیه السلام از مکه بسوی کربلا (60 هـ ق)", isHoliday = false),
        HijriOccasion(12, 9, "روز عرفه (روز نیایش)", isHoliday = false),
        HijriOccasion(12, 9, "شهادت مسلم بن عقیل و هانی ابن عروه(60 هـ ق)", isHoliday = false),
        HijriOccasion(12, 15, "ولادت حضرت امام علی النقی الهادی علیه السلام (212 هـ ق)", isHoliday = false),
        HijriOccasion(12, 20, "ولادت حضرت امام موسی کاظم علیه السلام (128 هـ ق)", isHoliday = false),
        HijriOccasion(12, 22, "شهادت میثم تمار(60 هـ ق)", isHoliday = false),
        HijriOccasion(12, 24, "روز مباهله پیامبر اسلام صلی الله علیه و آله (10 هـ ق)", isHoliday = false),
        HijriOccasion(12, 25, "روز خانواده و تکریم بازنشستگان", isHoliday = false),
    )

    // ========== تبدیل تقویم جلالی (شمسی) ↔ عدد روز ژولیَن (JDN) ==========
    // الگوریتم FourMiLab Calendar Converter — دقیق برای تمام سال‌ها

    private fun positiveModulo(a: Int, b: Int): Int {
        val result = a % b
        return if (result < 0) result + b else result
    }

    private fun positiveModulo(a: Long, b: Long): Long {
        val result = a % b
        return if (result < 0) result + b else result
    }

    /**
     * تبدیل تاریخ جلالی (شمسی) به عدد روز ژولیَن (Julian Day Number)
     */
    fun persianToJdn(year: Int, month: Int, day: Int): Long {
        val epbase = year - if (year >= 0) 474 else 473
        val epyear = 474 + positiveModulo(epbase, 2820)

        val daysPassed = if (month <= 7) (month - 1) * 31L else 186L + (month - 7) * 30L

        return day.toLong() +
            daysPassed +
            (epyear.toLong() * 682L - 110L) / 2816L +
            (epyear - 1L) * 365L +
            floorDiv(epbase.toLong(), 2820L) * 1029983L +
            PERSIAN_EPOCH
    }

    /**
     * تبدیل عدد روز ژولیَن به تاریخ جلالی (شمسی)
     */
    fun jdnToPersian(jdn: Long): SimpleDate {
        val depoch = jdn - persianToJdn(475, 1, 1)
        val cycle = floorDiv(depoch, 1029983L)
        val cyear = positiveModulo(depoch, 1029983L)

        val ycycle: Long
        if (cyear == 1029982L) {
            ycycle = 2820L
        } else {
            val aux1 = cyear / 366L
            val aux2 = cyear % 366L
            ycycle = (2134L * aux1 + 2816L * aux2 + 2815L) / 1028522L + aux1 + 1L
        }

        var year = (ycycle + 2820L * cycle + 474L).toInt()
        if (year <= 0) year--

        val yday = (jdn - persianToJdn(year, 1, 1) + 1).toInt()

        val month = if (yday <= 186) {
            ceil(yday / 31.0).toInt()
        } else {
            ceil((yday - 186) / 30.0).toInt() + 6
        }

        val day = (jdn - persianToJdn(year, month, 1) + 1).toInt()

        return SimpleDate(year, month, day)
    }

    // ========== تبدیل تقویم هجری قمری ↔ JDN (الگوریتم جدولی) ==========

    /** آیا سال قمری در دوره ۳۰ ساله کبیسه است؟ */
    fun isIslamicLeap(year: Int): Boolean {
        return ((11 * year + 14) % 30) < 11
    }

    /**
     * تبدیل تاریخ هجری قمری به عدد روز ژولیَن
     */
    fun islamicToJdn(year: Int, month: Int, day: Int): Long {
        return day.toLong() +
            ceil(29.5 * (month - 1)).toLong() +
            (year - 1).toLong() * 354L +
            floor((3.0 + 11.0 * year) / 30.0).toLong() +
            ISLAMIC_EPOCH - 1L
    }

    /**
     * تبدیل عدد روز ژولیَن به تاریخ هجری قمری دقیق بدون خطای روز منفی یا صفر
     */
    fun jdnToIslamic(jdn: Long): SimpleDate {
        // -1L aligns the tabular algorithm with the typical Iranian observational calendar (Geophysics)
        val adjustedJdn = jdn - 1L + HijriOffsetManager.currentOffset
        var year = ((30L * (adjustedJdn - ISLAMIC_EPOCH) + 10646L) / 10631L).toInt()
        var dayOfYear = (adjustedJdn - islamicToJdn(year, 1, 1) + 1).toInt()
        while (dayOfYear <= 0) {
            year--
            dayOfYear = (adjustedJdn - islamicToJdn(year, 1, 1) + 1).toInt()
        }
        var month = 1
        while (month <= 12) {
            val daysInM = if (month % 2 == 1) 30 else if (month == 12 && isIslamicLeap(year)) 30 else 29
            if (dayOfYear <= daysInM) break
            dayOfYear -= daysInM
            month++
        }
        return SimpleDate(year, month, dayOfYear)
    }

    // ========== جدول رصدی تقویم هجری قمری ایران (۱۳۶۴ تا ۱۴۰۵ هجری شمسی) ==========

    private data class LunarYearEntry(
        val startHijriYear: Int,
        val startHijriMonth: Int,
        val startHijriDay: Int,
        val monthLengths: IntArray
    )

    private val dynamicLunarTable = java.util.concurrent.ConcurrentHashMap<Int, LunarYearEntry>()

    fun initLunarTable(context: android.content.Context) {
        if (dynamicLunarTable.isNotEmpty()) return
        try {
            val downloaded = OccasionsDownloader.lunarTableFile(context)
            if (downloaded.exists()) {
                val downloadedText = runCatching { downloaded.readText() }.getOrNull()
                if (downloadedText != null && updateDynamicLunarTable(downloadedText)) {
                    return
                }
            }
            val assetText = context.assets.open("lunar_years.json").bufferedReader().use { it.readText() }
            updateDynamicLunarTable(assetText)
        } catch (_: Exception) {
            // Fall back to BASE_LUNAR_TABLE / tabular algorithm silently
        }
    }

    internal fun clearDynamicLunarTable() {
        dynamicLunarTable.clear()
        clearCache()
    }

    fun updateDynamicLunarTable(jsonText: String): Boolean {
        return try {
            val root = org.json.JSONObject(jsonText)
            val parsed = mutableMapOf<Int, LunarYearEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val yearKey = keys.next()
                val jy = yearKey.toIntOrNull() ?: return false
                val obj = root.getJSONObject(yearKey)
                val hYear = obj.getInt("hYear")
                val hMonth = obj.getInt("hMonth")
                val hDay = obj.getInt("hDay")
                if (hYear !in 1300..1700 || hMonth !in 1..12 || hDay !in 1..30) return false
                val arr = obj.getJSONArray("lengths")
                if (arr.length() != 13) return false
                val lengths = IntArray(13) { i ->
                    val len = arr.getInt(i)
                    if (len != 29 && len != 30) return false
                    len
                }
                parsed[jy] = LunarYearEntry(hYear, hMonth, hDay, lengths)
            }
            dynamicLunarTable.putAll(parsed)
            clearCache()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun getLunarEntry(year: Int): LunarYearEntry? =
        dynamicLunarTable[year] ?: BASE_LUNAR_TABLE[year]

    private val BASE_LUNAR_TABLE: Map<Int, LunarYearEntry> = mapOf(
        1364 to LunarYearEntry(1405, 6, 28, intArrayOf(29, 30, 30, 29, 30, 29, 30, 29, 29, 30, 29, 30, 29)),
        1365 to LunarYearEntry(1406, 7, 10, intArrayOf(30, 30, 29, 30, 29, 30, 30, 29, 30, 29, 29, 30, 29)),
        1366 to LunarYearEntry(1407, 7, 20, intArrayOf(29, 30, 29, 30, 30, 29, 30, 30, 29, 30, 29, 29, 30)),
        1367 to LunarYearEntry(1408, 8, 2, intArrayOf(29, 29, 30, 30, 29, 30, 30, 30, 29, 29, 30, 29, 30)),
        1368 to LunarYearEntry(1409, 8, 13, intArrayOf(30, 29, 29, 30, 30, 29, 30, 30, 29, 30, 29, 30, 29)),
        1369 to LunarYearEntry(1410, 8, 23, intArrayOf(29, 30, 29, 29, 30, 30, 30, 29, 30, 29, 30, 29, 30)),
        1370 to LunarYearEntry(1411, 9, 4, intArrayOf(29, 30, 29, 29, 30, 30, 29, 30, 29, 30, 29, 30, 29)),
        1371 to LunarYearEntry(1412, 9, 16, intArrayOf(29, 30, 30, 29, 30, 29, 30, 29, 29, 30, 29, 30, 29)),
        1372 to LunarYearEntry(1413, 9, 27, intArrayOf(29, 30, 30, 30, 29, 30, 29, 29, 30, 29, 30, 29, 29)),
        1373 to LunarYearEntry(1414, 10, 9, intArrayOf(30, 30, 30, 30, 30, 29, 29, 29, 30, 29, 29, 29, 30)),
        1374 to LunarYearEntry(1415, 10, 20, intArrayOf(30, 30, 30, 30, 30, 29, 30, 29, 29, 30, 29, 29, 30)),
        1375 to LunarYearEntry(1416, 10, 30, intArrayOf(30, 30, 29, 30, 30, 30, 29, 29, 30, 29, 30, 29, 30)),
        1376 to LunarYearEntry(1417, 11, 11, intArrayOf(29, 29, 30, 30, 29, 30, 30, 29, 30, 29, 29, 30, 30)),
        1377 to LunarYearEntry(1418, 11, 22, intArrayOf(30, 29, 29, 30, 29, 30, 29, 30, 30, 29, 29, 30, 30)),
        1378 to LunarYearEntry(1419, 12, 3, intArrayOf(30, 29, 29, 30, 29, 30, 29, 30, 30, 29, 30, 30, 29)),
        1379 to LunarYearEntry(1420, 12, 13, intArrayOf(29, 30, 29, 29, 30, 29, 29, 30, 30, 29, 30, 30, 30)),
        1380 to LunarYearEntry(1421, 12, 25, intArrayOf(30, 29, 30, 29, 29, 30, 29, 29, 30, 29, 30, 30, 30)),
        1381 to LunarYearEntry(1423, 1, 6, intArrayOf(29, 30, 30, 29, 29, 30, 29, 30, 29, 30, 29, 30, 30)),
        1382 to LunarYearEntry(1424, 1, 17, intArrayOf(30, 29, 30, 29, 30, 29, 30, 29, 30, 29, 30, 29, 30)),
        1383 to LunarYearEntry(1425, 1, 28, intArrayOf(30, 29, 30, 30, 29, 30, 30, 29, 29, 30, 29, 30, 29)),
        1384 to LunarYearEntry(1426, 2, 10, intArrayOf(29, 30, 29, 30, 30, 30, 29, 30, 30, 29, 29, 30, 29)),
        1385 to LunarYearEntry(1427, 2, 20, intArrayOf(29, 29, 30, 29, 30, 30, 30, 29, 30, 29, 30, 29, 30)),
        1386 to LunarYearEntry(1428, 3, 1, intArrayOf(29, 29, 29, 30, 30, 29, 30, 30, 30, 29, 30, 29, 30)),
        1387 to LunarYearEntry(1429, 3, 12, intArrayOf(30, 29, 29, 29, 30, 30, 29, 30, 30, 29, 30, 30, 29)),
        1388 to LunarYearEntry(1430, 3, 23, intArrayOf(29, 29, 30, 29, 30, 29, 29, 30, 30, 29, 30, 30, 29)),
        1389 to LunarYearEntry(1431, 4, 5, intArrayOf(30, 29, 30, 29, 30, 29, 29, 30, 29, 30, 30, 29, 30)),
        1390 to LunarYearEntry(1432, 4, 16, intArrayOf(30, 30, 30, 29, 29, 30, 29, 30, 29, 29, 30, 29, 30)),
        1391 to LunarYearEntry(1433, 4, 27, intArrayOf(30, 30, 30, 29, 30, 29, 30, 29, 30, 29, 29, 30, 29)),
        1392 to LunarYearEntry(1434, 5, 9, intArrayOf(30, 30, 29, 30, 30, 29, 30, 29, 29, 30, 29, 30, 29)),
        1393 to LunarYearEntry(1435, 5, 19, intArrayOf(29, 30, 29, 30, 30, 30, 29, 30, 29, 30, 29, 29, 30)),
        1394 to LunarYearEntry(1436, 5, 30, intArrayOf(30, 29, 30, 29, 30, 29, 30, 30, 29, 30, 30, 29, 30)),
        1395 to LunarYearEntry(1437, 6, 10, intArrayOf(29, 29, 30, 29, 29, 30, 30, 29, 30, 30, 30, 29, 30)),
        1396 to LunarYearEntry(1438, 6, 22, intArrayOf(30, 29, 29, 30, 29, 29, 30, 29, 30, 30, 30, 30, 29)),
        1397 to LunarYearEntry(1439, 7, 3, intArrayOf(30, 29, 29, 30, 29, 29, 30, 29, 30, 30, 30, 29, 30)),
        1398 to LunarYearEntry(1440, 7, 14, intArrayOf(30, 30, 29, 29, 30, 29, 29, 30, 29, 30, 30, 29, 30)),
        1399 to LunarYearEntry(1441, 7, 25, intArrayOf(30, 30, 29, 30, 29, 30, 29, 29, 30, 29, 30, 29, 30)),
        1400 to LunarYearEntry(1442, 8, 7, intArrayOf(30, 29, 30, 30, 29, 29, 30, 30, 29, 29, 30, 29, 30)),
        1401 to LunarYearEntry(1443, 8, 18, intArrayOf(30, 30, 29, 30, 29, 30, 30, 29, 30, 29, 29, 30, 29)),
        1402 to LunarYearEntry(1444, 8, 28, intArrayOf(29, 30, 29, 30, 29, 30, 30, 30, 29, 30, 29, 29, 30)),
        1403 to LunarYearEntry(1445, 9, 9, intArrayOf(29, 30, 29, 29, 30, 30, 30, 29, 30, 30, 29, 30, 29)),
        1404 to LunarYearEntry(1446, 9, 20, intArrayOf(29, 29, 29, 30, 29, 30, 30, 29, 30, 30, 30, 29, 30)),
        1405 to LunarYearEntry(1447, 10, 1, intArrayOf(29, 29, 29, 30, 29, 30, 29, 30, 30, 30, 29, 30, 30))
    )

    private fun persianToObservationalIslamic(year: Int, month: Int, day: Int): SimpleDate? {
        val entry = getLunarEntry(year) ?: return null
        val daysPassed = if (month <= 6) (month - 1) * 31 else 186 + (month - 7) * 30
        var remaining = daysPassed + (day - 1)
        var hYear = entry.startHijriYear
        var hMonth = entry.startHijriMonth
        var hDay = entry.startHijriDay
        var idx = 0

        while (remaining > 0) {
            val monthLen = if (idx < entry.monthLengths.size) {
                entry.monthLengths[idx]
            } else {
                val nextEntry = getLunarEntry(year + 1)
                val nextIdx = idx - entry.monthLengths.size
                if (nextEntry != null && nextIdx == 0 &&
                    nextEntry.startHijriYear == hYear && nextEntry.startHijriMonth == hMonth
                ) {
                    nextEntry.monthLengths[0]
                } else {
                    if (hMonth % 2 == 1 || (hMonth == 12 && isIslamicLeap(hYear))) 30 else 29
                }
            }
            val daysLeftInMonth = monthLen - hDay
            if (remaining <= daysLeftInMonth) {
                hDay += remaining
                remaining = 0
            } else {
                remaining -= (daysLeftInMonth + 1)
                hDay = 1
                hMonth++
                idx++
                if (hMonth > 12) {
                    hMonth = 1
                    hYear++
                }
            }
        }
        return SimpleDate(hYear, hMonth, hDay)
    }

    /**
     * تبدیل تاریخ شمسی به هجری قمری
     * برای سال‌های ۱۳۶۴ تا ۱۴۰۵ از جدول رصدی دقیق ایران استفاده می‌کند و برای خارج از این بازه
     * از الگوریتم جدولی اسلامی بهره می‌برد.
     */
    fun persianToIslamic(year: Int, month: Int, day: Int): SimpleDate {
        val offset = HijriOffsetManager.currentOffset
        if (offset == 0) {
            persianToObservationalIslamic(year, month, day)?.let { return it }
            return jdnToIslamic(persianToJdn(year, month, day))
        }
        val shiftedJdn = persianToJdn(year, month, day) + offset
        val shiftedJalali = jdnToPersian(shiftedJdn)
        persianToObservationalIslamic(shiftedJalali.year, shiftedJalali.month, shiftedJalali.day)?.let { return it }
        return jdnToIslamic(shiftedJdn)
    }

    // ========== توابع کمکی ==========

    /** آیا سال شمسی کبیسه است؟ */
    fun isPersianLeapYear(jy: Int): Boolean {
        return PersianCalendarHelper.isJalaliLeapYear(jy)
    }

    /** تقسیم عدد صحیح به سمت منفی بی‌نهایت (floor division) */
    private fun floorDiv(a: Long, b: Long): Long {
        val d = a / b
        return if (a xor b < 0 && d * b != a) d - 1 else d
    }

    // ========== محاسبه خودکار مناسبت‌های مذهبی برای هر سال شمسی ==========

    // کش نتایج برای جلوگیری از محاسبه مجدد
    private val cache = mutableMapOf<Int, Map<String, List<PersianOccasion>>>()

    /**
     * محاسبه تمام مناسبت‌های مذهبی (قمری) برای یک سال شمسی مشخص.
     *
     * جایگذاری از همان مسیر تبدیل [persianToIslamic] انجام می‌شود که تاریخ قمری
     * نمایشی را تولید می‌کند؛ بنابراین مناسبت هر روز دقیقاً روی تاریخی می‌نشیند
     * که کاربر در تقویم می‌بیند و دو مسیر هرگز از هم جدا نمی‌شوند.
     *
     * @param jalaliYear سال شمسی (مثلاً ۱۴۰۵)
     * @return نگاشت از "ماه-روز" شمسی به لیست مناسبت‌ها
     */
    fun getOccasionsForYear(jalaliYear: Int): Map<String, List<PersianOccasion>> {
        cache[jalaliYear]?.let { return it }

        val result = mutableMapOf<String, MutableList<PersianOccasion>>()
        val byHijriDay = HIJRI_OCCASIONS.groupBy { it.hijriMonth to it.hijriDay }

        var month = 1
        var day = 1
        val daysInYear = if (isPersianLeapYear(jalaliYear)) 366 else 365
        val startJdn = persianToJdn(jalaliYear, 1, 1)
        repeat(daysInYear) { dayIndex ->
            val hijri = persianToIslamic(jalaliYear, month, day)
            byHijriDay[hijri.month to hijri.day]?.let { todays ->
                val valid = todays.filter { it.startYear == 0 || it.startYear <= jalaliYear }
                if (valid.isNotEmpty()) {
                    val list = result.getOrPut("$month-$day") { mutableListOf() }
                    for (occasion in valid) {
                        list.add(
                            PersianOccasion(
                                title = occasion.title,
                                isHoliday = occasion.isHoliday,
                                isReligious = true
                            )
                        )
                    }
                }
            }
            val jdn = startJdn + dayIndex
            // ۱. شهادت امام رضا (ع): آخرین روز ماه صفر (۲۹ یا ۳۰ صفر بر اساس طول ماه)
            if (hijri.month == 2 && hijri.day >= 29) {
                val nextJalali = jdnToPersian(jdn + 1L)
                val nextHijri = persianToIslamic(nextJalali.year, nextJalali.month, nextJalali.day)
                if (nextHijri.month != 2) {
                    result.getOrPut("$month-$day") { mutableListOf() }.add(
                        PersianOccasion(
                            title = "شهادت حضرت امام رضا (ع)",
                            isHoliday = true,
                            isReligious = true
                        )
                    )
                }
            }
            // ۲. لیلة الرغائب: اولین پنجشنبه ماه رجب (شب جمعه اول رجب؛ پنجشنبه = mod 7 == 3L)
            if (hijri.month == 7 && hijri.day in 1..7 && positiveModulo(jdn, 7L) == 3L) {
                result.getOrPut("$month-$day") { mutableListOf() }.add(
                    PersianOccasion(
                        title = "لیلة الرغائب (شب آرزوها)",
                        isHoliday = false,
                        isReligious = true
                    )
                )
            }
            // ۳. روز جهانی قدس: آخرین جمعه ماه رمضان (جمعه = mod 7 == 4L)
            if (hijri.month == 9 && positiveModulo(jdn, 7L) == 4L) {
                val nextWeekJalali = jdnToPersian(jdn + 7L)
                val nextWeekHijri = persianToIslamic(nextWeekJalali.year, nextWeekJalali.month, nextWeekJalali.day)
                if (nextWeekHijri.month != 9) {
                    result.getOrPut("$month-$day") { mutableListOf() }.add(
                        PersianOccasion(
                            title = "روز جهانی قدس (آخرین جمعه ماه رمضان)",
                            isHoliday = false,
                            isReligious = true
                        )
                    )
                }
            }
            // ۴. شهادت امام محمد تقی جوادالائمه (ع): آخرین روز ماه ذی‌القعده (۲۹ یا ۳۰ ذی‌القعده)
            if (hijri.month == 11 && hijri.day >= 29) {
                val nextJalali = jdnToPersian(jdn + 1L)
                val nextHijri = persianToIslamic(nextJalali.year, nextJalali.month, nextJalali.day)
                if (nextHijri.month != 11) {
                    result.getOrPut("$month-$day") { mutableListOf() }.add(
                        PersianOccasion(
                            title = "شهادت حضرت امام محمد تقی علیه السلام (جواد الائمه)  (220 هـ ق)",
                            isHoliday = false,
                            isReligious = true
                        )
                    )
                }
            }
            val daysInMonth = when {
                month <= 6 -> 31
                month <= 11 -> 30
                else -> if (isPersianLeapYear(jalaliYear)) 30 else 29
            }
            day++
            if (day > daysInMonth) {
                day = 1
                month++
            }
        }

        cache[jalaliYear] = result
        return result
    }

    /** پاک‌سازی کش (در صورت نیاز) */
    fun clearCache() {
        cache.clear()
    }
}
