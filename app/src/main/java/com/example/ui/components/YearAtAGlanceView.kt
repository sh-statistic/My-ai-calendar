package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calendar.JalaliDate
import com.example.calendar.PersianCalendarHelper
import com.example.calendar.PersianOccasionsHelper
import com.example.ui.rememberAppStrings
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.cos

data class YearAnimalInfo(
    val nameFa: String,
    val nameEn: String,
    val emoji: String
)

data class EquinoxMomentInfo(
    val jalaliDate: JalaliDate,
    val weekdayNameFa: String,
    val weekdayNameEn: String,
    val hour: Int,
    val minute: Int,
    val second: Int,
    val animal: YearAnimalInfo
)

private data class YearHolidayItem(
    val date: JalaliDate,
    val weekdayFa: String,
    val weekdayEn: String,
    val titles: List<String>
)

private data class MonthHolidaysGroup(
    val month: Int,
    val holidays: List<YearHolidayItem>
)

private object PersianYearAstronomy {

    private val ANIMALS = listOf(
        YearAnimalInfo("موش", "Rat", "🐭"),
        YearAnimalInfo("گاو", "Ox", "🐮"),
        YearAnimalInfo("پلنگ", "Tiger", "🐆"),
        YearAnimalInfo("خرگوش", "Rabbit", "🐇"),
        YearAnimalInfo("نهنگ", "Dragon", "🐋"),
        YearAnimalInfo("مار", "Snake", "🐍"),
        YearAnimalInfo("اسب", "Horse", "🐎"),
        YearAnimalInfo("گوسفند", "Goat", "🐑"),
        YearAnimalInfo("میمون", "Monkey", "🐒"),
        YearAnimalInfo("مرغ", "Rooster", "🐓"),
        YearAnimalInfo("سگ", "Dog", "🐕"),
        YearAnimalInfo("خوک", "Pig", "🐖")
    )

    private val WEEKDAYS_EN = listOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")

    // Exact official Iranian calendar reference moments (Tehran UTC+3:30)
    // Format: JalaliYear -> (gYear, gMonth, gDay, hour, minute, second) in Tehran Standard Time
    private val OFFICIAL_EQUINOX_TEHRAN = mapOf(
        1401 to intArrayOf(2022, 3, 20, 19, 3, 26),
        1402 to intArrayOf(2023, 3, 21, 0, 54, 28),
        1403 to intArrayOf(2024, 3, 20, 6, 36, 26),
        1404 to intArrayOf(2025, 3, 20, 12, 31, 30),
        1405 to intArrayOf(2026, 3, 20, 18, 15, 59),
        1406 to intArrayOf(2027, 3, 20, 23, 54, 43),
        1407 to intArrayOf(2028, 3, 20, 5, 44, 27),
        1408 to intArrayOf(2029, 3, 20, 11, 29, 48)
    )

    fun getYearAnimal(jalaliYear: Int): YearAnimalInfo {
        val idx = ((jalaliYear - 1403 + 4) % 12 + 12) % 12
        return ANIMALS[idx]
    }

    /**
     * Returns the exact Vernal Equinox (لحظه تحویل سال) in Tehran Standard Time (UTC+3:30)
     * for any Jalali year using official data for 1401..1408 and Jean Meeus Astronomical
     * Algorithms (Chapter 27) for all other years.
     */
    fun getEquinoxMoment(jalaliYear: Int): EquinoxMomentInfo {
        val animal = getYearAnimal(jalaliYear)
        val official = OFFICIAL_EQUINOX_TEHRAN[jalaliYear]
        if (official != null) {
            val jDate = PersianCalendarHelper.gregorianToJalali(official[0], official[1], official[2])
            val dow = PersianCalendarHelper.getPersianDayOfWeek(jDate.year, jDate.month, jDate.day)
            return EquinoxMomentInfo(
                jalaliDate = jDate,
                weekdayNameFa = PersianCalendarHelper.WEEKDAY_NAMES_PERSIAN.getOrElse(dow) { "" },
                weekdayNameEn = WEEKDAYS_EN.getOrElse(dow) { "" },
                hour = official[3],
                minute = official[4],
                second = official[5],
                animal = animal
            )
        }

        // Meeus Chapter 27 for years >= 1000
        val gYear = jalaliYear + 621
        val y = (gYear - 2000) / 1000.0
        val y2 = y * y
        val y3 = y2 * y
        val y4 = y3 * y
        val jde0 = 2451623.80984 + 365242.37404 * y + 0.05169 * y2 - 0.00411 * y3 - 0.00057 * y4
        val t = (jde0 - 2451545.0) / 36525.0
        val w = 35999.373 * t - 2.47
        val dl = 1.0 + 0.0334 * cos(Math.toRadians(w)) + 0.0007 * cos(Math.toRadians(2.0 * w))

        val coeffs = arrayOf(
            doubleArrayOf(485.0, 324.96, 1934.136),
            doubleArrayOf(203.0, 337.23, 32964.467),
            doubleArrayOf(199.0, 342.08, 20.186),
            doubleArrayOf(182.0, 27.85, 445267.112),
            doubleArrayOf(156.0, 73.14, 45036.886),
            doubleArrayOf(136.0, 171.52, 22518.443),
            doubleArrayOf(77.0, 222.54, 65928.934),
            doubleArrayOf(74.0, 296.72, 3034.906),
            doubleArrayOf(70.0, 243.58, 9037.513),
            doubleArrayOf(58.0, 119.81, 33718.147),
            doubleArrayOf(52.0, 297.17, 150.678),
            doubleArrayOf(50.0, 21.02, 2281.226),
            doubleArrayOf(45.0, 247.54, 29929.562),
            doubleArrayOf(44.0, 325.15, 31555.956),
            doubleArrayOf(29.0, 60.93, 4443.417),
            doubleArrayOf(18.0, 155.12, 67555.328),
            doubleArrayOf(17.0, 288.79, 4562.452),
            doubleArrayOf(16.0, 198.04, 62894.029),
            doubleArrayOf(14.0, 199.76, 31436.921),
            doubleArrayOf(12.0, 95.39, 14577.848),
            doubleArrayOf(12.0, 287.11, 31931.756),
            doubleArrayOf(12.0, 320.81, 34777.259),
            doubleArrayOf(9.0, 227.73, 1222.114),
            doubleArrayOf(8.0, 15.45, 16859.074)
        )
        var s = 0.0
        for (c in coeffs) {
            s += c[0] * cos(Math.toRadians(c[1] + c[2] * t))
        }
        val jde = jde0 + (0.00001 * s) / dl
        // Approximate Delta-T (~69s for modern era) and convert JD (TT) to Unix millis -> Tehran (UTC+3:30)
        val deltaTDays = 69.2 / 86400.0
        val jdUtc = jde - deltaTDays
        val unixMillis = ((jdUtc - 2440587.5) * 86400000.0).toLong()

        val cal = Calendar.getInstance(TimeZone.getTimeZone("GMT+03:30")).apply {
            timeInMillis = unixMillis
        }
        val gy = cal.get(Calendar.YEAR)
        val gm = cal.get(Calendar.MONTH) + 1
        val gd = cal.get(Calendar.DAY_OF_MONTH)
        val jDate = PersianCalendarHelper.gregorianToJalali(gy, gm, gd)
        val dow = PersianCalendarHelper.getPersianDayOfWeek(jDate.year, jDate.month, jDate.day)
        return EquinoxMomentInfo(
            jalaliDate = jDate,
            weekdayNameFa = PersianCalendarHelper.WEEKDAY_NAMES_PERSIAN.getOrElse(dow) { "" },
            weekdayNameEn = WEEKDAYS_EN.getOrElse(dow) { "" },
            hour = cal.get(Calendar.HOUR_OF_DAY),
            minute = cal.get(Calendar.MINUTE),
            second = cal.get(Calendar.SECOND),
            animal = animal
        )
    }
}

@Composable
fun YearAtAGlanceView(
    initialYear: Int,
    onSelectDate: (JalaliDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = rememberAppStrings()
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val today = remember { PersianCalendarHelper.getCurrentJalaliDate() }

    var activeYear by remember(initialYear) { mutableIntStateOf(initialYear) }

    val startEquinox = remember(activeYear) { PersianYearAstronomy.getEquinoxMoment(activeYear) }
    val nextEquinox = remember(activeYear) { PersianYearAstronomy.getEquinoxMoment(activeYear + 1) }

    val monthsHolidays = remember(activeYear) {
        (1..12).map { month ->
            val daysCount = PersianCalendarHelper.getDaysInJalaliMonth(activeYear, month)
            val items = mutableListOf<YearHolidayItem>()
            for (day in 1..daysCount) {
                val occs = PersianOccasionsHelper.getOccasionsForDate(month, day, activeYear)
                    .filter { it.isHoliday }
                if (occs.isNotEmpty()) {
                    val jDate = PersianCalendarHelper.jalaliFromParts(activeYear, month, day)
                    val dow = PersianCalendarHelper.getPersianDayOfWeek(activeYear, month, day)
                    items.add(
                        YearHolidayItem(
                            date = jDate,
                            weekdayFa = PersianCalendarHelper.WEEKDAY_NAMES_PERSIAN.getOrElse(dow) { "" },
                            weekdayEn = listOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri").getOrElse(dow) { "" },
                            titles = occs.map { it.title }.distinct()
                        )
                    )
                }
            }
            MonthHolidaysGroup(month = month, holidays = items)
        }
    }

    val totalOfficialHolidays = remember(monthsHolidays) {
        monthsHolidays.sumOf { it.holidays.size }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Year Selector Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { activeYear -= 1 },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = if (strings.isFa) "سال قبل" else "Previous year",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (strings.isFa) {
                            "سال ${strings.formatDigits(activeYear.toString())} در یک نگاه"
                        } else {
                            "Year ${activeYear} at a Glance"
                        },
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (strings.isFa) {
                            "${strings.formatDigits(totalOfficialHolidays.toString())} روز تعطیل رسمی (به جز جمعه‌ها)"
                        } else {
                            "$totalOfficialHolidays official holidays (excluding Fridays)"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { activeYear += 1 },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = if (strings.isFa) "سال بعد" else "Next year",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Top Card: Current Year Tahvil Moment & Traditional Animal Name
            item(key = "equinox_start_$activeYear") {
                EquinoxMomentCard(
                    targetYear = activeYear,
                    moment = startEquinox,
                    isNextYear = false,
                    isDarkTheme = isDarkTheme,
                    isFa = strings.isFa,
                    formatDigits = strings::formatDigits
                )
            }

            // 2. All 12 Months Official Holidays
            monthsHolidays.forEach { group ->
                item(key = "month_holidays_${activeYear}_${group.month}") {
                    val monthName = strings.jalaliMonths.getOrElse(group.month - 1) { "" }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(
                                                if (group.holidays.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
                                                CircleShape
                                            )
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = monthName,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                Surface(
                                    color = if (group.holidays.isNotEmpty()) {
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = if (group.holidays.isNotEmpty()) {
                                            if (strings.isFa) "${strings.formatDigits(group.holidays.size.toString())} تعطیلی"
                                            else "${group.holidays.size} holiday(s)"
                                        } else {
                                            if (strings.isFa) "بدون تعطیلی رسمی" else "No official holiday"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (group.holidays.isNotEmpty()) {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            if (group.holidays.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                Spacer(modifier = Modifier.height(6.dp))

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    group.holidays.forEach { item ->
                                        val isPast = (item.date.year < today.year) ||
                                            (item.date.year == today.year && item.date.month < today.month) ||
                                            (item.date.year == today.year && item.date.month == today.month && item.date.day < today.day)
                                        val isToday = item.date.formatted == today.formatted

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSelectDate(item.date) }
                                                .padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                color = if (isDarkTheme) Color(0xFF331414) else Color(0xFFFEE2E2),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                                                ),
                                                modifier = Modifier.width(66.dp)
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
                                                ) {
                                                    Text(
                                                        text = strings.formatDigits(item.date.day.toString()),
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                    Text(
                                                        text = if (strings.isFa) item.weekdayFa else item.weekdayEn,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(10.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.titles.joinToString(" • "),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isPast) {
                                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    lineHeight = 17.sp
                                                )
                                                if (isToday) {
                                                    Text(
                                                        text = if (strings.isFa) "امروز" else "Today",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Bottom Card: Next Year Tahvil Moment
            item(key = "equinox_next_${activeYear + 1}") {
                EquinoxMomentCard(
                    targetYear = activeYear + 1,
                    moment = nextEquinox,
                    isNextYear = true,
                    isDarkTheme = isDarkTheme,
                    isFa = strings.isFa,
                    formatDigits = strings::formatDigits
                )
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun EquinoxMomentCard(
    targetYear: Int,
    moment: EquinoxMomentInfo,
    isNextYear: Boolean,
    isDarkTheme: Boolean,
    isFa: Boolean,
    formatDigits: (String) -> String
) {
    val bgColor = if (isDarkTheme) Color(0xFF261D12) else Color(0xFFFEF3C7)
    val borderColor = if (isDarkTheme) Color(0xFFF59E0B).copy(alpha = 0.4f) else Color(0xFFF59E0B).copy(alpha = 0.55f)
    val accentColor = if (isDarkTheme) Color(0xFFFBBF24) else Color(0xFFB45309)

    val timeStr = String.format(java.util.Locale.US, "%02d:%02d:%02d", moment.hour, moment.minute, moment.second)
    val dateStr = if (isFa) {
        "${moment.weekdayNameFa} ${formatDigits(moment.jalaliDate.day.toString())} ${moment.jalaliDate.monthName} ${formatDigits(moment.jalaliDate.year.toString())}"
    } else {
        "${moment.weekdayNameEn}, ${moment.jalaliDate.day} ${moment.jalaliDate.monthName} ${moment.jalaliDate.year}"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isFa) {
                            if (isNextYear) "لحظه تحویل سال آینده (${formatDigits(targetYear.toString())})"
                            else "لحظه تحویل سال ${formatDigits(targetYear.toString())}"
                        } else {
                            if (isNextYear) "Next Year Equinox ($targetYear)"
                            else "Year $targetYear Equinox"
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }

                Surface(
                    color = accentColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isFa) {
                            "${moment.animal.emoji} سال ${moment.animal.nameFa}"
                        } else {
                            "${moment.animal.emoji} Year of the ${moment.animal.nameEn}"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Event,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = dateStr,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isFa) formatDigits(timeStr) else timeStr,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor
                    )
                }
            }
        }
    }
}
