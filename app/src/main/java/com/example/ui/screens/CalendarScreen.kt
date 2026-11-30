package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.calendar.JalaliDate
import com.example.calendar.PersianCalendarHelper
import com.example.calendar.PersianOccasionsHelper
import com.example.calendar.HijriCalendarUtils
import com.example.data.EventEntity
import com.example.data.TaskEntity
import com.example.ui.MainViewModel
import com.example.ui.CalendarViewMode
import com.example.ui.components.WeeklyNotebookCalendarView
import com.example.ui.components.AddEventDialog
import com.example.ui.components.AddTaskDialog
import com.example.ui.components.DeleteRecurringEventDialog
import com.example.ui.components.EditEventDialog
import com.example.ui.components.EditRecurringEventScopeDialog
import com.example.ui.components.EditTaskDialog
import com.example.ui.components.EditOccasionDialog
import com.example.ui.components.PrayerTimesCard
import com.example.ui.components.parseColor
import com.example.ui.rememberAppStrings

const val CALENDAR_PAGER_BASE_PAGE = 3000
const val CALENDAR_PAGER_BASE_YEAR = 1405
const val CALENDAR_PAGER_BASE_MONTH = 1

data class DayCellInfo(
    val dayNum: Int,
    val jalaliDate: JalaliDate,
    val gregorianDay: String,
    val hijriDay: String,
    val isFriday: Boolean,
    val isHoliday: Boolean
)

data class RecurringEditData(
    val baseEvent: EventEntity,
    val title: String,
    val description: String,
    val persianDate: String,
    val startTime: String,
    val category: String,
    val colorHex: String
)

// کش کوچک سلول‌های ماه: هنگام ورق‌زدنِ سریع، ماه‌هایی که تازه دیده شده‌اند از صفر ساخته نمی‌شوند
private val monthCellsCache = object : LinkedHashMap<String, List<DayCellInfo?>>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<DayCellInfo?>>): Boolean = size > 24
}

fun getMonthGridCells(year: Int, month: Int, occasionsVersion: Int): List<DayCellInfo?> {
    val cacheKey = "$year-$month-$occasionsVersion"
    synchronized(monthCellsCache) { monthCellsCache[cacheKey]?.let { return it } }
    val cells = buildMonthGridCells(year, month)
    synchronized(monthCellsCache) { monthCellsCache[cacheKey] = cells }
    return cells
}

private fun buildMonthGridCells(year: Int, month: Int): List<DayCellInfo?> {
    val daysInMonth = PersianCalendarHelper.getDaysInJalaliMonth(year, month)
    val firstDayOfWeek = PersianCalendarHelper.getPersianDayOfWeek(year, month, 1)
    val list = ArrayList<DayCellInfo?>(42)
    for (cellIndex in 0 until 42) {
        val dayNum = cellIndex - firstDayOfWeek + 1
        if (dayNum in 1..daysInMonth) {
            val cellJalali = JalaliDate(year, month, dayNum)
            val gDate = PersianCalendarHelper.jalaliToGregorian(year, month, dayNum)
            val hDate = PersianOccasionsHelper.getHijriDate(year, month, dayNum)
                ?: HijriCalendarUtils.persianToIslamic(year, month, dayNum)
            val isFriday = (cellIndex % 7) == 6
            val isHoliday = isFriday || PersianOccasionsHelper.isHoliday(month, dayNum, year)
            list.add(
                DayCellInfo(
                    dayNum = dayNum,
                    jalaliDate = cellJalali,
                    gregorianDay = gDate.day.toString(),
                    hijriDay = hDate.day.toString(),
                    isFriday = isFriday,
                    isHoliday = isHoliday
                )
            )
        } else {
            list.add(null)
        }
    }
    return list
}

fun calendarPageToJalali(page: Int): Pair<Int, Int> {
    val diff = page - CALENDAR_PAGER_BASE_PAGE
    val totalMonths = (CALENDAR_PAGER_BASE_YEAR * 12 + (CALENDAR_PAGER_BASE_MONTH - 1)) + diff
    val year = Math.floorDiv(totalMonths, 12)
    val month = Math.floorMod(totalMonths, 12) + 1
    return Pair(year, month)
}

fun jalaliToCalendarPage(year: Int, month: Int): Int {
    val totalMonths = year * 12 + (month - 1)
    val baseTotalMonths = CALENDAR_PAGER_BASE_YEAR * 12 + (CALENDAR_PAGER_BASE_MONTH - 1)
    return CALENDAR_PAGER_BASE_PAGE + (totalMonths - baseTotalMonths)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CalendarScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val selectedDate by viewModel.selectedDate.collectAsState()
    val viewYear by viewModel.currentViewYear.collectAsState()
    val viewMonth by viewModel.currentViewMonth.collectAsState()
    val events by viewModel.activeEvents.collectAsState()
    val tasks by viewModel.activeTasks.collectAsState()
    val notes by viewModel.activeNotes.collectAsState()
    val strings = rememberAppStrings()
    val calendarViewMode by viewModel.calendarViewMode.collectAsState()

    var showAddEventDialog by remember { mutableStateOf(false) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showDayAddChooser by remember { mutableStateOf(false) }
    var eventToEdit by remember { mutableStateOf<EventEntity?>(null) }
    var taskToEdit by remember { mutableStateOf<TaskEntity?>(null) }
    var recurringEventToDelete by remember { mutableStateOf<EventEntity?>(null) }
    var pendingRecurringEdit by remember { mutableStateOf<RecurringEditData?>(null) }

    val today = PersianCalendarHelper.getCurrentJalaliDate()
    val occasionsVersion by viewModel.occasionsVersion.collectAsState()
    val todayNavPulse by viewModel.todayNavPulse.collectAsState()

    val initialPage = remember { jalaliToCalendarPage(viewYear, viewMonth) }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { 6000 }
    )

    // Sync pager settled page -> ViewModel (فقط وقتی اسکرول به پایان رسید هماهنگ شود تا حین سوایپ لگی رخ ندهد)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val (pYear, pMonth) = calendarPageToJalali(page)
            viewModel.setViewYearMonth(pYear, pMonth)
        }
    }

    // دکمهٔ «امروز»: با پالس ناوبری هم همیشه عمل می‌کند؛ پرش دور فوری است و پرش نزدیک با انیمیشن
    LaunchedEffect(todayNavPulse) {
        if (todayNavPulse > 0) {
            val targetPage = jalaliToCalendarPage(today.year, today.month)
            val distance = kotlin.math.abs(targetPage - pagerState.currentPage)
            if (distance <= 2) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // Sync external changes (Today button clicks) -> pager animation
    LaunchedEffect(viewYear, viewMonth) {
        val targetPage = jalaliToCalendarPage(viewYear, viewMonth)
        if (pagerState.currentPage != targetPage && pagerState.settledPage != targetPage) {
            pagerState.animateScrollToPage(targetPage)
        }
    }

    // بهینه‌سازی جستجو با سرعت O(1) روی دستگاه‌های اندروید ۶
    val eventDatesMap = remember(events) { events.groupBy { it.persianDate } }
    val taskDatesSet = remember(tasks) { tasks.map { it.persianDueDate }.toSet() }
    val noteDatesSet = remember(notes) { notes.map { it.persianDate }.toSet() }

    val selectedDayOfWeekIdx = PersianCalendarHelper.getPersianDayOfWeek(selectedDate.year, selectedDate.month, selectedDate.day)
    val selectedDayOfWeekName = strings.weekdayNames.getOrElse(selectedDayOfWeekIdx) { "" }

    val selectedDayEvents = remember(events, selectedDate) { events.filter { it.persianDate == selectedDate.formatted } }
    val selectedDayTasks = remember(tasks, selectedDate) { tasks.filter { it.persianDueDate == selectedDate.formatted } }
    val selectedDayOccasions = remember(selectedDate, occasionsVersion) {
        PersianOccasionsHelper.getOccasionsForDate(selectedDate.month, selectedDate.day, selectedDate.year)
    }
    val isSelectedDayHoliday = remember(selectedDate, occasionsVersion) {
        PersianOccasionsHelper.isHoliday(selectedDate.month, selectedDate.day, selectedDate.year)
    }

    if (calendarViewMode == CalendarViewMode.YEAR_AT_GLANCE) {
        com.example.ui.components.YearAtAGlanceView(
            initialYear = viewYear,
            onSelectDate = { date ->
                viewModel.setSelectedDate(date)
                viewModel.setViewYearMonth(date.year, date.month)
                viewModel.exitYearAtGlance()
            },
            modifier = modifier.fillMaxSize()
        )
    } else if (calendarViewMode == CalendarViewMode.WEEK) {
        WeeklyNotebookCalendarView(
            viewModel = viewModel,
            onAddEventClick = { date ->
                viewModel.setSelectedDate(date)
                showAddEventDialog = true
            },
            onAddTaskClick = { date ->
                viewModel.setSelectedDate(date)
                showAddTaskDialog = true
            },
            onEditEventClick = { event ->
                eventToEdit = event
            },
            onEditTaskClick = { task ->
                taskToEdit = task
            },
            modifier = modifier.fillMaxSize()
        )
    } else {
        Box(modifier = modifier.fillMaxSize()) {
        // Single unified scrollable container so all details are visible on smaller Android 6 screens
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("calendar_scrollable_container"),
            contentPadding = PaddingValues(top = 4.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Calendar Grid Card (Stationary background with interactive swipeable days grid)
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    shape = RoundedCornerShape(14.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        // Current Viewed Month & Year Title (above the orange Gregorian/Hijri selected-date line)
                        val (curViewYear, curViewMonth) = calendarPageToJalali(pagerState.currentPage)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "${strings.jalaliMonths[curViewMonth - 1]} ${strings.formatDigits(curViewYear.toString())}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Selected Date Equivalents when viewing selectedDate's month,
                        // or Month Range Equivalents when swiping to another month
                        val hijriMonths = listOf("محرم", "صفر", "ربیع‌الاول", "ربیع‌الثانی", "جمادی‌الاول", "جمادی‌الثانی", "رجب", "شعبان", "رمضان", "شوال", "ذی‌القعده", "ذی‌الحجه")
                        val isViewingSelectedMonth = (curViewYear == selectedDate.year && curViewMonth == selectedDate.month)
                        val subHeaderText = if (isViewingSelectedMonth) {
                            val sGregorian = PersianCalendarHelper.jalaliToGregorian(selectedDate.year, selectedDate.month, selectedDate.day)
                            val sHijri = PersianOccasionsHelper.getHijriDate(selectedDate.year, selectedDate.month, selectedDate.day)
                                ?: HijriCalendarUtils.persianToIslamic(selectedDate.year, selectedDate.month, selectedDate.day)
                            val hMonthName = hijriMonths.getOrElse(sHijri.month - 1) { "" }
                            "${sGregorian.day} ${sGregorian.monthName} ${sGregorian.year}   ${PersianCalendarHelper.toPersianDigits(sHijri.year.toString())} \u200E$hMonthName\u200E ${PersianCalendarHelper.toPersianDigits(sHijri.day.toString())}"
                        } else {
                            val daysInViewedMonth = PersianCalendarHelper.getDaysInJalaliMonth(curViewYear, curViewMonth)
                            val firstG = PersianCalendarHelper.jalaliToGregorian(curViewYear, curViewMonth, 1)
                            val lastG = PersianCalendarHelper.jalaliToGregorian(curViewYear, curViewMonth, daysInViewedMonth)
                            val gRange = if (firstG.year == lastG.year) {
                                "${firstG.monthName} ${firstG.day} - ${lastG.monthName} ${lastG.day}, ${firstG.year}"
                            } else {
                                "${firstG.monthName} ${firstG.day}, ${firstG.year} - ${lastG.monthName} ${lastG.day}, ${lastG.year}"
                            }
                            val firstH = PersianOccasionsHelper.getHijriDate(curViewYear, curViewMonth, 1)
                                ?: HijriCalendarUtils.persianToIslamic(curViewYear, curViewMonth, 1)
                            val lastH = PersianOccasionsHelper.getHijriDate(curViewYear, curViewMonth, daysInViewedMonth)
                                ?: HijriCalendarUtils.persianToIslamic(curViewYear, curViewMonth, daysInViewedMonth)
                            val h1Name = hijriMonths.getOrElse(firstH.month - 1) { "" }
                            val h2Name = hijriMonths.getOrElse(lastH.month - 1) { "" }
                            val hRange = if (firstH.month == lastH.month) {
                                "${PersianCalendarHelper.toPersianDigits(firstH.year.toString())} \u200E$h1Name\u200E"
                            } else {
                                "${PersianCalendarHelper.toPersianDigits(firstH.year.toString())} \u200E$h1Name - $h2Name\u200E"
                            }
                            "$gRange   •   $hRange"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = subHeaderText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                style = androidx.compose.ui.text.TextStyle(textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                            )
                        }

                        // Weekday Titles (ش, ی, د, س, چ, پ, ج / Sa, Su, ...)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            strings.weekdayAbbr.forEachIndexed { idx, name ->
                                Text(
                                    text = name,
                                    modifier = Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (idx == 6) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Interactive Days Grid: Follows finger smoothly 1:1, card background stays fixed
                        HorizontalPager(
                            state = pagerState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds(),
                            key = { page -> page }
                        ) { page ->
                            val (currentYear, currentMonth) = remember(page) { calendarPageToJalali(page) }
                            val monthCells = remember(currentYear, currentMonth, occasionsVersion) {
                                getMonthGridCells(currentYear, currentMonth, occasionsVersion)
                            }

                            Column(modifier = Modifier.fillMaxWidth()) {
                                for (row in 0 until 6) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 0.dp),
                                        horizontalArrangement = Arrangement.SpaceAround
                                    ) {
                                        for (col in 0 until 7) {
                                            val cellIndex = row * 7 + col
                                            val cell = monthCells.getOrNull(cellIndex)

                                            if (cell != null) {
                                                val isSelected = cell.jalaliDate.formatted == selectedDate.formatted
                                                val isToday = cell.jalaliDate.formatted == today.formatted

                                                val cellEvents = eventDatesMap[cell.jalaliDate.formatted]
                                                val hasEvents = !cellEvents.isNullOrEmpty()
                                                val hasTasks = taskDatesSet.contains(cell.jalaliDate.formatted)
                                                val hasNotes = noteDatesSet.contains(cell.jalaliDate.formatted)

                                                // Only show circle for user-created content (not for national occasions)
                                                val hasUserContent = hasEvents || hasTasks || hasNotes
                                                val userContentCount = (if (hasEvents) 1 else 0) + (if (hasTasks) 1 else 0) + (if (hasNotes) 1 else 0)

                                                // Use event's own color if it's the only indicator, otherwise use primary
                                                val indicatorColor = when {
                                                    !hasUserContent -> Color.Transparent
                                                    userContentCount > 1 -> MaterialTheme.colorScheme.primary
                                                    hasEvents -> {
                                                        val firstEvent = cellEvents?.firstOrNull()
                                                        firstEvent?.let { parseColor(it.colorHex) } ?: MaterialTheme.colorScheme.primary
                                                    }
                                                    hasTasks -> MaterialTheme.colorScheme.tertiary
                                                    hasNotes -> Color(0xFFF59E0B)
                                                    else -> Color.Transparent
                                                }

                                                val isDarkGrid = MaterialTheme.colorScheme.background.luminance() < 0.5f
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(42.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .background(
                                                            when {
                                                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                                                isToday -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                                                else -> Color.Transparent
                                                            }
                                                        )
                                                        .then(
                                                            if (isSelected) Modifier.border(
                                                                1.5.dp,
                                                                MaterialTheme.colorScheme.primary,
                                                                RoundedCornerShape(6.dp)
                                                            )
                                                            else if (isDarkGrid) Modifier.border(
                                                                0.6.dp,
                                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                                                RoundedCornerShape(6.dp)
                                                            )
                                                            else Modifier
                                                        )
                                                        .combinedClickable(
                                                            onClick = { viewModel.setSelectedDate(cell.jalaliDate) },
                                                            onLongClick = {
                                                                viewModel.setSelectedDate(cell.jalaliDate)
                                                                showDayAddChooser = true
                                                            }
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.Center
                                                    ) {
                                                        // Persian Day with Circular Indicator for user content (Bold and Prominent)
                                                        Box(
                                                            modifier = Modifier
                                                                .size(24.dp)
                                                                .then(
                                                                    if (hasUserContent) Modifier.border(1.6.dp, indicatorColor, CircleShape) else Modifier
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = strings.formatDigits(cell.dayNum.toString()),
                                                                fontSize = 13.sp,
                                                                fontWeight = if (isSelected || isToday || cell.isHoliday) FontWeight.ExtraBold else FontWeight.Bold,
                                                                color = when {
                                                                    isSelected -> MaterialTheme.colorScheme.primary
                                                                    cell.isHoliday -> MaterialTheme.colorScheme.error
                                                                    else -> MaterialTheme.colorScheme.onSurface
                                                                }
                                                            )
                                                        }

                                                        // Gregorian & Hijri Days
                                                        Row(
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = strings.formatDigits(cell.hijriDay),
                                                                fontSize = 9.sp,
                                                                lineHeight = 11.sp,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                                                            )
                                                            Text(
                                                                text = cell.gregorianDay,
                                                                fontSize = 9.sp,
                                                                lineHeight = 11.sp,
                                                                maxLines = 1,
                                                                softWrap = false,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f).height(42.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. National & Religious Occasions Card for Selected Date + Custom Occasion Add
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                var showAddOccasionDialog by remember { mutableStateOf(false) }
                var occasionToEdit by remember { mutableStateOf<com.example.calendar.PersianOccasion?>(null) }
                val customOccasionsForDay = selectedDayOccasions.filter { it.customMonth != -1 }
                val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDarkTheme) {
                            Color(0xFF18181C)
                        } else {
                            if (isSelectedDayHoliday) Color(0xFFFEE2E2) else Color(0xFFF0FDF4)
                        }
                    ),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isDarkTheme) {
                            if (isSelectedDayHoliday) Color(0xFFF87171).copy(alpha = 0.45f)
                            else Color(0xFF2DD4BF).copy(alpha = 0.35f)
                        } else {
                            if (isSelectedDayHoliday) Color(0xFFFCA5A5) else Color(0xFFBBF7D0)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp)
                        .testTag("card_occasions")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Star,
                                    contentDescription = null,
                                    tint = if (isSelectedDayHoliday) {
                                        if (isDarkTheme) Color(0xFFF87171) else Color(0xFFDC2626)
                                    } else {
                                        if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF16A34A)
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.occasionsOfDayTitle,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelectedDayHoliday) {
                                        if (isDarkTheme) Color(0xFFF87171) else Color(0xFF991B1B)
                                    } else {
                                        if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF166534)
                                    }
                                )
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isSelectedDayHoliday) {
                                    Surface(
                                        color = if (isDarkTheme) Color(0xFFEF4444).copy(alpha = 0.25f) else Color(0xFFDC2626),
                                        shape = RoundedCornerShape(12.dp),
                                        border = if (isDarkTheme) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)) else null
                                    ) {
                                        Text(
                                            text = strings.officialHoliday,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDarkTheme) Color(0xFFFCA5A5) else Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                // Add custom occasion button
                                Surface(
                                    color = if (isDarkTheme) Color(0xFF2DD4BF).copy(alpha = 0.15f) else Color(0xFF16A34A).copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = if (isDarkTheme) androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2DD4BF).copy(alpha = 0.35f)) else null,
                                    modifier = Modifier.clickable { showAddOccasionDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = null,
                                            tint = if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF16A34A),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            strings.addOccasion,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF166534)
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedDayOccasions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))

                            selectedDayOccasions.forEach { occ ->
                                val isCustom = occ.customMonth != -1
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "• ${occ.title}",
                                        fontSize = 11.sp,
                                        fontWeight = if (occ.isHoliday) FontWeight.Bold else FontWeight.Normal,
                                        color = if (occ.isHoliday) {
                                            if (isDarkTheme) Color(0xFFF87171) else Color(0xFFB91C1C)
                                        } else {
                                            if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF1E293B)
                                        },
                                        lineHeight = 16.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { occasionToEdit = occ },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = strings.edit,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }

                                        if (isCustom) {
                                            IconButton(
                                                onClick = {
                                                    PersianOccasionsHelper.removeCustomOccasion(context, occ)
                                                    viewModel.refreshOccasions()
                                                    viewModel.setSelectedDate(selectedDate)
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = strings.delete,
                                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = strings.noOccasions,
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                        }
                    }
                }

                // Edit Occasion Dialog
                occasionToEdit?.let { occ ->
                    EditOccasionDialog(
                        occasion = occ,
                        currentDate = selectedDate,
                        onDismiss = { occasionToEdit = null },
                        onConfirm = { newTitle, month, day, isHoliday ->
                            PersianOccasionsHelper.updateCustomOccasion(
                                context, occ, newTitle, month, day, isHoliday
                            )
                            viewModel.refreshOccasions()
                            viewModel.setSelectedDate(selectedDate)
                            occasionToEdit = null
                        },
                        onDelete = {
                            PersianOccasionsHelper.removeCustomOccasion(context, occ)
                            viewModel.refreshOccasions()
                            viewModel.setSelectedDate(selectedDate)
                            occasionToEdit = null
                        }
                    )
                }

                // Add Custom Occasion Dialog
                if (showAddOccasionDialog) {
                    var occasionTitle by remember { mutableStateOf("") }
                    var isHolidayCheck by remember { mutableStateOf(false) }

                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { showAddOccasionDialog = false },
                        title = {
                            Text(
                                "ثبت مناسبت توسط کاربر",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Show the selected date
                                Surface(
                                    color = if (isDarkTheme) Color(0xFF1E1E24) else Color(0xFFF0FDF4),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${PersianCalendarHelper.toPersianDigits(selectedDate.day.toString())} ${selectedDate.monthName}  (هر سال تکرار می‌شود)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isDarkTheme) Color(0xFF2DD4BF) else Color(0xFF166534)
                                        )
                                    }
                                }

                                androidx.compose.material3.OutlinedTextField(
                                    value = occasionTitle,
                                    onValueChange = { occasionTitle = it },
                                    label = { Text("عنوان مناسبت") },
                                    placeholder = { Text("مثلاً: سالگرد شهادت فلانی، تولد...") },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    androidx.compose.material3.Checkbox(
                                        checked = isHolidayCheck,
                                        onCheckedChange = { isHolidayCheck = it }
                                    )
                                    Text("روز تعطیل", fontSize = 12.sp)
                                }
                            }
                        },
                        confirmButton = {
                            androidx.compose.material3.Button(
                                onClick = {
                                    if (occasionTitle.isNotBlank()) {
                                        PersianOccasionsHelper.addCustomOccasion(
                                            context, occasionTitle,
                                            selectedDate.month, selectedDate.day,
                                            isHolidayCheck
                                        )
                                        showAddOccasionDialog = false
                                        viewModel.refreshOccasions()
                                        viewModel.setSelectedDate(selectedDate)
                                    }
                                }
                            ) { Text("ثبت") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = { showAddOccasionDialog = false }) {
                                Text("انصراف")
                            }
                        }
                    )
                }
            }

            // 4. Ultra-Lightweight Offline Prayer Times Card (Dynamically updates with selectedDate!)
            item {
                PrayerTimesCard(
                    viewModel = viewModel,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }

            // 5. Selected Day Details Header
            item {
                val selGDate = PersianCalendarHelper.jalaliToGregorian(selectedDate.year, selectedDate.month, selectedDate.day)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "$selectedDayOfWeekName ${strings.formatDigits(selectedDate.day.toString())} ${strings.jalaliMonths[selectedDate.month - 1]} ${strings.formatDigits(selectedDate.year.toString())}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${strings.gregorianEquivalent} ${selGDate.formatted} (${selGDate.day} ${selGDate.monthName} ${selGDate.year} - $selectedDayOfWeekName)",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = strings.plansCount(selectedDayEvents.size + selectedDayTasks.size),
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // 6. Events List for Selected Day
            if (selectedDayEvents.isEmpty() && selectedDayTasks.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = strings.noPlansForDay,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showAddEventDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.addEvent, fontSize = 11.sp)
                                }
                                OutlinedButton(onClick = { showAddTaskDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.addTask, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                if (selectedDayEvents.isNotEmpty()) {
                    items(selectedDayEvents, key = { it.id }) { event ->
                        Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                            EventItemCard(
                                event = event,
                                onClick = { eventToEdit = event },
                                onEdit = { eventToEdit = event },
                                onDelete = {
                                    if (!event.recurrenceId.isNullOrBlank()) {
                                        recurringEventToDelete = event
                                    } else {
                                        viewModel.deleteEvent(event.id)
                                    }
                                }
                            )
                        }
                    }
                }

                if (selectedDayTasks.isNotEmpty()) {
                    item {
                        Text(
                            text = strings.tasksOfDayTitle,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
                        )
                    }

                    items(selectedDayTasks, key = { it.id }) { task ->
                        Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                            TaskItemCard(
                                task = task,
                                onToggle = { isChecked -> viewModel.toggleTask(task.id, isChecked) },
                                onEdit = { taskToEdit = task },
                                onDelete = { viewModel.deleteTask(task.id) }
                            )
                        }
                    }
                }
            }
        }

    }
    }

    if (showAddEventDialog) {
        AddEventDialog(
            initialDate = selectedDate,
            onDismiss = { showAddEventDialog = false },
            onConfirm = { title, desc, pDate, time, cat, col, isRecurring, recurrenceConfig ->
                viewModel.addEvent(
                    title = title,
                    description = desc,
                    persianDate = pDate,
                    time = time,
                    category = cat,
                    colorHex = col,
                    isWeeklyRecurring = isRecurring,
                    recurrenceConfig = recurrenceConfig
                )
                showAddEventDialog = false
            }
        )
    }

    if (showDayAddChooser) {
        val isDarkDialog = MaterialTheme.colorScheme.background.luminance() < 0.5f
        val chooserBtnBorder = androidx.compose.foundation.BorderStroke(
            width = 1.2.dp,
            color = if (isDarkDialog) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            else MaterialTheme.colorScheme.outline
        )
        val chooserBtnColors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            containerColor = if (isDarkDialog) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            else Color.Transparent
        )
        AlertDialog(
            onDismissRequest = { showDayAddChooser = false },
            title = { Text(strings.addChooserTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showDayAddChooser = false
                            showAddEventDialog = true
                        },
                        border = chooserBtnBorder,
                        colors = chooserBtnColors,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.newEvent, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            showDayAddChooser = false
                            showAddTaskDialog = true
                        },
                        border = chooserBtnBorder,
                        colors = chooserBtnColors,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(strings.newTask, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showDayAddChooser = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            initialDate = selectedDate,
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, dueDate, priority, category ->
                viewModel.addTask(title, dueDate, priority, category)
                showAddTaskDialog = false
            }
        )
    }

    taskToEdit?.let { task ->
        EditTaskDialog(
            task = task,
            onDismiss = { taskToEdit = null },
            onConfirm = { title, dueDate, priority, category ->
                viewModel.updateTask(
                    task.copy(
                        title = title,
                        persianDueDate = dueDate,
                        priority = priority,
                        category = category,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                taskToEdit = null
            },
            onDelete = {
                viewModel.deleteTask(task.id)
                taskToEdit = null
            }
        )
    }

    eventToEdit?.let { event ->
        EditEventDialog(
            initialEvent = event,
            onDismiss = { eventToEdit = null },
            onConfirm = { title, desc, pDate, time, cat, col ->
                if (!event.recurrenceId.isNullOrBlank()) {
                    pendingRecurringEdit = RecurringEditData(
                        baseEvent = event,
                        title = title,
                        description = desc,
                        persianDate = pDate,
                        startTime = time,
                        category = cat,
                        colorHex = col
                    )
                } else {
                    viewModel.updateEvent(
                        event.copy(
                            title = title,
                            description = desc,
                            persianDate = pDate,
                            startTime = time,
                            endTime = "",
                            category = cat,
                            colorHex = col,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                eventToEdit = null
            },
            onDelete = {
                val ev = event
                eventToEdit = null
                if (!ev.recurrenceId.isNullOrBlank()) {
                    recurringEventToDelete = ev
                } else {
                    viewModel.deleteEvent(ev.id)
                }
            }
        )
    }

    pendingRecurringEdit?.let { pending ->
        EditRecurringEventScopeDialog(
            onDismiss = { pendingRecurringEdit = null },
            onEditSingle = {
                viewModel.updateEvent(
                    pending.baseEvent.copy(
                        title = pending.title,
                        description = pending.description,
                        persianDate = pending.persianDate,
                        startTime = pending.startTime,
                        endTime = "",
                        category = pending.category,
                        colorHex = pending.colorHex,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                pendingRecurringEdit = null
            },
            onEditFuture = {
                val recId = pending.baseEvent.recurrenceId
                if (!recId.isNullOrBlank()) {
                    viewModel.updateRecurringEventsFromDate(
                        recurrenceId = recId,
                        fromPersianDate = pending.baseEvent.persianDate,
                        title = pending.title,
                        description = pending.description,
                        startTime = pending.startTime,
                        endTime = "",
                        category = pending.category,
                        colorHex = pending.colorHex
                    )
                } else {
                    viewModel.updateEvent(
                        pending.baseEvent.copy(
                            title = pending.title,
                            description = pending.description,
                            persianDate = pending.persianDate,
                            startTime = pending.startTime,
                            endTime = "",
                            category = pending.category,
                            colorHex = pending.colorHex,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                pendingRecurringEdit = null
            },
            onEditAll = {
                val recId = pending.baseEvent.recurrenceId
                if (!recId.isNullOrBlank()) {
                    viewModel.updateAllRecurringEvents(
                        recurrenceId = recId,
                        title = pending.title,
                        description = pending.description,
                        startTime = pending.startTime,
                        endTime = "",
                        category = pending.category,
                        colorHex = pending.colorHex
                    )
                } else {
                    viewModel.updateEvent(
                        pending.baseEvent.copy(
                            title = pending.title,
                            description = pending.description,
                            persianDate = pending.persianDate,
                            startTime = pending.startTime,
                            endTime = "",
                            category = pending.category,
                            colorHex = pending.colorHex,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                pendingRecurringEdit = null
            }
        )
    }

    recurringEventToDelete?.let { event ->
        DeleteRecurringEventDialog(
            onDismiss = { recurringEventToDelete = null },
            onDeleteSingle = {
                viewModel.deleteEvent(event.id)
                recurringEventToDelete = null
            },
            onDeleteFuture = {
                val recId = event.recurrenceId
                if (!recId.isNullOrBlank()) {
                    viewModel.deleteRecurringEventsFromDate(recId, event.persianDate)
                } else {
                    viewModel.deleteEvent(event.id)
                }
                recurringEventToDelete = null
            },
            onDeleteAll = {
                val recId = event.recurrenceId
                if (!recId.isNullOrBlank()) {
                    viewModel.deleteAllRecurringEvents(recId)
                } else {
                    viewModel.deleteEvent(event.id)
                }
                recurringEventToDelete = null
            }
        )
    }
}

@Composable
fun EventItemCard(
    event: EventEntity,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val strings = rememberAppStrings()
    val reminderMatch = remember(event.description) {
        Regex("\\[یادآوری:([^\\]]+)\\]").find(event.description)?.groupValues?.getOrNull(1)?.trim()
    }
    val cleanDescription = remember(event.description) {
        event.description.replace(Regex("\\[یادآوری:[^\\]]+\\]"), "").trim()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Category/Color Accent Bar
            Box(
                modifier = Modifier
                    .size(width = 4.dp, height = 38.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(parseColor(event.colorHex))
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                if (cleanDescription.isNotBlank()) {
                    Text(
                        text = cleanDescription,
                        style = MaterialTheme.typography.bodySmall,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 3.dp)
                ) {
                    if (event.startTime.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = strings.formatDigits(event.startTime),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (reminderMatch != null && reminderMatch != "بدون زنگ") {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "⏰ $reminderMatch",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }

                    if (event.recurrenceRule == "WEEKLY") {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Repeat,
                                    contentDescription = null,
                                    modifier = Modifier.size(10.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = if (strings.isFa) "تکرار هفتگی" else "Weekly",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    Surface(
                        color = parseColor(event.colorHex).copy(alpha = 0.15f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = strings.taskTag(event.category),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = parseColor(event.colorHex),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = strings.edit,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                }

                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun EventItemCardPreview() {
    MaterialTheme {
        Surface {
            EventItemCard(
                event = EventEntity(
                    id = "1",
                    title = "جلسه با تیم فنی",
                    description = "[یادآوری:۱۵ دقیقه قبل] بررسی موارد اسپرینت جدید",
                    persianDate = "1402/08/15",
                    startTime = "10:30",
                    endTime = "",
                    category = "کاری",
                    colorHex = "#3b82f6",
                    updatedAt = 0L,
                    isDeleted = false
                ),
                onClick = {},
                onEdit = {},
                onDelete = {}
            )
        }
    }
}
