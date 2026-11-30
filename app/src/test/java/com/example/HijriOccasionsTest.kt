package com.example

import com.example.calendar.HijriCalendarUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Tests for the occasions renovation (spec: occasions-renovation-spec.md):
 * - occasions are placed through the same conversion that displays the Hijri date
 * - 12 Muharram is an occasion, not an official holiday
 * - the official 1406 JSON anchors, counts and continuity
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HijriOccasionsTest {

    private fun daysInJalaliMonth(year: Int, month: Int): Int = when {
        month <= 6 -> 31
        month <= 11 -> 30
        else -> if (HijriCalendarUtils.isPersianLeapYear(year)) 30 else 29
    }

    @Test
    fun occasions_sitExactlyOnDisplayedHijriDate() {
        for (year in listOf(1386, 1395, 1403, 1404, 1405, 1406, 1407)) {
            val placed = HijriCalendarUtils.getOccasionsForYear(year)
            for (month in 1..12) {
                for (day in 1..daysInJalaliMonth(year, month)) {
                    val hijri = HijriCalendarUtils.persianToIslamic(year, month, day)
                    val expected = HijriCalendarUtils.HIJRI_OCCASIONS.filter {
                        it.hijriMonth == hijri.month && it.hijriDay == hijri.day &&
                            (it.startYear == 0 || it.startYear <= year)
                    }.toMutableList()
                    val jdn = HijriCalendarUtils.persianToJdn(year, month, day)
                    val nextDay = HijriCalendarUtils.jdnToPersian(jdn + 1L)
                    val nextHijri = HijriCalendarUtils.persianToIslamic(nextDay.year, nextDay.month, nextDay.day)
                    if (hijri.month == 2 && hijri.day >= 29 && nextHijri.month != 2) {
                        expected.add(HijriCalendarUtils.HijriOccasion(2, hijri.day, "شهادت حضرت امام رضا (ع)", isHoliday = true))
                    }
                    if (hijri.month == 7 && hijri.day in 1..7 && ((jdn % 7L) + 7L) % 7L == 3L) {
                        expected.add(HijriCalendarUtils.HijriOccasion(7, hijri.day, "لیلة الرغائب (شب آرزوها)", isHoliday = false))
                    }
                    if (hijri.month == 9 && ((jdn % 7L) + 7L) % 7L == 4L) {
                        val nextWeek = HijriCalendarUtils.jdnToPersian(jdn + 7L)
                        val nextWeekHijri = HijriCalendarUtils.persianToIslamic(nextWeek.year, nextWeek.month, nextWeek.day)
                        if (nextWeekHijri.month != 9) {
                            expected.add(
                                HijriCalendarUtils.HijriOccasion(
                                    9, hijri.day, "روز جهانی قدس (آخرین جمعه ماه رمضان)", isHoliday = false
                                )
                            )
                        }
                    }
                    if (hijri.month == 11 && hijri.day >= 29 && nextHijri.month != 11) {
                        expected.add(
                            HijriCalendarUtils.HijriOccasion(
                                11, hijri.day, "شهادت حضرت امام محمد تقی علیه السلام (جواد الائمه)  (220 هـ ق)", isHoliday = false
                            )
                        )
                    }
                    val actual = placed["$month-$day"].orEmpty()
                    assertEquals(
                        "$year-$month-$day (Hijri ${hijri.month}/${hijri.day}) occasion count",
                        expected.size, actual.size
                    )
                    assertEquals(
                        "$year-$month-$day titles",
                        expected.map { it.title }.sorted(),
                        actual.map { it.title }.sorted()
                    )
                    assertEquals(
                        "$year-$month-$day holiday flags",
                        expected.map { it.isHoliday }.sorted(),
                        actual.map { it.isHoliday }.sorted()
                    )
                }
            }
        }
    }

    @Test
    fun historicalYears_matchOfficialIranObservationalCalendar() {
        // 1 Farvardin 1386 = 1 Rabi al-Awwal 1428
        assertEquals(HijriCalendarUtils.SimpleDate(1428, 3, 1), HijriCalendarUtils.persianToIslamic(1386, 1, 1))
        // 1 Farvardin 1395 (10 years ago) = 10 Jumada al-Thani 1437
        assertEquals(HijriCalendarUtils.SimpleDate(1437, 6, 10), HijriCalendarUtils.persianToIslamic(1395, 1, 1))
        // 1 Farvardin 1405 = 1 Shawwal 1447
        assertEquals(HijriCalendarUtils.SimpleDate(1447, 10, 1), HijriCalendarUtils.persianToIslamic(1405, 1, 1))

        // Verify 3 Jumada al-Thani (Martyrdom of Lady Fatimah) in 1386 is a holiday
        val occ1386 = HijriCalendarUtils.getOccasionsForYear(1386)
        val fatimiyyahEntry = occ1386.entries.firstOrNull { (_, list) ->
            list.any { it.title.contains("شهادت حضرت فاطمه زهرا") && it.isHoliday }
        }
        assertTrue("Martyrdom of Lady Fatimah holiday must exist in 1386", fatimiyyahEntry != null)
        val (m, d) = fatimiyyahEntry!!.key.split("-").map { it.toInt() }
        assertEquals(HijriCalendarUtils.SimpleDate(1428, 6, 3), HijriCalendarUtils.persianToIslamic(1386, m, d))
    }

    @Test
    fun gregorianOccasions_appearOnCorrectJalaliDates() {
        // 25 Dec 2016 = 5 Dey 1395
        val dey5_1395 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(10, 5, 1395)
        assertTrue(
            "Christmas must appear on 1395/10/05",
            dey5_1395.any { it.title.contains("عیسی مسیح") }
        )
        // 1 Jan 2017 = 12 Dey 1395 (since 1395 was a leap year? 1395 % 33 = 9 -> leap!)
        val dey12_1395 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(10, 12, 1395)
        assertTrue(
            "New Year must appear on 1395/10/12 (1 Jan 2017)",
            dey12_1395.any { it.title.contains("سال نو میلادی") }
        )
    }

    @Test
    fun startYearFiltering_hidesFutureOccasionsInPastYears() {
        // 22 Bahman 1350 (before 1357): revolution holiday must NOT appear
        val bahman22_1350 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(11, 22, 1350)
        assertFalse(
            "22 Bahman must not appear in 1350",
            bahman22_1350.any { it.title.contains("انقلاب اسلامی") || it.isHoliday }
        )
        // 22 Bahman 1360 (after 1357): revolution holiday MUST appear
        val bahman22_1360 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(11, 22, 1360)
        assertTrue(
            "22 Bahman must appear in 1360",
            bahman22_1360.any { it.title.contains("انقلاب اسلامی") && it.isHoliday }
        )
        // 13 Dey 1395 (10 years ago): events from 1398+ must NOT appear
        val dey13_1395 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(10, 13, 1395)
        assertFalse(
            "1398 event must not appear in 1395",
            dey13_1395.any { it.title.contains("سلیمانی") }
        )
        // 9 Esfand 1395: events from 1404 must NOT appear
        val esfand9_1395 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(12, 9, 1395)
        assertFalse(
            "1404 event must not appear in 1395",
            esfand9_1395.any { it.title.contains("1404") }
        )
    }

    @Test
    fun dynamicLunarTable_updatesAndValidatesLightweightJson() {
        try {
            val validJson = """
                {
                  "1406": {
                    "hYear": 1448,
                    "hMonth": 10,
                    "hDay": 12,
                    "lengths": [29, 30, 29, 30, 29, 29, 30, 29, 30, 30, 29, 30, 30]
                  }
                }
            """.trimIndent()
            assertTrue(HijriCalendarUtils.updateDynamicLunarTable(validJson))
            // 19 Farvardin 1406 = 1 Dhu al-Qa'dah 1448 (since Shawwal has 29 days: 12..29 is 18 days)
            assertEquals(HijriCalendarUtils.SimpleDate(1448, 11, 1), HijriCalendarUtils.persianToIslamic(1406, 1, 19))

            // Invalid length (28) must be rejected
            val invalidJson = """{"1410": {"hYear": 1452, "hMonth": 1, "hDay": 1, "lengths": [28,30,29,30,29,30,29,30,29,30,29,30,29]}}"""
            assertFalse(HijriCalendarUtils.updateDynamicLunarTable(invalidJson))
        } finally {
            HijriCalendarUtils.clearDynamicLunarTable()
        }
    }

    @Test
    fun persianToIslamic_appliesOffsetAcrossObservationalBoundary() {
        val previousOffset = com.example.calendar.HijriOffsetManager.currentOffset
        try {
            HijriCalendarUtils.clearDynamicLunarTable()
            com.example.calendar.HijriOffsetManager.setOffset(1)
            // 1405/12/29 + 1 day = 1406/01/01 (outside BASE_LUNAR_TABLE)
            val shiftedJdn = HijriCalendarUtils.persianToJdn(1405, 12, 29) + 1L
            val expected = HijriCalendarUtils.jdnToIslamic(shiftedJdn)
            assertEquals(expected, HijriCalendarUtils.persianToIslamic(1405, 12, 29))
        } finally {
            com.example.calendar.HijriOffsetManager.setOffset(previousOffset)
        }
    }

    @Test
    fun hijriTable_flagsAndCoverage() {
        val table = HijriCalendarUtils.HIJRI_OCCASIONS
        // 16 fixed holiday entries + 1 dynamic end-of-Safar Imam Reza martyrdom holiday = 17 official Hijri holidays.
        assertEquals(16, table.count { it.isHoliday })
        // 12 Muharram (Martyrdom of Imam Zayn al-Abidin) is an occasion, NOT an official holiday.
        val day12 = table.filter { it.hijriMonth == 1 && it.hijriDay == 12 }
        assertTrue("12 Muharram entries exist", day12.isNotEmpty())
        assertTrue("12 Muharram must not be a holiday", day12.none { it.isHoliday })
        // Coverage: fixed table days (plus 4 dynamic Hijri rules: Imam Reza, Imam Jawad, Laylat al-Raghaib, Quds).
        val distinctDays = table.map { it.hijriMonth to it.hijriDay }.toSet()
        assertTrue("at least 87 distinct fixed Hijri occasion days, was ${distinctDays.size}", distinctDays.size >= 87)
        // No exact duplicates.
        val triples = table.map { Triple(it.hijriMonth, it.hijriDay, it.title) }
        assertEquals("no duplicate (month, day, title)", triples.size, triples.toSet().size)
    }

    @Test
    fun historicalYears_matchOfficialSolarAndDynamicHijri() {
        // In 1403, Safar had 30 days: Imam Reza martyrdom must sit on 30 Safar (1403/06/14), not 29 Safar (1403/06/13)
        val occ1403 = HijriCalendarUtils.getOccasionsForYear(1403)
        val shahrivar13 = occ1403["6-13"].orEmpty()
        val shahrivar14 = occ1403["6-14"].orEmpty()
        assertFalse("29 Safar in 30-day Safar year 1403 must not have Imam Reza martyrdom", shahrivar13.any { it.title.contains("امام رضا") })
        assertTrue("30 Safar in 1403 must have Imam Reza martyrdom holiday", shahrivar14.any { it.title.contains("امام رضا") && it.isHoliday })

        // Official solar occasions & startYear checks
        val far21_1380 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(1, 21, 1380)
        assertTrue("Sayyad Shirazi martyrdom (1378+) must appear in 1380", far21_1380.any { it.title.contains("صیاد شیرازی") })
        val far21_1375 = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(1, 21, 1375)
        assertFalse("Sayyad Shirazi martyrdom (1378+) must NOT appear in 1375", far21_1375.any { it.title.contains("صیاد شیرازی") })
        assertTrue("Ordibehesht 1 must contain Official Persian Prose day", com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(2, 1, 1403).any { it.title.contains("نثر فارسی") })
    }

    private fun load1406(): JSONObject {
        val candidates = listOf(
            File("src/main/assets/occasions_1406.json"),
            File("app/src/main/assets/occasions_1406.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: throw AssertionError("occasions_1406.json not found in test working dir ${File(".").absolutePath}")
        return JSONObject(file.readText())
    }

    @Test
    fun official1406Json_anchorsCountsAndContinuity() {
        val root = load1406()
        var dayCount = 0
        var holidayCount = 0
        var officialRuleCount = 0
        var prev: Triple<Int, Int, Int>? = null
        // 1 Farvardin 1406 was a Sunday; Friday is offset 5 in the week.
        var dayOfYear = 0
        // The statutory holidays: fixed Shamsi days + fixed Hijri days (12 Muharram excluded).
        val shamsiHolidays = setOf(
            1 to 1, 1 to 2, 1 to 3, 1 to 4, 1 to 12, 1 to 13,
            3 to 14, 3 to 15, 11 to 22, 12 to 29
        )
        val hijriHolidays = setOf(
            1 to 9, 1 to 10, 2 to 20, 2 to 28, 2 to 29, 3 to 8, 3 to 17, 6 to 3,
            7 to 13, 7 to 27, 8 to 15, 9 to 21, 10 to 1, 10 to 2, 10 to 25, 12 to 10, 12 to 18
        )
        for (month in 1..12) {
            val daysObj = root.getJSONObject(month.toString())
            for (day in 1..daysInJalaliMonth(1406, month)) {
                val d = daysObj.getJSONObject(day.toString())
                dayCount++
                dayOfYear++
                val h = Triple(d.getInt("hYear"), d.getInt("hMonth"), d.getInt("hDay"))
                val isFriday = (dayOfYear - 1) % 7 == 5
                val isOfficial = (month to day) in shamsiHolidays || (h.second to h.third) in hijriHolidays
                if (isOfficial) officialRuleCount++
                assertEquals(
                    "isHoliday of 1406-$month-$day",
                    isOfficial || isFriday,
                    d.getBoolean("isHoliday")
                )
                if (d.getBoolean("isHoliday")) holidayCount++
                prev?.let { p ->
                    val sameMonth = h.first == p.first && h.second == p.second && h.third == p.third + 1
                    val rollMonth = h.third == 1 && h.first == p.first && h.second == p.second + 1
                    val rollYear = h.third == 1 && h.second == 1 && h.first == p.first + 1
                    assertTrue("Hijri date must advance by one day: $p -> $h", sameMonth || rollMonth || rollYear)
                }
                prev = h
            }
        }
        assertEquals(365, dayCount)
        assertEquals(75, holidayCount) // Fridays + official holidays, same pattern as 1405
        assertEquals(27, officialRuleCount)

        fun day(m: Int, d: Int) = root.getJSONObject(m.toString()).getJSONObject(d.toString())
        fun hijri(m: Int, d: Int): Triple<Int, Int, Int> {
            val o = day(m, d)
            return Triple(o.getInt("hYear"), o.getInt("hMonth"), o.getInt("hDay"))
        }
        assertEquals(Triple(1448, 10, 12), hijri(1, 1))
        // Shawwal 1448 officially has 29 days: 19 Farvardin is 1 Dhu al-Qa'dah.
        assertEquals(Triple(1448, 11, 1), hijri(1, 19))
        assertTrue(day(1, 14).getBoolean("isHoliday")) // Martyrdom of Imam Sadiq, 25 Shawwal
        assertEquals(Triple(1448, 12, 10), hijri(2, 27))
        assertTrue(day(2, 27).getBoolean("isHoliday")) // Eid al-Adha
        assertEquals(Triple(1449, 10, 1), hijri(12, 8))
        assertTrue(day(12, 8).getBoolean("isHoliday")) // Eid al-Fitr
        assertTrue(day(12, 9).getBoolean("isHoliday")) // Eid al-Fitr, second day
        assertTrue(day(12, 8).getJSONArray("occasions").getString(0).contains("عید سعید فطر"))
        assertFalse(day(1, 19).getBoolean("isHoliday"))
    }

    @Test
    fun azar9_1405_includesAllSolarAndHijriOccasionsEvenWithOfficialJsonLoaded() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        com.example.calendar.PersianOccasionsHelper.loadOfficialDataForYear(context, 1405)

        val occasions = com.example.calendar.PersianOccasionsHelper.getOccasionsForDate(9, 9, 1405)
        val titles = occasions.map { it.title }

        assertEquals(5, occasions.size)
        assertTrue("Sheikh Mofid missing: $titles", titles.any { it.contains("شیخ مفید") })
        assertTrue("Three Islands missing: $titles", titles.any { it.contains("جزایر سه گانه") })
        assertTrue("Azargan missing: $titles", titles.any { it.contains("آذرگان") })
        assertTrue("Lady Fatimah birth missing: $titles", titles.any { it.contains("فاطمه زهرا") })
        assertTrue("Imam Khomeini birth missing: $titles", titles.any { it.contains("امام خمینی") })
        assertFalse("Merged JSON string must not leak: $titles", titles.any { it.contains(" - ") && it.contains("شیخ مفید") })
    }
}
