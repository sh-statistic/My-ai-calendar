package com.example.calendar

data class PersianOccasion(
    val title: String,
    val isHoliday: Boolean = false,
    val isReligious: Boolean = false,
    val isNational: Boolean = false,
    val customMonth: Int = -1,
    val customDay: Int = -1,
    val originalTitle: String = "",
    val startYear: Int = 0
)

data class OfficialDayData(
    val hYear: Int,
    val hMonth: Int,
    val hDay: Int,
    val isHoliday: Boolean,
    val occasions: List<String>
)

object PersianOccasionsHelper {

    private var appContext: android.content.Context? = null
    // Concurrent because OccasionsDownloader invalidates entries from its
    // background thread while loaders read/write on UI threads.
    private val officialDataCache = java.util.concurrent.ConcurrentHashMap<Int, Map<String, OfficialDayData>>()

    fun init(context: android.content.Context) {
        appContext = context.applicationContext
        HijriCalendarUtils.initLunarTable(context)
        OccasionsDownloader.maybeRefreshLunarTable(context)
        loadCustomOccasions(context)
    }

    fun loadOfficialDataForYear(context: android.content.Context, year: Int) {
        appContext = context.applicationContext
        HijriCalendarUtils.initLunarTable(context)
        // Consider a silent background refresh of this year and the
        // current/next year (throttled inside OccasionsDownloader). Done
        // before the cache check so it is considered on every load call.
        val currentYear = try {
            PersianCalendarHelper.getCurrentJalaliDate().year
        } catch (e: Exception) {
            year
        }
        OccasionsDownloader.maybeRefresh(context, listOf(year, currentYear, currentYear + 1))
        if (officialDataCache.containsKey(year)) return
        try {
            val fileName = "occasions_$year.json"
            // A downloaded copy (background-fetched from the occasions-data
            // branch) wins over the bundled asset; the asset is the fallback.
            val downloaded = OccasionsDownloader.localFile(context, year)
            val jsonString = if (downloaded.exists()) {
                downloaded.readText()
            } else {
                context.assets.open(fileName).bufferedReader().use { it.readText() }
            }
            val jsonObject = org.json.JSONObject(jsonString)
            val yearMap = mutableMapOf<String, OfficialDayData>()
            val months = jsonObject.keys()
            while (months.hasNext()) {
                val m = months.next()
                val daysObj = jsonObject.getJSONObject(m)
                val days = daysObj.keys()
                while (days.hasNext()) {
                    val d = days.next()
                    val dayObj = daysObj.getJSONObject(d)
                    val occArr = dayObj.getJSONArray("occasions")
                    val occList = mutableListOf<String>()
                    for (i in 0 until occArr.length()) occList.add(occArr.getString(i))
                    yearMap["$m-$d"] = OfficialDayData(
                        hYear = dayObj.getInt("hYear"),
                        hMonth = dayObj.getInt("hMonth"),
                        hDay = dayObj.getInt("hDay"),
                        isHoliday = dayObj.getBoolean("isHoliday"),
                        occasions = occList
                    )
                }
            }
            officialDataCache[year] = yearMap
        } catch (e: Exception) {
            // File not found or parse error - cache empty map so we don't try to reload repeatedly
            officialDataCache[year] = emptyMap()
        }
    }

    /** Drops a year's cached official data so the next read reloads it from disk. */
    fun invalidateYearCache(year: Int) {
        officialDataCache.remove(year)
    }

    private fun ensureYearLoaded(year: Int) {
        if (!officialDataCache.containsKey(year)) {
            val ctx = appContext
            if (ctx != null) {
                loadOfficialDataForYear(ctx, year)
            }
        }
    }

    fun getHijriDate(year: Int, month: Int, day: Int): HijriCalendarUtils.SimpleDate? {
        ensureYearLoaded(year)
        val officialMap = officialDataCache[year] ?: return null
        val officialDay = officialMap["$month-$day"] ?: return null
        return HijriCalendarUtils.SimpleDate(officialDay.hYear, officialDay.hMonth, officialDay.hDay)
    }

    // Key: "Month-Day", e.g. "1-1" for 1 Farvardin
    private val SOLAR_OCCASIONS = mapOf(
        "1-1" to listOf(
            PersianOccasion("آغاز نوروز", isHoliday = true, isNational = true)
        ),
        "1-2" to listOf(
            PersianOccasion("عید نوروز", isHoliday = true, isNational = true),
            PersianOccasion("هجوم ماموران ستم شاهی پهلوی به مدرسه فیضیه قم(1342 ه ش)", isHoliday = false, isNational = true, startYear = 1342),
            PersianOccasion("آغاز عملیات فتح المبین(1361 ه ش)", isHoliday = false, isNational = true, startYear = 1361)
        ),
        "1-3" to listOf(
            PersianOccasion("عید نوروز", isHoliday = true, isNational = true)
        ),
        "1-4" to listOf(
            PersianOccasion("عید نوروز", isHoliday = true, isNational = true)
        ),
        "1-6" to listOf(
            PersianOccasion("زادروز زرتشت پیامبر", isHoliday = false, isNational = true),
            PersianOccasion("روز امید", isHoliday = false, isNational = true)
        ),
        "1-7" to listOf(
            PersianOccasion("روز هنرهای نمایشی", isHoliday = false, isNational = true)
        ),
        "1-12" to listOf(
            PersianOccasion("روز جمهوری اسلامی ایران", isHoliday = true, isNational = true, startYear = 1358)
        ),
        "1-13" to listOf(
            PersianOccasion("روز طبیعت", isHoliday = true, isNational = true)
        ),
        "1-15" to listOf(
            PersianOccasion("روز ذخایر ژنتیکی و زیستی", isHoliday = false, isNational = true)
        ),
        "1-18" to listOf(
            PersianOccasion("روز سلامتی", isHoliday = false, isNational = true)
        ),
        "1-19" to listOf(
            PersianOccasion("شهادت آیت الله سید محمد باقر صدر و خواهر ایشان بنت الهدی توسط حکومت بعث عراق(1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359),
            PersianOccasion("جشن فروردینگان", isHoliday = false, isNational = true)
        ),
        "1-20" to listOf(
            PersianOccasion("روز ملی فناوری هسته ای", isHoliday = false, isNational = true, startYear = 1385),
            PersianOccasion("سالروز شهادت سید مرتضی آوینی 1372 ه ش", isHoliday = false, isNational = true, startYear = 1372),
            PersianOccasion("روز هنر انقلاب اسلامی", isHoliday = false, isNational = true)
        ),
        "1-21" to listOf(
            PersianOccasion("شهادت امیر سپهبد علی صیاد شیرازی(1378 ه ش)", isHoliday = false, isNational = true, startYear = 1378),
            PersianOccasion("سالروز افتتاح حساب شماره 100 به فرمان حضرت امام(رحمة الله علیه) و تأسیس بنیاد مسکن انقلاب اسلامی (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "1-23" to listOf(
            PersianOccasion("روز ملی دندانپزشک", isHoliday = false, isNational = true)
        ),
        "1-25" to listOf(
            PersianOccasion("روز بزرگداشت عطار نیشابوری", isHoliday = false, isNational = true)
        ),
        "1-29" to listOf(
            PersianOccasion("روز ارتش جمهوری اسلامی و نیروی زمینی", isHoliday = false, isNational = true)
        ),
        "2-1" to listOf(
            PersianOccasion("روز بزرگداشت سعدی", isHoliday = false, isNational = true),
            PersianOccasion("روز نثر فارسی", isHoliday = false, isNational = true),
            PersianOccasion("روز شهدای ورزشکار", isHoliday = false, isNational = true)
        ),
        "2-2" to listOf(
            PersianOccasion("روز زمین پاک", isHoliday = false, isNational = true),
            PersianOccasion("تأسیس سپاه پاسداران انقلاب اسلامی (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("سالروز اعلام انقلاب فرهنگی (1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359),
            PersianOccasion("جشن گیاه‌آوری", isHoliday = false, isNational = true)
        ),
        "2-3" to listOf(
            PersianOccasion("روز بزرگداشت شیخ بهایی", isHoliday = false, isNational = true),
            PersianOccasion("شهادت امیر سپهبد قرنی(1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("روز معماری", isHoliday = false, isNational = true)
        ),
        "2-5" to listOf(
            PersianOccasion("شکست حمله نظامی آمریکا در طبس(1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359)
        ),
        "2-7" to listOf(
            PersianOccasion("روز ایمنی حمل و نقل", isHoliday = false, isNational = true)
        ),
        "2-9" to listOf(
            PersianOccasion("روز شوراها", isHoliday = false, isNational = true)
        ),
        "2-10" to listOf(
            PersianOccasion("روز ملی خلیج فارس", isHoliday = false, isNational = true),
            PersianOccasion("آغاز عملیات بیت المقدس(1361 ه ش)", isHoliday = false, isNational = true, startYear = 1361)
        ),
        "2-12" to listOf(
            PersianOccasion("شهادت استاد مرتضی مطهری (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("روز معلم", isHoliday = false, isNational = true)
        ),
        "2-15" to listOf(
            PersianOccasion("روز بزرگداشت شیخ صدوق", isHoliday = false, isNational = true),
            PersianOccasion("جشن میانه بهار / جشن بهاربد", isHoliday = false, isNational = true)
        ),
        "2-18" to listOf(
            PersianOccasion("روز بیماریهای خاص و صعب العلاج", isHoliday = false, isNational = true)
        ),
        "2-19" to listOf(
            PersianOccasion("روز بزرگداشت شیخ کلینی", isHoliday = false, isNational = true),
            PersianOccasion("روز اسناد ملی و میراث مکتوب", isHoliday = false, isNational = true)
        ),
        "2-24" to listOf(
            PersianOccasion("لغو امتیاز تنباکو به فتوای آیت الله میرزا حسن شیرازی(1270 ه ش)", isHoliday = false, isNational = true)
        ),
        "2-25" to listOf(
            PersianOccasion("روز پاسداشت زبان فارسی و بزرگداشت حکیم ابوالقاسم فردوسی", isHoliday = false, isNational = true)
        ),
        "2-27" to listOf(
            PersianOccasion("روز ارتباطات و روابط عمومی", isHoliday = false, isNational = true)
        ),
        "2-28" to listOf(
            PersianOccasion("روز بزرگداشت حکیم عمر خیام", isHoliday = false, isNational = true)
        ),
        "2-30" to listOf(
            PersianOccasion("روز ملی جمعیت", isHoliday = false, isNational = true),
            PersianOccasion("روز ایران گردی و ایران شناسی", isHoliday = false, isNational = true),
            PersianOccasion("روز شهدای خدمت (سالروز شهادت آیت‌الله رئیسی و هیات همراه)", isHoliday = false, isNational = true, startYear = 1403)
        ),
        "2-31" to listOf(
            PersianOccasion("روز اهدای عضو ، اهدای زندگی", isHoliday = false, isNational = true)
        ),
        "3-1" to listOf(
            PersianOccasion("روز بزرگداشت ملاصدرا (صدرالمتألهین)", isHoliday = false, isNational = true),
            PersianOccasion("روز بهره وری و بهینه سازی مصرف", isHoliday = false, isNational = true)
        ),
        "3-3" to listOf(
            PersianOccasion("فتح خرمشهر در عملیات بیت المقدس (1361 ه ش) و روز مقاومت، ایثار و پیروزی", isHoliday = false, isNational = true, startYear = 1361)
        ),
        "3-4" to listOf(
            PersianOccasion("روز مقاومت و پایداری", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز دزفول", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "3-5" to listOf(
            PersianOccasion("روز نسیم مهر (روز حمایت از خانواده زندانیان)", isHoliday = false, isNational = true)
        ),
        "3-6" to listOf(
            PersianOccasion("خرداد روز، جشن خردادگان", isHoliday = false, isNational = true)
        ),
        "3-7" to listOf(
            PersianOccasion("افتتاح اولین دوره مجلس شورای اسلامی (1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359)
        ),
        "3-14" to listOf(
            PersianOccasion("رحلت حضرت امام خمینی (رحمة الله علیه) رهبر کبیر انقلاب و بنیانگذار جمهوری اسلامی ایران(1368 ه ش)", isHoliday = true, isNational = true, startYear = 1368),
            PersianOccasion("انتخاب حضرت آیت الله امام خامنه ای به رهبری (1368 ه ش)", isHoliday = false, isNational = true, startYear = 1368)
        ),
        "3-15" to listOf(
            PersianOccasion("قیام خونین 15 خرداد(1342 ه ش)", isHoliday = true, isNational = true, startYear = 1342),
            PersianOccasion("زندانی شدن حضرت امام خمینی (رحمة الله علیه) به دست مأموران ستم شاهی پهلوی (1342 ه ش)", isHoliday = false, isNational = true, startYear = 1342)
        ),
        "3-20" to listOf(
            PersianOccasion("شهادت آیت الله سعیدی به دست ماموران ستم شاهی پهلوی(1349 ه ش)", isHoliday = false, isNational = true, startYear = 1349),
            PersianOccasion("روز ملی فرش", isHoliday = false, isNational = true),
            PersianOccasion("روز صنایع دستی", isHoliday = false, isNational = true)
        ),
        "3-23" to listOf(
            PersianOccasion("روز شهدای اقتدار و اتحاد ملی ایران", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "3-25" to listOf(
            PersianOccasion("روز گل و گیاه", isHoliday = false, isNational = true)
        ),
        "3-26" to listOf(
            PersianOccasion("شهادت سربازان دلیر اسلام: بخارایی، امانی، صفار هرندی و نیک نژاد(1344 ه ش)", isHoliday = false, isNational = true, startYear = 1344)
        ),
        "3-27" to listOf(
            PersianOccasion("روز جهاد کشاورزی(تشکیل جهاد سازندگی به فرمان حضرت امام خمینی(رحمة الله علیه) 1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "3-29" to listOf(
            PersianOccasion("درگذشت دکتر علی شریعتی(1356 ه ش)", isHoliday = false, isNational = true, startYear = 1356)
        ),
        "3-30" to listOf(
            PersianOccasion("شهادت زائران حرم رضوی علیه السلام به دست ایادی آمریکا(عاشورای 1373 ه ش)", isHoliday = false, isNational = true, startYear = 1373)
        ),
        "3-31" to listOf(
            PersianOccasion("شهادت دکتر مصطفی چمران(1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز بسیج استادان", isHoliday = false, isNational = true)
        ),
        "4-1" to listOf(
            PersianOccasion("روز تبلیغ و اطلاع رسانی دینی(سالروز صدور فرمان حضرت امام خمینی (رحمة الله علیه) بر تاسیس سازمان تبلیغات اسلامی-1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز اصناف", isHoliday = false, isNational = true),
            PersianOccasion("جشن آب‌پاشونک", isHoliday = false, isNational = true)
        ),
        "4-7" to listOf(
            PersianOccasion("شهادت مظلومانه آیت الله دکتر بهشتی و 72 تن از یاران امام خمینی(رحمة الله علیه) با انفجار بمب به دست منافقان در دفتر مرکزی حزب جمهوری اسلامی(1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز قوه قضائیه", isHoliday = false, isNational = true),
            PersianOccasion("بمباران شیمیایی شهر سردشت (1366 ه ش)", isHoliday = false, isNational = true, startYear = 1366)
        ),
        "4-8" to listOf(
            PersianOccasion("روز مبارزه با سلاح های شیمیایی و میکروبی", isHoliday = false, isNational = true)
        ),
        "4-10" to listOf(
            PersianOccasion("روز صنعت و معدن", isHoliday = false, isNational = true),
            PersianOccasion("روز آزادسازی شهر مهران", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت صائب تبریزی", isHoliday = false, isNational = true),
            PersianOccasion("روز دیپلماسی فرهنگی و تعامل با جهان", isHoliday = false, isNational = true),
            PersianOccasion("یادروز ورود حضرت امام رضا علیه السلام به نیشابور و نقل حدیث سلسله الذهب", isHoliday = false, isNational = true)
        ),
        "4-11" to listOf(
            PersianOccasion("شهادت آیت الله صدوقی چهارمین شهید محراب به دست منافقین(1361 ه ش)", isHoliday = false, isNational = true, startYear = 1361)
        ),
        "4-12" to listOf(
            PersianOccasion("حمله دد منشانه ناوگان آمریکای جنایتکار به هواپیمای مسافربری جمهوری اسلامی ایران (1367 ه ش)", isHoliday = false, isNational = true, startYear = 1367),
            PersianOccasion("روز بزرگداشت علامه امینی(1349 ه ش)", isHoliday = false, isNational = true, startYear = 1349),
            PersianOccasion("روز افشای حقوق بشر آمریکایی", isHoliday = false, isNational = true)
        ),
        "4-13" to listOf(
            PersianOccasion("تیر روز، جشن تیرگان / روز ملی دماوند", isHoliday = false, isNational = true)
        ),
        "4-14" to listOf(
            PersianOccasion("روز قلم", isHoliday = false, isNational = true),
            PersianOccasion("روز شهرداری و دهیاری", isHoliday = false, isNational = true)
        ),
        "4-16" to listOf(
            PersianOccasion("روز مالیات", isHoliday = false, isNational = true)
        ),
        "4-18" to listOf(
            PersianOccasion("روز ادبیات کودکان و نوجوانان", isHoliday = false, isNational = true),
            PersianOccasion("کشف توطئه کودتای آمریکایی در پایگاه هوایی شهید نوژه(کودتای نافرجام نقاب -1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359)
        ),
        "4-21" to listOf(
            PersianOccasion("حمله به مسجد گوهرشاد و کشتار مردم به دست رضاخان(1314 ه ش)", isHoliday = false, isNational = true, startYear = 1314),
            PersianOccasion("روز عفاف و حجاب", isHoliday = false, isNational = true)
        ),
        "4-22" to listOf(
            PersianOccasion("روز بزرگداشت خوارزمی", isHoliday = false, isNational = true),
            PersianOccasion("روز فناوری اطلاعات", isHoliday = false, isNational = true)
        ),
        "4-23" to listOf(
            PersianOccasion("گشایش نخستین مجلس خبرگان رهبری (1362 ه ش)", isHoliday = false, isNational = true, startYear = 1362),
            PersianOccasion("روز گفت و گو تعامل سازنده با  جهان", isHoliday = false, isNational = true)
        ),
        "4-25" to listOf(
            PersianOccasion("روز بهزیستی و تامین اجتماعی", isHoliday = false, isNational = true)
        ),
        "4-26" to listOf(
            PersianOccasion("سالروز تأسیس نهاد شورای نگهبان", isHoliday = false, isNational = true)
        ),
        "4-27" to listOf(
            PersianOccasion("اعلام پذیرش قطعنامه 598 شورای امنیت از سوی ایران(1367 ه ش)", isHoliday = false, isNational = true, startYear = 1367)
        ),
        "4-30" to listOf(
            PersianOccasion("روز بزرگداشت آیت الله سید ابوالقاسم کاشانی", isHoliday = false, isNational = true)
        ),
        "5-4" to listOf(
            PersianOccasion("روز بزرگداشت شیخ صفی‌الدین اردبیلی", isHoliday = false, isNational = true)
        ),
        "5-5" to listOf(
            PersianOccasion("سالروز عملیات غرور آفرین مرصاد (1367 ه ش)", isHoliday = false, isNational = true, startYear = 1367),
            PersianOccasion("اقامه اولین نماز جمعه با حکم حضرت امام خمینی (رحمه الله علیه) (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "5-6" to listOf(
            PersianOccasion("روز کارآفرینی و آموزش های فنی و حرفه ای", isHoliday = false, isNational = true)
        ),
        "5-7" to listOf(
            PersianOccasion("امرداد روز، جشن امردادگان", isHoliday = false, isNational = true)
        ),
        "5-8" to listOf(
            PersianOccasion("روز بزرگداشت شیخ شهاب الدین سهروردی(شیخ اشراق)", isHoliday = false, isNational = true)
        ),
        "5-9" to listOf(
            PersianOccasion("روز اهدای خون", isHoliday = false, isNational = true)
        ),
        "5-11" to listOf(
            PersianOccasion("شهادت آیت الله شیخ فضل الله نوری(1288 ه ش)", isHoliday = false, isNational = true)
        ),
        "5-14" to listOf(
            PersianOccasion("صدور فرمان مشروطیت(1285 ه ش)", isHoliday = false, isNational = true),
            PersianOccasion("روز حقوق بشر اسلامی و کرامت انسانی", isHoliday = false, isNational = true)
        ),
        "5-15" to listOf(
            PersianOccasion("سالروز شهادت امیر سرلشگر خلبان عباس بابائی", isHoliday = false, isNational = true)
        ),
        "5-16" to listOf(
            PersianOccasion("تشکیل جهاد دانشگاهی(1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359)
        ),
        "5-17" to listOf(
            PersianOccasion("روز خبرنگار", isHoliday = false, isNational = true),
            PersianOccasion("سالروز شهادت محمود صارمی", isHoliday = false, isNational = true)
        ),
        "5-18" to listOf(
            PersianOccasion("روز بزرگداشت شهدای مدافع حرم", isHoliday = false, isNational = true)
        ),
        "5-21" to listOf(
            PersianOccasion("روز حمایت از صنایع کوچک", isHoliday = false, isNational = true)
        ),
        "5-22" to listOf(
            PersianOccasion("روز تشکل ها و مشارکت اجتماعی", isHoliday = false, isNational = true)
        ),
        "5-23" to listOf(
            PersianOccasion("روز مقاومت اسلامی", isHoliday = false, isNational = true)
        ),
        "5-26" to listOf(
            PersianOccasion("آغاز بازگشت آزادگان به میهن اسلامی(1369 ه ش)", isHoliday = false, isNational = true, startYear = 1369)
        ),
        "5-28" to listOf(
            PersianOccasion("کودتای آمریکا برای بازگرداندن شاه(1332 ه ش)", isHoliday = false, isNational = true, startYear = 1332),
            PersianOccasion("گشایش مجلس خبرگان برای بررسی نهایی قانون اساسی جمهوری اسلامی ایران (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "5-30" to listOf(
            PersianOccasion("روز بزرگداشت علامه مجلسی", isHoliday = false, isNational = true)
        ),
        "5-31" to listOf(
            PersianOccasion("روز صنعت دفاعی", isHoliday = false, isNational = true)
        ),
        "6-1" to listOf(
            PersianOccasion("روز پزشک", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت ابوعلی سینا", isHoliday = false, isNational = true),
            PersianOccasion("روز همدان", isHoliday = false, isNational = true)
        ),
        "6-2" to listOf(
            PersianOccasion("آغاز هفته دولت", isHoliday = false, isNational = true),
            PersianOccasion("شهادت سید علی اندرزگو(19 رمضان 1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "6-3" to listOf(
            PersianOccasion("اشغال ایران توسط متفقین و فرار رضاخان (1320 ه ش)", isHoliday = false, isNational = true, startYear = 1320)
        ),
        "6-4" to listOf(
            PersianOccasion("روز کارمند", isHoliday = false, isNational = true),
            PersianOccasion("شهریور روز، جشن شهریورگان", isHoliday = false, isNational = true)
        ),
        "6-5" to listOf(
            PersianOccasion("روز بزرگداشت محمدبن زکریای رازی", isHoliday = false, isNational = true),
            PersianOccasion("روز کشتی", isHoliday = false, isNational = true),
            PersianOccasion("روز داروسازی", isHoliday = false, isNational = true)
        ),
        "6-8" to listOf(
            PersianOccasion("انفجار دفتر نخست وزیری به دست منافقان و شهادت مظلومانه شهیدان رجائی و باهنر (1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز مبارزه با تروریسم", isHoliday = false, isNational = true)
        ),
        "6-10" to listOf(
            PersianOccasion("تصویب قانون عملیات بانکی بدون ربا (1362 ه ش)", isHoliday = false, isNational = true, startYear = 1362),
            PersianOccasion("روز تشکیل قرارگاه پدافند هوایی حضرت خاتم الانبیا (صلى الله علیه و آله )", isHoliday = false, isNational = true),
            PersianOccasion("روز بانکداری اسلامی", isHoliday = false, isNational = true)
        ),
        "6-11" to listOf(
            PersianOccasion("روز صنعت چاپ", isHoliday = false, isNational = true)
        ),
        "6-12" to listOf(
            PersianOccasion("روز بهورز", isHoliday = false, isNational = true),
            PersianOccasion("سالروز شهادت رئیسعلی دلواری", isHoliday = false, isNational = true),
            PersianOccasion("روز مبارزه با استعمار انگلیس", isHoliday = false, isNational = true)
        ),
        "6-13" to listOf(
            PersianOccasion("روز تعاون", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت ابوریحان بیرونی", isHoliday = false, isNational = true),
            PersianOccasion("روز مردم شناسی", isHoliday = false, isNational = true),
            PersianOccasion("روز  علوم پایه", isHoliday = false, isNational = true)
        ),
        "6-14" to listOf(
            PersianOccasion("شهادت آیت الله قدوسی و سرتیپ وحید دستجردی (1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "6-17" to listOf(
            PersianOccasion("قیام 17 شهریور و کشتار جمعی از مردم به دست ماموران ستم شاهی پهلوی (1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "6-19" to listOf(
            PersianOccasion("وفات آیت الله سید محمود طالقانی اولین امام جمعه تهران(1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "6-20" to listOf(
            PersianOccasion("شهادت دومین شهید محراب آیت الله مدنی به دست منافقان (1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "6-21" to listOf(
            PersianOccasion("روز سینما", isHoliday = false, isNational = true)
        ),
        "6-27" to listOf(
            PersianOccasion("روز شعر و ادب فارسی", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت استاد سید محمد حسین شهریار", isHoliday = false, isNational = true)
        ),
        "6-31" to listOf(
            PersianOccasion("آغاز جنگ تحمیلی (1359 ه ش)", isHoliday = false, isNational = true, startYear = 1359),
            PersianOccasion("آغاز هفته دفاع مقدس", isHoliday = false, isNational = true)
        ),
        "7-1" to listOf(
            PersianOccasion("شروع مدارس", isHoliday = false, isNational = true),
            PersianOccasion("روز پرچم", isHoliday = false, isNational = true)
        ),
        "7-2" to listOf(
            PersianOccasion("روز بزرگداشت شهدای منا", isHoliday = false, isNational = true)
        ),
        "7-4" to listOf(
            PersianOccasion("روز سرباز", isHoliday = false, isNational = true)
        ),
        "7-5" to listOf(
            PersianOccasion("شکست حصر آبادان در عملیات ثامن الائمه علیه السلام (1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360),
            PersianOccasion("روز گردشگری", isHoliday = false, isNational = true)
        ),
        "7-7" to listOf(
            PersianOccasion("روز بزرگداشت شمس", isHoliday = false, isNational = true),
            PersianOccasion("روز آتش نشانی و ایمنی", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت فرماندهان شهید دفاع مقدس", isHoliday = false, isNational = true),
            PersianOccasion("شهادت سرداران اسلام :  فلاحی، فکوری، نامجو، کلاهدوز و جهان آرا (1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "7-8" to listOf(
            PersianOccasion("روز بزرگداشت مولوی", isHoliday = false, isNational = true)
        ),
        "7-9" to listOf(
            PersianOccasion("روز همبستگی و همدردی با کودکان و نوجوانان فلسطینی", isHoliday = false, isNational = true)
        ),
        "7-10" to listOf(
            PersianOccasion("روز نخبگان", isHoliday = false, isNational = true),
            PersianOccasion("مهر روز، جشن مهرگان", isHoliday = false, isNational = true)
        ),
        "7-13" to listOf(
            PersianOccasion("هجرت حضرت امام خمینی (رحمة الله علیه) از عراق به پاریس (1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357),
            PersianOccasion("روز نیروی انتظامی", isHoliday = false, isNational = true)
        ),
        "7-14" to listOf(
            PersianOccasion("روز دامپزشکی", isHoliday = false, isNational = true)
        ),
        "7-15" to listOf(
            PersianOccasion("روز روستا و عشایر", isHoliday = false, isNational = true),
            PersianOccasion("روز جهانی حماسه فلسطین", isHoliday = false, isNational = true),
            PersianOccasion("طوفان الاقصی", isHoliday = false, isNational = true)
        ),
        "7-20" to listOf(
            PersianOccasion("روز بزرگداشت حافظ", isHoliday = false, isNational = true),
            PersianOccasion("روز ملی کاهش اثرات بلایای طبیعی", isHoliday = false, isNational = true)
        ),
        "7-23" to listOf(
            PersianOccasion("شهادت پنجمین شهید محراب آیت الله اشرفی اصفهانی به دست منافقان (1361 ه ش)", isHoliday = false, isNational = true, startYear = 1361)
        ),
        "7-24" to listOf(
            PersianOccasion("روز ملی پارالمپیک", isHoliday = false, isNational = true),
            PersianOccasion("روز پیوند اولیا و مربیان", isHoliday = false, isNational = true),
            PersianOccasion("سالروز واقعه به آتش کشیدن مسجد جامع شهر کرمان به دست دژخیمان رژیم پهلوی (1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "7-25" to listOf(
            PersianOccasion("روز نسل کشی کودکان و زنان فلسطینی", isHoliday = false, isNational = true)
        ),
        "7-26" to listOf(
            PersianOccasion("روز تربیت بدنی و ورزش", isHoliday = false, isNational = true)
        ),
        "7-29" to listOf(
            PersianOccasion("روز صادرات", isHoliday = false, isNational = true)
        ),
        "8-1" to listOf(
            PersianOccasion("شهادت مظلومانه آیت الله حاج سید مصطفی خمینی (1356 ه ش)", isHoliday = false, isNational = true, startYear = 1356),
            PersianOccasion("روز آمار و برنامه ریزی", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت ابوالفضل بیهقی", isHoliday = false, isNational = true)
        ),
        "8-4" to listOf(
            PersianOccasion("اعتراض و افشاگری حضرت امام خمینی (رحمة الله علیه) علیه پذیرش کاپیتولاسیون(1343 ه ش)", isHoliday = false, isNational = true, startYear = 1343)
        ),
        "8-7" to listOf(
            PersianOccasion("روز بزرگداشت کوروش بزرگ", isHoliday = false, isNational = true)
        ),
        "8-8" to listOf(
            PersianOccasion("شهادت محمدحسین فهمیده(بسیجی 13 ساله)", isHoliday = false, isNational = true),
            PersianOccasion("روز نوجوان و بسیج دانش آموزی", isHoliday = false, isNational = true),
            PersianOccasion("روز پدافند غیرعامل", isHoliday = false, isNational = true)
        ),
        "8-10" to listOf(
            PersianOccasion("شهادت آیت الله قاضی طباطبائی اولین شهید محراب به دست منافقان(1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("آبان روز، جشن آبانگان", isHoliday = false, isNational = true)
        ),
        "8-13" to listOf(
            PersianOccasion("تسخیر لانه جاسوسی آمریکا به دست دانشجویان پیرو خط امام (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("روز ملی مبارزه با استکبار جهانی", isHoliday = false, isNational = true),
            PersianOccasion("روز دانش آموز", isHoliday = false, isNational = true),
            PersianOccasion("تبعید حضرت امام خمینی (ره الله علیه) از ایران به ترکیه (1343 ه ش)", isHoliday = false, isNational = true, startYear = 1343)
        ),
        "8-14" to listOf(
            PersianOccasion("روز فرهنگ عمومی", isHoliday = false, isNational = true),
            PersianOccasion("روز مازندران", isHoliday = false, isNational = true)
        ),
        "8-18" to listOf(
            PersianOccasion("روز  کیفیت", isHoliday = false, isNational = true)
        ),
        "8-21" to listOf(
            PersianOccasion("روز هوافضا", isHoliday = false, isNational = true)
        ),
        "8-24" to listOf(
            PersianOccasion("روز کتاب، کتابخوانی و کتابدار", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت آیت الله علامه سید محمد حسین طباطبائی(1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "8-25" to listOf(
            PersianOccasion("روز اصفهان", isHoliday = false, isNational = true)
        ),
        "8-26" to listOf(
            PersianOccasion("سالروز آزادسازی سوسنگرد", isHoliday = false, isNational = true)
        ),
        "8-30" to listOf(
            PersianOccasion("روز قهرمان ملی", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت ابونصر فارابی- روز حکمت و فلسفه", isHoliday = false, isNational = true)
        ),
        "9-5" to listOf(
            PersianOccasion("روز بسیج مستضعفان(تشکیل بسیج مستضعفان به فرمان حضرت امام خمینی (رحمة الله علیه) -1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("سالروز قیام مردم گرگان(1357ه ش)", isHoliday = false, isNational = true)
        ),
        "9-7" to listOf(
            PersianOccasion("روز نیروی دریایی", isHoliday = false, isNational = true, startYear = 1359),
            PersianOccasion("روز نوآوری و فناوری ایران ساخت", isHoliday = false, isNational = true)
        ),
        "9-9" to listOf(
            PersianOccasion("روز بزرگداشت شیخ مفید", isHoliday = false, isNational = true),
            PersianOccasion("روز جزایر سه گانه خلیج فارس (بوموسی، تنب بزرگ و تنب کوچک)", isHoliday = false, isNational = true),
            PersianOccasion("آذر روز، جشن آذرگان", isHoliday = false, isNational = true)
        ),
        "9-10" to listOf(
            PersianOccasion("شهادت آیت الله سید حسن مدرس (1316 ه ش) و روز مجلس", isHoliday = false, isNational = true, startYear = 1316)
        ),
        "9-11" to listOf(
            PersianOccasion("شهادت میرزا کوچک خان جنگلی (1300  ه ش)", isHoliday = false, isNational = true)
        ),
        "9-12" to listOf(
            PersianOccasion("روز قانون اساسی جمهوری اسلامی ایران (تصویب قانون اساسی جمهوری اسلامی ایران - 1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "9-13" to listOf(
            PersianOccasion("روز بیمه", isHoliday = false, isNational = true)
        ),
        "9-15" to listOf(
            PersianOccasion("روز حسابدار", isHoliday = false, isNational = true)
        ),
        "9-16" to listOf(
            PersianOccasion("روز دانشجو", isHoliday = false, isNational = true, startYear = 1332)
        ),
        "9-18" to listOf(
            PersianOccasion("معرفی عراق به عنوان مسئول و آغازگر جنگ از سوی سازمان ملل (1370 ه ش)", isHoliday = false, isNational = true, startYear = 1370)
        ),
        "9-19" to listOf(
            PersianOccasion("تشکیل شورای عالی انقلاب فرهنگی به فرمان حضرت امام خمینی (رحمة الله علیه)(1363 ه ش)", isHoliday = false, isNational = true, startYear = 1363)
        ),
        "9-20" to listOf(
            PersianOccasion("شهادت آیت الله دستغیب سومین شهید محراب به دست منافقان(1360 ه ش)", isHoliday = false, isNational = true, startYear = 1360)
        ),
        "9-25" to listOf(
            PersianOccasion("روز پژوهش", isHoliday = false, isNational = true)
        ),
        "9-26" to listOf(
            PersianOccasion("روز حمل و نقل و رانندگان", isHoliday = false, isNational = true)
        ),
        "9-27" to listOf(
            PersianOccasion("روز جهان عاری از خشونت و افراطی گری", isHoliday = false, isNational = true),
            PersianOccasion("شهادت آیت الله دکتر محمد مفتح (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358),
            PersianOccasion("روز وحدت حوزه و دانشگاه", isHoliday = false, isNational = true)
        ),
        "9-29" to listOf(
            PersianOccasion("روز تجلیل از شهیدتندگویان", isHoliday = false, isNational = true)
        ),
        "9-30" to listOf(
            PersianOccasion("شب یلدا- ترویج فرهنگ میهمانی و پیوند با خویشان", isHoliday = false, isNational = true),
            PersianOccasion("شب یلدا (جشن شب چله)", isHoliday = false, isNational = true)
        ),
        "10-1" to listOf(
            PersianOccasion("روز میلاد خورشید؛ جشن خرم‌روز (نخستین جشن دی‌گان)", isHoliday = false, isNational = true)
        ),
        "10-3" to listOf(
            PersianOccasion("روز ثبت احوال", isHoliday = false, isNational = true)
        ),
        "10-4" to listOf(
            PersianOccasion("روز بزرگداشت رودکی", isHoliday = false, isNational = true)
        ),
        "10-5" to listOf(
            PersianOccasion("روز ایمنی در برابر زلزله و کاهش اثرات بلایای طبیعی", isHoliday = false, isNational = true)
        ),
        "10-7" to listOf(
            PersianOccasion("شهادت آیت الله حسین غفاری به دست ماموران ستم شاهی پهلوی(1353 ه ش)", isHoliday = false, isNational = true, startYear = 1353),
            PersianOccasion("سالروز تشکیل نهضت سوادآموزی به فرمان حضرت امام خمینی (رحمة الله علیه) (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "10-8" to listOf(
            PersianOccasion("روز صنعت پتروشیمی", isHoliday = false, isNational = true),
            PersianOccasion("دی به آذر روز، دومین جشن دیگان", isHoliday = false, isNational = true)
        ),
        "10-9" to listOf(
            PersianOccasion("روز بصیرت و میثاق امت با ولایت", isHoliday = false, isNational = true, startYear = 1388)
        ),
        "10-12" to listOf(
            PersianOccasion("روز بزرگداشت علامه مصباح یزدی", isHoliday = false, isNational = true),
            PersianOccasion("روز علوم انسانی اسلامی", isHoliday = false, isNational = true)
        ),
        "10-13" to listOf(
            PersianOccasion("ابلاغ پیام تاریخی حضرت امام خمینی (رحمة الله علیه) به گورباچف رهبر شوروی سابق (1367 ه ش)", isHoliday = false, isNational = true, startYear = 1367),
            PersianOccasion("روز جهانی مقاومت", isHoliday = false, isNational = true, startYear = 1398),
            PersianOccasion("شهادت الگوی اخلاص و عمل سردار سپهبد قاسم سلیمانی به دست استکبار جهانی", isHoliday = false, isNational = true, startYear = 1398)
        ),
        "10-15" to listOf(
            PersianOccasion("دی به مهر روز، سومین جشن دیگان", isHoliday = false, isNational = true)
        ),
        "10-16" to listOf(
            PersianOccasion("شهادت سید حسین علم الهدی و همرزمان وی در هویزه- روز شهدای دانشجو", isHoliday = false, isNational = true)
        ),
        "10-17" to listOf(
            PersianOccasion("اجرای طرح استعماری حذف حجاب به دست رضاخان (1314 ه ش)", isHoliday = false, isNational = true, startYear = 1314),
            PersianOccasion("روز بزرگداشت خواجوی کرمانی", isHoliday = false, isNational = true)
        ),
        "10-19" to listOf(
            PersianOccasion("قیام خونین مردم قم (1356 ه ش)", isHoliday = false, isNational = true, startYear = 1356)
        ),
        "10-20" to listOf(
            PersianOccasion("شهادت میرزا تقی خان امیرکبیر (1230 ه ش)", isHoliday = false, isNational = true)
        ),
        "10-22" to listOf(
            PersianOccasion("تشکیل شورای انقلاب به فرمان حضرت امام خمینی (رحمة الله علیه)(1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "10-23" to listOf(
            PersianOccasion("دی به دین روز، چهارمین جشن دیگان", isHoliday = false, isNational = true)
        ),
        "10-25" to listOf(
            PersianOccasion("روز تاریخ نگاری انقلاب اسلامی", isHoliday = false, isNational = true)
        ),
        "10-26" to listOf(
            PersianOccasion("فرار شاه معدوم (1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "10-27" to listOf(
            PersianOccasion("شهادت نواب صفوی، طهماسبی، برادران واحدی و ذوالقدر از فدائیان اسلام (1334 ه ش)", isHoliday = false, isNational = true, startYear = 1334)
        ),
        "10-29" to listOf(
            PersianOccasion("روز غزه", isHoliday = false, isNational = true)
        ),
        "11-1" to listOf(
            PersianOccasion("زادروز حکیم ابوالقاسم فردوسی", isHoliday = false, isNational = true)
        ),
        "11-2" to listOf(
            PersianOccasion("بهمن روز، جشن بهمنگان", isHoliday = false, isNational = true)
        ),
        "11-6" to listOf(
            PersianOccasion("سالروز حماسه مردم آمل", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت صفی الدین اُرمَوی- روز آواها و نواهای ایرانی", isHoliday = false, isNational = true)
        ),
        "11-10" to listOf(
            PersianOccasion("جشن سده", isHoliday = false, isNational = true)
        ),
        "11-12" to listOf(
            PersianOccasion("بازگشت حضرت امام خمینی (رحمة الله علیه) به ایران (1357 ه ش) و آغاز دهه مبارک فجر انقلاب اسلامی", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "11-14" to listOf(
            PersianOccasion("روز فناوری فضایی", isHoliday = false, isNational = true)
        ),
        "11-19" to listOf(
            PersianOccasion("روز نیروی هوایی", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "11-20" to listOf(
            PersianOccasion("روز چهارمحال و بختیاری", isHoliday = false, isNational = true)
        ),
        "11-21" to listOf(
            PersianOccasion("شکسته شدن حکومت نظامی به فرمان حضرت امام خمینی (رحمة الله علیه) (1357 ه ش)", isHoliday = false, isNational = true, startYear = 1357)
        ),
        "11-22" to listOf(
            PersianOccasion("پیروزی انقلاب اسلامی و سقوط نظام شاهنشاهی(1357 ه ش)", isHoliday = true, isNational = true, startYear = 1357)
        ),
        "11-25" to listOf(
            PersianOccasion("صدور حکم تاریخی حضرت امام خمینی (رحمة الله علیه) مبنی بر ارتداد سلمان رشدی نویسنده خائن کتاب آیات شیطانی (1367 ه ش)", isHoliday = false, isNational = true, startYear = 1367)
        ),
        "11-29" to listOf(
            PersianOccasion("قیام مردم تبریز به مناسبت چهلمین روز شهادت شهدای قم(1356 ه ش)", isHoliday = false, isNational = true, startYear = 1356),
            PersianOccasion("روز اقتصاد مقاومتی و کارآفرینی", isHoliday = false, isNational = true),
            PersianOccasion("جشن سپندارمذگان (روز عشق ایرانی)", isHoliday = false, isNational = true)
        ),
        "12-3" to listOf(
            PersianOccasion("کودتای انگلیسی رضاخان (1299 ه ش)", isHoliday = false, isNational = true)
        ),
        "12-5" to listOf(
            PersianOccasion("روز بزرگداشت خواجه نصیرالدین طوسی", isHoliday = false, isNational = true),
            PersianOccasion("روز مهندسی", isHoliday = false, isNational = true)
        ),
        "12-8" to listOf(
            PersianOccasion("روز امور تربیتی و تربیت اسلامی", isHoliday = false, isNational = true),
            PersianOccasion("روز بزرگداشت حکیم حاج ملاهادی سبزواری", isHoliday = false, isNational = true),
            PersianOccasion("روز حمایت از بیماران نادر", isHoliday = false, isNational = true)
        ),
        "12-9" to listOf(
            PersianOccasion("روز  حمایت از حقوق مصرف کنندگان", isHoliday = false, isNational = true),
            PersianOccasion("شهادت امام مجاهد حضرت آیت‌الله العظمی سیدعلی حسینی خامنه‌ای (قدس الله نفسه الزکیه) به همراه خانواده، جمعی از فرماندهان ارشد نظامی و مسئولان کشور، شهدای مدارس میناب و سالن ورزشی لامرد در تجاوز آمریکایی ـ صهیونی (1404 هـ ش) و روز حماسه دفاع از ایران", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "12-10" to listOf(
            PersianOccasion("روز بعثت مردم ایران", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "12-11" to listOf(
            PersianOccasion("روز بزرگداشت شهدای دفاع مقدس سوم", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "12-13" to listOf(
            PersianOccasion("روز شهدای ناوشکن دنا", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "12-14" to listOf(
            PersianOccasion("روز احسان و نیکوکاری", isHoliday = false, isNational = true),
            PersianOccasion("روز ترویج فرهنگ قرض‌الحسنه", isHoliday = false, isNational = true)
        ),
        "12-15" to listOf(
            PersianOccasion("روز درختکاری", isHoliday = false, isNational = true),
            PersianOccasion("روز آموزش همگانی حفظ محیط زیست", isHoliday = false, isNational = true)
        ),
        "12-17" to listOf(
            PersianOccasion("انتخاب حضرت آیت‌الله سیدمجتبی حسینی خامنه‌ای (مدظله‌العالی) به رهبری انقلاب اسلامی توسط مجلس خبرگان (۱۴۰۴ هـ ش)", isHoliday = false, isNational = true, startYear = 1404)
        ),
        "12-18" to listOf(
            PersianOccasion("روز بزرگداشت سیدجمال الدین اسدآبادی", isHoliday = false, isNational = true),
            PersianOccasion("سالروز تأسیس کانونهای فرهنگی و هنری مساجد کشور", isHoliday = false, isNational = true),
            PersianOccasion("روز بوشهر", isHoliday = false, isNational = true)
        ),
        "12-20" to listOf(
            PersianOccasion("روز راهیان نور", isHoliday = false, isNational = true)
        ),
        "12-21" to listOf(
            PersianOccasion("روز بزرگداشت نظامی گنجوی", isHoliday = false, isNational = true)
        ),
        "12-22" to listOf(
            PersianOccasion("روز بزرگداشت شهدا- سالروز صدور فرمان حضرت امام خمینی(رحمة الله علیه) مبنی بر تاسیس بنیاد شهید انقلاب اسلامی (1358 ه ش)", isHoliday = false, isNational = true, startYear = 1358)
        ),
        "12-25" to listOf(
            PersianOccasion("بمباران شیمیایی حلبچه توسط ارتش بعث عراق (1366 ه ش)", isHoliday = false, isNational = true, startYear = 1366),
            PersianOccasion("روز بزرگداشت پروین اعتصامی", isHoliday = false, isNational = true),
            PersianOccasion("روز تکریم همسایگان", isHoliday = false, isNational = true),
            PersianOccasion("پایان سرایش شاهنامه فردوسی / شهادت شهردار باکری", isHoliday = false, isNational = true)
        ),
        "12-29" to listOf(
            PersianOccasion("روز ملی شدن صنعت نفت ایران(1329 ه ش)", isHoliday = true, isNational = true, startYear = 1329),
            PersianOccasion("آخرین روز سال", isHoliday = true, isNational = true)
        )
    )

    // مناسبت‌های مذهبی (قمری) دیگر به صورت ثابت ذخیره نمی‌شوند.
    // به جای آن، HijriCalendarUtils تاریخ‌ها را بر اساس سال شمسی به صورت خودکار محاسبه می‌کند.

    /**
     * دریافت تمام مناسبت‌های (شمسی + قمری + سفارشی) برای یک تاریخ مشخص.
     * مناسبت‌های قمری به صورت خودکار بر اساس سال شمسی محاسبه می‌شوند.
     *
     * @param month ماه شمسی
     * @param day روز شمسی
     * @param year سال شمسی (برای محاسبه مناسبت‌های قمری)
     */
    private val COMMON_STOP_WORDS = setOf(
        "روز", "جشن", "بزرگداشت", "ملی", "جهانی", "سالروز", "شهادت", "ولادت", "یادروز", "تاسیس", "آغاز", "پایان", "ایران",
        // کلمات عام مذهبی و عبارات دعایی که در عنوان بیشتر مناسبت‌های قمری تکرار می‌شوند؛
        // اگر جزو کلمات کلیدی باشند، دو مناسبت متفاوت در یک روز اشتباهی «تکراری» حساب می‌شوند.
        "امام", "حضرت", "علیه", "السلام", "سلام", "علیها", "الله", "عجل", "تعالی", "فرجه",
        "صلی", "آله", "رسول", "اکرم", "رحمة", "رحمه", "اسلامی", "مبارک", "سعید", "عید"
    )

    private fun normalizeTitle(text: String): String {
        return text.trim()
            .replace("\u200C", "") // حذف نیم‌فاصله‌ها
            .replace("‌", "")
            .replace("ي", "ی")
            .replace("ك", "ک")
            .replace("  ", " ")
    }

    /**
     * بررسی هوشمند اینکه آیا دو عنوان مناسبت به یک رویداد اشاره دارند یا خیر.
     * اگر یکی باشند true برمی‌گرداند (هیچ تکراری ایجاد نمی‌شود).
     * اگر رویداد متفاوتی باشد false برمی‌گرداند (در آپدیت‌های آینده به عنوان مناسبت جدید اضافه می‌شود).
     */
    fun isSameOccasion(t1: String, t2: String): Boolean {
        val s1 = normalizeTitle(t1)
        val s2 = normalizeTitle(t2)
        if (s1.isEmpty() || s2.isEmpty()) return false
        if (s1 == s2) return true

        // استخراج کلمات کلیدی اختصاصی (بدون کلمات عمومی تقویم مثل "روز" و "بزرگداشت")
        val words1 = s1.split(" ", "/", "،", "-").map { it.trim() }.filter { it.length > 2 && it !in COMMON_STOP_WORDS }
        val words2 = s2.split(" ", "/", "،", "-").map { it.trim() }.filter { it.length > 2 && it !in COMMON_STOP_WORDS }
        val common = words1.intersect(words2.toSet())
        if (common.isNotEmpty()) {
            return true
        }

        // بررسی زیررشته برای عناوینی با طول مشخص
        if (s1.length >= 6 && s2.length >= 6) {
            if (s1.contains(s2) || s2.contains(s1)) return true
        }

        return false
    }

    fun getOccasionsForDate(month: Int, day: Int, year: Int = 1405): List<PersianOccasion> {
        ensureYearLoaded(year)
        val key = "$month-$day"
        val custom = customOccasions.filter { it.customMonth == month && it.customDay == day }

        // بررسی اینکه آیا مناسبت رسمی ورودی، قبلاً با یکی از مناسبت‌های ثبت‌شده/سفارشی یا پنهان‌شده یکی است یا خیر
        fun isCoveredByCustomOrHidden(officialTitle: String): Boolean {
            // ۱. بررسی در عناوین صریحاً پنهان‌شده
            if (hiddenOccasions.any { isSameOccasion(it, officialTitle) }) return true

            // ۲. بررسی در مناسبت‌های ثبت‌شده کاربر برای این روز
            for (c in custom) {
                // اگر کاربر قبلاً این مناسبت را ویرایش کرده یا عنوان سفارشی با این مناسبت یکی است
                if (c.originalTitle.isNotBlank() && isSameOccasion(c.originalTitle, officialTitle)) return true
                if (isSameOccasion(c.title, officialTitle)) return true
            }
            return false
        }

        // ۱. واکشی مناسبت‌های شمسی معتبر در این سال که با موارد ثبت‌شده کاربر یکی نیستند
        val solar = (SOLAR_OCCASIONS[key] ?: emptyList())
            .filter { (it.startYear == 0 || it.startYear <= year) && !isCoveredByCustomOrHidden(it.title) }
        val mergedOccasions = mutableListOf<PersianOccasion>()
        mergedOccasions.addAll(solar)

        // ۲. واکشی مناسبت‌های قمری (همیشه، حتی در سال‌هایی که فایل JSON دارند؛ چون فایل‌های JSON
        // شامل همه مناسبت‌های غیرتعطیل قمری نیستند و گاهی چند مناسبت را در یک رشته ادغام کرده‌اند)
        val lunarMap = HijriCalendarUtils.getOccasionsForYear(year)
        val lunar = (lunarMap[key] ?: emptyList()).filter { !isCoveredByCustomOrHidden(it.title) }
        mergedOccasions.addAll(lunar)

        // ۳. واکشی مناسبت‌های میلادی (بر اساس تاریخ میلادی معادل این روز)
        val gregDate = PersianCalendarHelper.jalaliToGregorian(year, month, day)
        val gregKey = "${gregDate.month}-${gregDate.day}"
        val gregorian = (GREGORIAN_OCCASIONS[gregKey] ?: emptyList())
            .filter { (it.startYear == 0 || it.startYear <= year) && !isCoveredByCustomOrHidden(it.title) }
        mergedOccasions.addAll(gregorian)

        // ۴. واکشی مناسبت‌های رسمی JSON (فقط مواردی که قبلاً توسط منابع شمسی/قمری/میلادی پوشش داده نشده‌اند)
        val officialMap = officialDataCache[year]
        if (officialMap != null && officialMap.containsKey(key)) {
            val officialDay = officialMap[key]!!
            val jsonOccs = officialDay.occasions
                .filter { !isCoveredByCustomOrHidden(it) }
                .map { PersianOccasion(title = it, isHoliday = officialDay.isHoliday, isNational = true) }
            for (jOcc in jsonOccs) {
                val isDuplicate = mergedOccasions.any { mOcc -> isSameOccasion(jOcc.title, mOcc.title) }
                if (!isDuplicate) {
                    mergedOccasions.add(jOcc)
                }
            }
        }

        // مناسبت‌های سفارشی اولویت دارند؛ سپس مناسبت‌های رسمی جدید و غیرهمپوشان اضافه می‌شوند
        return (custom + mergedOccasions).distinctBy { normalizeTitle(it.title) }
    }

    // مناسبت‌های بین‌المللی و میلادی بر اساس تقویم میلادی (کلید: "ماه-روز" میلادی)
    private val GREGORIAN_OCCASIONS: Map<String, List<PersianOccasion>> = mapOf(
        "1-1" to listOf(PersianOccasion("آغاز سال نو میلادی", isHoliday = false)),
        "1-26" to listOf(PersianOccasion("روز جهانی گمرک", isHoliday = false)),
        "3-20" to listOf(PersianOccasion("سالروز مبارزه با پدیده شوم استعمار نژادی", isHoliday = false)),
        "3-22" to listOf(PersianOccasion("روز جهانی آب", isHoliday = false)),
        "3-23" to listOf(PersianOccasion("روز جهانی هواشناسی", isHoliday = false)),
        "4-2" to listOf(PersianOccasion("روز جهانی کتاب کودک", isHoliday = false)),
        "5-1" to listOf(PersianOccasion("روز جهانی کار و کارگر", isHoliday = false)),
        "5-5" to listOf(PersianOccasion("روز جهانی ماما", isHoliday = false)),
        "5-8" to listOf(PersianOccasion("روز جهانی صلیب سرخ و هلال احمر", isHoliday = false)),
        "5-18" to listOf(PersianOccasion("روز جهانی موزه و میراث فرهنگی", isHoliday = false)),
        "5-31" to listOf(PersianOccasion("روز جهانی بدون دخانیات", isHoliday = false)),
        "6-5" to listOf(PersianOccasion("روز جهانی محیط زیست", isHoliday = false)),
        "6-17" to listOf(PersianOccasion("روز جهانی بیابان‌زدایی", isHoliday = false)),
        "6-26" to listOf(PersianOccasion("روز جهانی مبارزه با مواد مخدر", isHoliday = false)),
        "8-1" to listOf(PersianOccasion("روز جهانی شیر مادر", isHoliday = false)),
        "8-6" to listOf(PersianOccasion("انفجار بمب اتمی آمریکا در هیروشیما (۱۹۴۵ میلادی)", isHoliday = false)),
        "8-21" to listOf(PersianOccasion("روز جهانی مسجد", isHoliday = false)),
        "9-27" to listOf(PersianOccasion("روز جهانی جهانگردی", isHoliday = false)),
        "9-30" to listOf(
            PersianOccasion("روز جهانی ناشنوایان", isHoliday = false),
            PersianOccasion("روز جهانی دریانوردی", isHoliday = false)
        ),
        "10-1" to listOf(PersianOccasion("روز جهانی سالمندان", isHoliday = false)),
        "10-8" to listOf(PersianOccasion("روز جهانی کودک", isHoliday = false)),
        "10-9" to listOf(PersianOccasion("روز جهانی پست", isHoliday = false)),
        "10-12" to listOf(PersianOccasion("روز اسکان معلولان و سالمندان", isHoliday = false)),
        "10-14" to listOf(PersianOccasion("روز جهانی استاندارد", isHoliday = false)),
        "10-15" to listOf(PersianOccasion("روز جهانی نابینایان (عصای سفید)", isHoliday = false)),
        "10-16" to listOf(PersianOccasion("روز جهانی غذا", isHoliday = false)),
        "11-10" to listOf(PersianOccasion("روز جهانی علم در خدمت صلح و توسعه", isHoliday = false)),
        "12-1" to listOf(PersianOccasion("روز جهانی مبارزه با ایدز", isHoliday = false)),
        "12-3" to listOf(PersianOccasion("روز جهانی معلولان", isHoliday = false)),
        "12-7" to listOf(PersianOccasion("روز جهانی هواپیمایی", isHoliday = false)),
        "12-25" to listOf(PersianOccasion("میلاد حضرت عیسی مسیح (ع)", isHoliday = false))
    )

    /**
     * آیا این روز تعطیل رسمی است؟
     * @param year سال شمسی (برای محاسبه تعطیلات قمری)
     */
    fun isHoliday(month: Int, day: Int, year: Int = 1405): Boolean {
        val occasions = getOccasionsForDate(month, day, year)
        return occasions.any { it.isHoliday }
    }

    private var customOccasions: List<PersianOccasion> = emptyList()
    private var hiddenOccasions: MutableSet<String> = mutableSetOf()

    fun loadCustomOccasions(context: android.content.Context) {
        appContext = context.applicationContext
        val prefs = context.getSharedPreferences("CustomOccasions", android.content.Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("data", "[]") ?: "[]"
        try {
            val arr = org.json.JSONArray(jsonStr)
            val list = mutableListOf<PersianOccasion>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    PersianOccasion(
                        title = obj.getString("title"),
                        isHoliday = obj.optBoolean("isHoliday", false),
                        isNational = true,
                        customMonth = obj.optInt("month", -1),
                        customDay = obj.optInt("day", -1),
                        originalTitle = obj.optString("originalTitle", "")
                    )
                )
            }
            // پاکسازی رکوردهای تکراری ذخیره‌شده
            customOccasions = list.distinctBy { "${it.title.trim()}_${it.customMonth}_${it.customDay}" }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        val hiddenJson = prefs.getString("hidden_data", "[]") ?: "[]"
        try {
            val hArr = org.json.JSONArray(hiddenJson)
            val hSet = mutableSetOf<String>()
            for (i in 0 until hArr.length()) {
                hSet.add(hArr.getString(i))
            }
            hiddenOccasions = hSet
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun addCustomOccasion(context: android.content.Context, title: String, month: Int, day: Int, isHoliday: Boolean) {
        val list = customOccasions.toMutableList()
        val newOccasion = PersianOccasion(title.trim(), isHoliday, isNational = true, customMonth = month, customDay = day)
        list.add(newOccasion)
        customOccasions = list.distinctBy { "${it.title.trim()}_${it.customMonth}_${it.customDay}" }

        saveCustomOccasionsToPrefs(context)
    }

    fun updateCustomOccasion(
        context: android.content.Context,
        oldOccasion: PersianOccasion,
        newTitle: String,
        newMonth: Int,
        newDay: Int,
        newIsHoliday: Boolean
    ) {
        val list = customOccasions.toMutableList()
        // پیدا کردن رکورد موجود برای جلوگیری از ایجاد تکراری
        val index = list.indexOfFirst {
            (it.title == oldOccasion.title &&
                (oldOccasion.customMonth == -1 || it.customMonth == oldOccasion.customMonth) &&
                (oldOccasion.customDay == -1 || it.customDay == oldOccasion.customDay)) ||
            (oldOccasion.originalTitle.isNotBlank() && it.originalTitle == oldOccasion.originalTitle) ||
            (it.originalTitle.isNotBlank() && it.originalTitle == oldOccasion.title && it.customMonth == newMonth && it.customDay == newDay) ||
            (it.customMonth == newMonth && it.customDay == newDay && it.title == newTitle.trim())
        }

        // پنهان کردن عنوان قبلی مناسبت رسمی و عناوین همپوشان
        hiddenOccasions.add(oldOccasion.title)
        if (oldOccasion.originalTitle.isNotBlank()) {
            hiddenOccasions.add(oldOccasion.originalTitle)
        }

        val origTitle = if (index != -1 && list[index].originalTitle.isNotBlank()) {
            list[index].originalTitle
        } else if (oldOccasion.originalTitle.isNotBlank()) {
            oldOccasion.originalTitle
        } else {
            oldOccasion.title
        }

        val updatedOccasion = PersianOccasion(
            title = newTitle.trim(),
            isHoliday = newIsHoliday,
            isNational = true,
            customMonth = newMonth,
            customDay = newDay,
            originalTitle = origTitle
        )

        if (index != -1) {
            list[index] = updatedOccasion
        } else {
            list.add(updatedOccasion)
        }

        customOccasions = list.distinctBy { "${it.title.trim()}_${it.customMonth}_${it.customDay}" }
        saveCustomOccasionsToPrefs(context)
    }

    fun removeCustomOccasion(context: android.content.Context, occasion: PersianOccasion) {
        val list = customOccasions.toMutableList()
        list.removeAll {
            (it.title == occasion.title && it.customMonth == occasion.customMonth && it.customDay == occasion.customDay) ||
            (occasion.originalTitle.isNotBlank() && it.originalTitle == occasion.originalTitle) ||
            (it.originalTitle.isNotBlank() && it.originalTitle == occasion.title)
        }
        if (occasion.originalTitle.isNotBlank()) {
            hiddenOccasions.remove(occasion.originalTitle)
        } else if (occasion.customMonth == -1) {
            hiddenOccasions.add(occasion.title)
        }
        customOccasions = list
        saveCustomOccasionsToPrefs(context)
    }
    
    fun getCustomOccasions(): List<PersianOccasion> = customOccasions

    fun exportCustomOccasionsRaw(context: android.content.Context): Pair<String, String> {
        val prefs = context.getSharedPreferences("CustomOccasions", android.content.Context.MODE_PRIVATE)
        val data = prefs.getString("data", "[]") ?: "[]"
        val hiddenData = prefs.getString("hidden_data", "[]") ?: "[]"
        return Pair(data, hiddenData)
    }

    fun importCustomOccasionsRaw(context: android.content.Context, data: String?, hiddenData: String?) {
        if (data == null && hiddenData == null) return
        val prefs = context.getSharedPreferences("CustomOccasions", android.content.Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (data != null) {
            editor.putString("data", data)
        }
        if (hiddenData != null) {
            editor.putString("hidden_data", hiddenData)
        }
        editor.apply()
        loadCustomOccasions(context)
    }

    private fun saveCustomOccasionsToPrefs(context: android.content.Context) {
        val arr = org.json.JSONArray()
        for (occ in customOccasions) {
            val obj = org.json.JSONObject()
            obj.put("title", occ.title)
            obj.put("isHoliday", occ.isHoliday)
            obj.put("month", occ.customMonth)
            obj.put("day", occ.customDay)
            if (occ.originalTitle.isNotBlank()) {
                obj.put("originalTitle", occ.originalTitle)
            }
            arr.put(obj)
        }
        val hArr = org.json.JSONArray()
        for (h in hiddenOccasions) {
            hArr.put(h)
        }
        context.getSharedPreferences("CustomOccasions", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("data", arr.toString())
            .putString("hidden_data", hArr.toString())
            .apply()
    }
}
