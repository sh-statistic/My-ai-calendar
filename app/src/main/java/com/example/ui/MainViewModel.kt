package com.example.ui

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.calendar.GregorianDate
import com.example.calendar.JalaliDate
import com.example.calendar.PersianCalendarHelper
import com.example.calendar.PersianOccasionsHelper
import com.example.calendar.EventRecurrenceConfig
import com.example.calendar.EventRecurrenceHelper
import com.example.calendar.RecurrenceFrequency
import com.example.calendar.RecurrenceEndType
import com.example.data.AppDatabase
import com.example.data.AppRepository
import com.example.data.EventEntity
import com.example.data.NoteEntity
import com.example.data.SyncData
import com.example.data.SyncLogEntity
import com.example.data.TaskEntity
import com.example.chat.AiProvider
import com.example.chat.ApiKeyManager
import com.example.chat.ChatMessage
import com.example.chat.ChatRole
import com.example.chat.ChatSender
import com.example.chat.GeminiChatService
import com.example.sync.LocalHttpSyncServer
import com.example.sync.GoogleCalendarSyncManager
import com.example.sync.NetworkUtils
import com.example.prayer.FajrAlarmManager
import com.example.prayer.FajrAlarmSettings
import com.example.prayer.IranianCity
import com.example.prayer.NextPrayerInfo
import com.example.prayer.PrayerTimes
import com.example.prayer.PrayerTimesCalculator
import com.example.update.AppUpdateManager
import com.example.update.UpdateInfo
import com.example.update.UpdateDownloadState
import java.io.File
import com.example.alarm.EventAlarmScheduler
import com.example.memento.MementoMoriManager
import com.example.settings.AppPreferences
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import java.util.UUID

enum class CalendarViewMode {
    MONTH, WEEK, YEAR_AT_GLANCE
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    init {
        PersianOccasionsHelper.loadCustomOccasions(application)
    }

    private val database = AppDatabase.getInstance(application)
    val repository = AppRepository(database)

    val activeEvents: StateFlow<List<EventEntity>> = repository.allActiveEvents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeTasks: StateFlow<List<TaskEntity>> = repository.allActiveTasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeNotes: StateFlow<List<NoteEntity>> = repository.allActiveNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedNotes: StateFlow<List<NoteEntity>> = repository.archivedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedNotes: StateFlow<List<NoteEntity>> = repository.trashedNotes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // درخواست باز کردن یک یادداشت مشخص (مثلاً از لمس اعلان یادآور)
    private val _openNoteRequest = MutableStateFlow<String?>(null)
    val openNoteRequest: StateFlow<String?> = _openNoteRequest.asStateFlow()

    fun requestOpenNote(id: String) {
        _openNoteRequest.value = id
    }

    fun consumeOpenNoteRequest() {
        _openNoteRequest.value = null
    }

    // ویرایشگر یادداشت روی پنجرهٔ اصلی باز می‌شود، نه در دیالوگ جدا؛ پنجرهٔ اصلی با صفحه‌کلید درست کوچک می‌شود
    private val _noteEditorRequest = MutableStateFlow<NoteEditorRequest?>(null)
    val noteEditorRequest: StateFlow<NoteEditorRequest?> = _noteEditorRequest.asStateFlow()

    fun openNoteEditor(request: NoteEditorRequest) {
        _noteEditorRequest.value = request
    }

    fun closeNoteEditor() {
        _noteEditorRequest.value = null
    }

    val syncLogs: StateFlow<List<SyncLogEntity>> = repository.recentSyncLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Language State
    private val _appLanguage = MutableStateFlow(AppPreferences.getAppLanguage(application))
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    fun setAppLanguage(lang: String) {
        AppPreferences.setAppLanguage(getApplication(), lang)
        _appLanguage.value = lang
        com.example.widget.PersistentCalendarNotifier.refresh(getApplication())
    }

    // Dark Mode Theme State
    private val _isDarkMode = MutableStateFlow(AppPreferences.isDarkMode(application))
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    fun toggleDarkMode() {
        val next = !_isDarkMode.value
        _isDarkMode.value = next
        AppPreferences.setDarkMode(getApplication(), next)
    }

    fun setDarkMode(enabled: Boolean) {
        _isDarkMode.value = enabled
        AppPreferences.setDarkMode(getApplication(), enabled)
    }

    // Calendar View Mode (MONTH vs WEEK vs YEAR_AT_GLANCE)
    private var lastGridViewMode: CalendarViewMode =
        if (AppPreferences.getCalendarViewMode(application) == "WEEK") CalendarViewMode.WEEK else CalendarViewMode.MONTH

    private val _calendarViewMode = MutableStateFlow(lastGridViewMode)
    val calendarViewMode: StateFlow<CalendarViewMode> = _calendarViewMode.asStateFlow()

    fun toggleCalendarViewMode() {
        val next = when (_calendarViewMode.value) {
            CalendarViewMode.MONTH -> CalendarViewMode.WEEK
            CalendarViewMode.WEEK -> CalendarViewMode.YEAR_AT_GLANCE
            CalendarViewMode.YEAR_AT_GLANCE -> CalendarViewMode.MONTH
        }
        if (next == CalendarViewMode.MONTH || next == CalendarViewMode.WEEK) {
            lastGridViewMode = next
            AppPreferences.setCalendarViewMode(getApplication(), next.name)
        }
        _calendarViewMode.value = next
    }

    fun exitYearAtGlance() {
        if (_calendarViewMode.value == CalendarViewMode.YEAR_AT_GLANCE) {
            _calendarViewMode.value = lastGridViewMode
        }
    }

    fun setCalendarViewMode(mode: CalendarViewMode) {
        if (mode == CalendarViewMode.MONTH || mode == CalendarViewMode.WEEK) {
            lastGridViewMode = mode
            AppPreferences.setCalendarViewMode(getApplication(), mode.name)
        }
        _calendarViewMode.value = mode
    }

    // Calendar State
    private val todayJalali = PersianCalendarHelper.getCurrentJalaliDate()
    private val _selectedDate = MutableStateFlow(todayJalali)
    val selectedDate: StateFlow<JalaliDate> = _selectedDate.asStateFlow()

    // پالس ناوبری «امروز»: با هر بار فشردن دکمهٔ امروز یکی زیاد می‌شود؛ نماهای تقویم به این پالس گوش می‌دهند تا
    // حتی وقتی تاریخ انتخابی از قبل «امروز» است (مثلاً کاربر فقط با سوایپ هفته‌ها را عوض کرده) باز هم به امروز بپرند.
    private val _todayNavPulse = MutableStateFlow(0)
    val todayNavPulse: StateFlow<Int> = _todayNavPulse.asStateFlow()

    private val _currentViewYear = MutableStateFlow(todayJalali.year)
    val currentViewYear: StateFlow<Int> = _currentViewYear.asStateFlow()

    private val _currentViewMonth = MutableStateFlow(todayJalali.month)
    val currentViewMonth: StateFlow<Int> = _currentViewMonth.asStateFlow()

    private val _occasionsVersion = MutableStateFlow(0)
    val occasionsVersion: StateFlow<Int> = _occasionsVersion.asStateFlow()

    fun refreshOccasions() {
        _occasionsVersion.value += 1
    }

    // Memento Mori (Life Grid) Monthly & Yearly Reflection State
    val mementoManager = MementoMoriManager(application)

    private val _pendingReflectionMonthIdx = MutableStateFlow<Int?>(null)
    val pendingReflectionMonthIdx: StateFlow<Int?> = _pendingReflectionMonthIdx.asStateFlow()

    private val _mementoRevision = MutableStateFlow(0)
    val mementoRevision: StateFlow<Int> = _mementoRevision.asStateFlow()

    fun checkMementoMonthAndYearStatus() {
        val progress = mementoManager.calculateProgress()
        if (progress.isConfigured && progress.currentMonthIndex >= 0) {
            val pendingMonth = mementoManager.getPendingCompletedMonthIndex(progress.currentMonthIndex)
            _pendingReflectionMonthIdx.value = pendingMonth
            syncCompletedYearlyReflections()
        } else {
            _pendingReflectionMonthIdx.value = null
        }
        _mementoRevision.value += 1
    }

    fun saveMonthlyReflection(monthIdx: Int, noteText: String, markPromptHandled: Boolean = false) {
        mementoManager.saveReflectionNote(monthIdx, noteText)
        val progress = mementoManager.calculateProgress()
        if (markPromptHandled || monthIdx == _pendingReflectionMonthIdx.value) {
            mementoManager.acknowledgeMonthCompleted(progress.currentMonthIndex)
            _pendingReflectionMonthIdx.value = null
        }
        _mementoRevision.value += 1

        val yearIdx = monthIdx / 12
        val currentYearIdx = if (progress.currentMonthIndex >= 0) progress.currentMonthIndex / 12 else -1
        if (yearIdx < currentYearIdx) {
            // اگر ماه مربوط به سالی است که به پایان رسیده، کارنامه آن سال در یادداشت‌ها به‌طور خودکار ایجاد یا آپدیت شود
            syncYearReflectionToNotes(yearIdx, isAutomatic = true)
        } else {
            // اگر برای سال جاری هم قبلاً کارنامه‌ای در یادداشت‌ها ثبت شده بود، آن را به‌روز نگه دار
            viewModelScope.launch(Dispatchers.IO) {
                val persianYear = mementoManager.getBirthYear() + yearIdx
                val noteId = "yearly_reflection_$persianYear"
                val existing = repository.allActiveNotes.first().find { it.id == noteId }
                if (existing != null) {
                    syncYearReflectionToNotes(yearIdx, isAutomatic = true)
                }
            }
        }
    }

    fun dismissMonthlyReflectionPrompt() {
        val progress = mementoManager.calculateProgress()
        mementoManager.acknowledgeMonthCompleted(progress.currentMonthIndex)
        _pendingReflectionMonthIdx.value = null
    }

    fun syncCompletedYearlyReflections() {
        viewModelScope.launch(Dispatchers.IO) {
            val progress = mementoManager.calculateProgress()
            if (!progress.isConfigured || progress.currentMonthIndex < 0) return@launch
            val currentYearIdx = progress.currentMonthIndex / 12
            if (currentYearIdx <= 0) return@launch

            val isFa = _appLanguage.value == "fa"
            val existingNotes = repository.allActiveNotes.first()

            for (yearIdx in 0 until currentYearIdx) {
                val builtNote = mementoManager.buildYearlyReflectionNote(yearIdx, isFa) ?: continue
                val existing = existingNotes.find { it.id == builtNote.id }
                if (existing == null) {
                    repository.insertNote(builtNote)
                    logMessage("کارنامه عملکرد سالانه به صورت خودکار در یادداشت‌ها ثبت شد: ${builtNote.title}")
                } else if (existing.content != builtNote.content || existing.title != builtNote.title) {
                    repository.insertNote(
                        builtNote.copy(
                            colorHex = existing.colorHex,
                            isPinned = existing.isPinned,
                            isDeleted = false,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    fun syncYearReflectionToNotes(
        yearIdx: Int,
        isAutomatic: Boolean = false,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val isFa = _appLanguage.value == "fa"
            val builtNote = mementoManager.buildYearlyReflectionNote(yearIdx, isFa)
            if (builtNote == null) {
                val msg = if (isFa) "هنوز یادداشتی برای ماه‌های این سال ثبت نشده است." else "No monthly notes recorded for this year yet."
                onResult(false, msg)
                return@launch
            }
            val existing = repository.allActiveNotes.first().find { it.id == builtNote.id }
            val finalNote = if (existing != null) {
                builtNote.copy(
                    colorHex = existing.colorHex,
                    isPinned = existing.isPinned,
                    isDeleted = false,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                builtNote
            }
            repository.insertNote(finalNote)
            if (!isAutomatic) {
                logMessage("کارنامه سالانه در یادداشت‌ها ثبت/به‌روزرسانی شد: ${finalNote.title}")
            }
            val msg = if (isFa) {
                "کارنامه عملکرد سال در بخش «یادداشت‌ها» ثبت و به‌روزرسانی شد ✓"
            } else {
                "Yearly review saved to Notes ✓"
            }
            onResult(true, msg)
        }
    }

    // Sync Server State
    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _serverIp = MutableStateFlow(NetworkUtils.getLocalIpAddress())
    val serverIp: StateFlow<String> = _serverIp.asStateFlow()

    private val _serverPort = MutableStateFlow(8080)
    val serverPort: StateFlow<Int> = _serverPort.asStateFlow()

    private val _serverToken = MutableStateFlow("")
    val serverToken: StateFlow<String> = _serverToken.asStateFlow()

    private val _activityLogList = MutableStateFlow<List<String>>(emptyList())
    val activityLogList: StateFlow<List<String>> = _activityLogList.asStateFlow()

    // Google Calendar Sync (via Calendar Content Provider)
    val googleCalSyncManager = GoogleCalendarSyncManager(application)
    private val _isGoogleCalendarEnabled = MutableStateFlow(false)
    val isGoogleCalendarEnabled: StateFlow<Boolean> = _isGoogleCalendarEnabled.asStateFlow()

    private val _googleCalendars = MutableStateFlow<List<GoogleCalendarSyncManager.CalendarAccount>>(emptyList())
    val googleCalendars: StateFlow<List<GoogleCalendarSyncManager.CalendarAccount>> = _googleCalendars.asStateFlow()

    private val _selectedGoogleCalName = MutableStateFlow(googleCalSyncManager.getSelectedCalendarName())
    val selectedGoogleCalName: StateFlow<String> = _selectedGoogleCalName.asStateFlow()

    private val _selectedGoogleCalId = MutableStateFlow(googleCalSyncManager.getSelectedCalendarId())
    val selectedGoogleCalId: StateFlow<Long> = _selectedGoogleCalId.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // Prayer Times & Fajr Smart Alarm State (100% Offline, Tehran Geophysics Method)
    private val _fajrAlarmSettings = MutableStateFlow(FajrAlarmManager.getSettings(application))
    val fajrAlarmSettings: StateFlow<FajrAlarmSettings> = _fajrAlarmSettings.asStateFlow()

    private val _selectedCity = MutableStateFlow(
        PrayerTimesCalculator.getCityByName(_fajrAlarmSettings.value.cityName)
    )
    val selectedCity: StateFlow<IranianCity> = _selectedCity.asStateFlow()

    private val _prayerTimes = MutableStateFlow(calculateCurrentPrayerTimes())
    val prayerTimes: StateFlow<PrayerTimes> = _prayerTimes.asStateFlow()

    private val _nextPrayerInfo = MutableStateFlow(calculateNextPrayerInfo())
    val nextPrayerInfo: StateFlow<NextPrayerInfo> = _nextPrayerInfo.asStateFlow()

    // In-App GitHub Update & Safety Auto-Backup
    private val _availableUpdate = MutableStateFlow<UpdateInfo?>(null)
    val availableUpdate: StateFlow<UpdateInfo?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateStatusMessage = MutableStateFlow<String?>(null)
    val updateStatusMessage: StateFlow<String?> = _updateStatusMessage.asStateFlow()

    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private val _showExternalBackupPrompt = MutableStateFlow(false)
    val showExternalBackupPrompt: StateFlow<Boolean> = _showExternalBackupPrompt.asStateFlow()

    fun dismissExternalBackupPrompt() {
        _showExternalBackupPrompt.value = false
    }

    private fun calculateCurrentPrayerTimes(): PrayerTimes {
        val date = _selectedDate?.value ?: PersianCalendarHelper.getCurrentJalaliDate()
        val gDate = PersianCalendarHelper.jalaliToGregorian(date.year, date.month, date.day)
        val city = _selectedCity?.value ?: PrayerTimesCalculator.CITIES.first()
        return PrayerTimesCalculator.calculatePrayerTimes(
            lat = city.latitude,
            lng = city.longitude,
            year = gDate.year,
            month = gDate.month,
            day = gDate.day
        )
    }

    private fun calculateNextPrayerInfo(): NextPrayerInfo {
        val now = Calendar.getInstance()
        val times = _prayerTimes?.value ?: calculateCurrentPrayerTimes()
        val today = PersianCalendarHelper.getCurrentJalaliDate()
        val curDate = _selectedDate?.value ?: today
        return if (curDate.formatted == today.formatted) {
            PrayerTimesCalculator.getNextPrayer(
                times = times,
                currentHour = now.get(Calendar.HOUR_OF_DAY),
                currentMinute = now.get(Calendar.MINUTE)
            )
        } else {
            NextPrayerInfo("اذان صبح", times.fajr, 0)
        }
    }

    fun selectCity(city: IranianCity) {
        _selectedCity.value = city
        val updatedTimes = calculateCurrentPrayerTimes()
        _prayerTimes.value = updatedTimes
        _nextPrayerInfo.value = calculateNextPrayerInfo()

        // Update city in alarm settings as well
        val currentSettings = _fajrAlarmSettings.value.copy(cityName = city.nameFa)
        _fajrAlarmSettings.value = currentSettings
        FajrAlarmManager.saveSettings(getApplication(), currentSettings)
        logMessage("شهر اوقات شرعی به «${city.nameFa}» تغییر یافت.")
    }

    private var fajrAlarmJob: Job? = null

    fun updatePrayerAlarms(transform: (FajrAlarmSettings) -> FajrAlarmSettings) {
        val current = transform(_fajrAlarmSettings.value).copy(cityName = _selectedCity.value.nameFa)
        _fajrAlarmSettings.value = current
        fajrAlarmJob?.cancel()
        fajrAlarmJob = viewModelScope.launch(Dispatchers.IO) {
            FajrAlarmManager.saveSettings(getApplication(), current)
        }
    }

    fun updateFajrAlarm(isEnabled: Boolean, offsetMinutes: Int) {
        val prev = _fajrAlarmSettings.value
        if (prev.isEnabled == isEnabled && prev.offsetMinutesBefore == offsetMinutes) {
            return
        }

        val current = prev.copy(
            isEnabled = isEnabled,
            offsetMinutesBefore = offsetMinutes,
            cityName = _selectedCity.value.nameFa
        )
        _fajrAlarmSettings.value = current

        fajrAlarmJob?.cancel()
        fajrAlarmJob = viewModelScope.launch(Dispatchers.IO) {
            FajrAlarmManager.saveSettings(getApplication(), current)
            if (isEnabled) {
                val offsetText = when {
                    offsetMinutes > 0 -> "$offsetMinutes دقیقه قبل از اذان"
                    offsetMinutes < 0 -> {
                        val after = -offsetMinutes
                        if (after == 60) "۱ ساعت بعد از اذان" else "$after دقیقه بعد از اذان"
                    }
                    else -> "همزمان با اذان"
                }
                logMessage("هشدار هوشمند اذان صبح فعال شد ($offsetText).")
            } else {
                logMessage("هشدار هوشمند اذان صبح غیرفعال شد.")
            }
        }
    }

    fun refreshPrayerTimes() {
        _prayerTimes.value = calculateCurrentPrayerTimes()
        _nextPrayerInfo.value = calculateNextPrayerInfo()
    }

    // Calendar Navigation
    fun setSelectedDate(date: JalaliDate) {
        _selectedDate.value = date
        val updatedTimes = calculateCurrentPrayerTimes()
        _prayerTimes.value = updatedTimes
        _nextPrayerInfo.value = calculateNextPrayerInfo()
    }

    fun setToday() {
        val today = PersianCalendarHelper.getCurrentJalaliDate()
        _todayNavPulse.value += 1
        _selectedDate.value = today
        _currentViewYear.value = today.year
        _currentViewMonth.value = today.month
        val updatedTimes = calculateCurrentPrayerTimes()
        _prayerTimes.value = updatedTimes
        _nextPrayerInfo.value = calculateNextPrayerInfo()
    }

    fun previousMonth() {
        if (_currentViewMonth.value == 1) {
            _currentViewMonth.value = 12
            _currentViewYear.value -= 1
        } else {
            _currentViewMonth.value -= 1
        }
    }

    fun nextMonth() {
        if (_currentViewMonth.value == 12) {
            _currentViewMonth.value = 1
            _currentViewYear.value += 1
        } else {
            _currentViewMonth.value += 1
        }
    }

    fun setViewYearMonth(year: Int, month: Int) {
        if (_currentViewYear.value != year || _currentViewMonth.value != month) {
            _currentViewYear.value = year
            _currentViewMonth.value = month
        }
    }

    fun previousDay() {
        val cur = _selectedDate.value
        val gDate = PersianCalendarHelper.jalaliToGregorian(cur.year, cur.month, cur.day)
        val cal = Calendar.getInstance().apply {
            set(gDate.year, gDate.month - 1, gDate.day)
            add(Calendar.DAY_OF_MONTH, -1)
        }
        val prevJalali = PersianCalendarHelper.gregorianToJalali(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
        setSelectedDate(prevJalali)
        _currentViewYear.value = prevJalali.year
        _currentViewMonth.value = prevJalali.month
    }

    fun nextDay() {
        val cur = _selectedDate.value
        val gDate = PersianCalendarHelper.jalaliToGregorian(cur.year, cur.month, cur.day)
        val cal = Calendar.getInstance().apply {
            set(gDate.year, gDate.month - 1, gDate.day)
            add(Calendar.DAY_OF_MONTH, 1)
        }
        val nextJalali = PersianCalendarHelper.gregorianToJalali(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
        setSelectedDate(nextJalali)
        _currentViewYear.value = nextJalali.year
        _currentViewMonth.value = nextJalali.month
    }

    fun nextWeek() {
        val cur = _selectedDate.value
        val gDate = PersianCalendarHelper.jalaliToGregorian(cur.year, cur.month, cur.day)
        val cal = Calendar.getInstance().apply {
            set(gDate.year, gDate.month - 1, gDate.day)
            add(Calendar.DAY_OF_MONTH, 7)
        }
        val nextJalali = PersianCalendarHelper.gregorianToJalali(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
        setSelectedDate(nextJalali)
        _currentViewYear.value = nextJalali.year
        _currentViewMonth.value = nextJalali.month
    }

    fun previousWeek() {
        val cur = _selectedDate.value
        val gDate = PersianCalendarHelper.jalaliToGregorian(cur.year, cur.month, cur.day)
        val cal = Calendar.getInstance().apply {
            set(gDate.year, gDate.month - 1, gDate.day)
            add(Calendar.DAY_OF_MONTH, -7)
        }
        val prevJalali = PersianCalendarHelper.gregorianToJalali(
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
        )
        setSelectedDate(prevJalali)
        _currentViewYear.value = prevJalali.year
        _currentViewMonth.value = prevJalali.month
    }



    // Gemini Chatbot State
    private val _selectedRole = MutableStateFlow(ChatRole.GENERAL)
    val selectedRole: StateFlow<ChatRole> = _selectedRole.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(
        listOf(
            ChatMessage(
                sender = ChatSender.GEMINI,
                text = "سلام! من دستیار هوشمند «همگام» هستم. می‌توانید درباره مدیریت تقویم خورشیدی، برنامه‌ریزی وظایف و کارهای روزانه، و ثبت یادداشت‌ها از من سؤال بپرسید. همچنین می‌توانید نقش و مدل هوش مصنوعی را از نوار بالای صفحه تغییر دهید.",
                modelBadge = ChatRole.GENERAL.badge
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isGeneratingResponse = MutableStateFlow(false)
    val isGeneratingResponse: StateFlow<Boolean> = _isGeneratingResponse.asStateFlow()

    private val _selectedAiProvider = MutableStateFlow(ApiKeyManager.getSelectedProvider(application))
    val selectedAiProvider: StateFlow<AiProvider> = _selectedAiProvider.asStateFlow()

    private val _userApiKey = MutableStateFlow(ApiKeyManager.getApiKey(application, _selectedAiProvider.value))
    val userApiKey: StateFlow<String> = _userApiKey.asStateFlow()

    private val _isApiKeyConfigured = MutableStateFlow(ApiKeyManager.isKeyConfigured(application, _selectedAiProvider.value))
    val isApiKeyConfigured: StateFlow<Boolean> = _isApiKeyConfigured.asStateFlow()

    fun selectRole(role: ChatRole) {
        _selectedRole.value = role
        val currentList = _chatMessages.value.toMutableList()
        currentList.add(
            ChatMessage(
                sender = ChatSender.GEMINI,
                text = "نقش هوش مصنوعی به «${role.title}» (${role.badge}) تغییر یافت.\n${role.description}",
                modelBadge = role.badge
            )
        )
        _chatMessages.value = currentList
        logMessage("نقش هوش مصنوعی به ${role.title} تغییر یافت.")
    }

    fun selectAiProvider(provider: AiProvider) {
        _selectedAiProvider.value = provider
        ApiKeyManager.saveSelectedProvider(getApplication(), provider)
        val key = ApiKeyManager.getApiKey(getApplication(), provider)
        _userApiKey.value = key
        _isApiKeyConfigured.value = ApiKeyManager.isKeyConfigured(getApplication(), provider)

        val currentList = _chatMessages.value.toMutableList()
        currentList.add(
            ChatMessage(
                sender = ChatSender.GEMINI,
                text = "سرویس‌دهنده هوش مصنوعی به «${provider.displayName}» تغییر یافت.",
                modelBadge = provider.displayName.substringBefore(' ')
            )
        )
        _chatMessages.value = currentList
        logMessage("سرویس‌دهنده هوش مصنوعی به ${provider.displayName} تغییر یافت.")
    }

    fun updateApiKey(newKey: String, provider: AiProvider = _selectedAiProvider.value) {
        ApiKeyManager.saveApiKey(getApplication(), newKey, provider)
        if (provider == _selectedAiProvider.value) {
            _userApiKey.value = newKey.trim()
            _isApiKeyConfigured.value = ApiKeyManager.isKeyConfigured(getApplication(), provider)
        }
        logMessage("کلید API برای ${provider.displayName} با موفقیت به‌روزرسانی شد.")
    }

    fun updateAiConfiguration(
        provider: AiProvider,
        apiKey: String,
        customBaseUrl: String?,
        customModel: String?
    ) {
        _selectedAiProvider.value = provider
        ApiKeyManager.saveSelectedProvider(getApplication(), provider)
        ApiKeyManager.saveApiKey(getApplication(), apiKey, provider)
        if (!customBaseUrl.isNullOrBlank()) {
            ApiKeyManager.saveBaseUrl(getApplication(), customBaseUrl, provider)
        }
        if (!customModel.isNullOrBlank()) {
            ApiKeyManager.saveModel(getApplication(), customModel, provider)
        }

        _userApiKey.value = apiKey.trim()
        _isApiKeyConfigured.value = ApiKeyManager.isKeyConfigured(getApplication(), provider)

        val currentList = _chatMessages.value.toMutableList()
        currentList.add(
            ChatMessage(
                sender = ChatSender.GEMINI,
                text = "تنظیمات هوش مصنوعی برای «${provider.displayName}» ذخیره و فعال شد.",
                modelBadge = provider.displayName.substringBefore(' ')
            )
        )
        _chatMessages.value = currentList
        logMessage("تنظیمات هوش مصنوعی ${provider.displayName} به‌روزرسانی شد.")
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank() || _isGeneratingResponse.value) return

        val userMsg = ChatMessage(sender = ChatSender.USER, text = trimmed)
        val currentList = _chatMessages.value.toMutableList()
        currentList.add(userMsg)
        _chatMessages.value = currentList

        // 1. Try Offline NLP Engine First
        val nlpResult = com.example.chat.OfflineNLPProcessor.processCommand(trimmed)
        if (nlpResult is com.example.chat.OfflineNLPProcessor.NLPResult.AddNote) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.insertNote(nlpResult.note)
                val updatedList = _chatMessages.value.toMutableList()
                updatedList.add(
                    ChatMessage(
                        sender = ChatSender.GEMINI,
                        text = "یادداشت شما به صورت آفلاین ذخیره شد: ${nlpResult.note.title}",
                        modelBadge = "آفلاین"
                    )
                )
                _chatMessages.value = updatedList
            }
            return
        } else if (nlpResult is com.example.chat.OfflineNLPProcessor.NLPResult.AddTask) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.insertTask(nlpResult.task)
                val updatedList = _chatMessages.value.toMutableList()
                updatedList.add(
                    ChatMessage(
                        sender = ChatSender.GEMINI,
                        text = "وظیفه جدید شما به صورت آفلاین ثبت شد: ${nlpResult.task.title}",
                        modelBadge = "آفلاین"
                    )
                )
                _chatMessages.value = updatedList
            }
            return
        } else if (nlpResult is com.example.chat.OfflineNLPProcessor.NLPResult.AddEvent) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.insertEvent(nlpResult.event)
                EventAlarmScheduler.scheduleEventAlarm(getApplication(), nlpResult.event)
                val updatedList = _chatMessages.value.toMutableList()
                updatedList.add(
                    ChatMessage(
                        sender = ChatSender.GEMINI,
                        text = "رویداد جدید شما به صورت آفلاین برای تاریخ ${nlpResult.event.persianDate} ${if (nlpResult.event.startTime.isNotBlank()) "ساعت " + nlpResult.event.startTime else ""} ثبت شد: ${nlpResult.event.title}",
                        modelBadge = "آفلاین"
                    )
                )
                _chatMessages.value = updatedList
            }
            return
        }

        // 2. Fallback to Online Engine (Multi-Provider Support)
        val currentProvider = _selectedAiProvider.value
        val key = ApiKeyManager.getApiKey(getApplication(), currentProvider)
        if (currentProvider.isGoogleFormat && key.isBlank()) {
            currentList.add(
                ChatMessage(
                    sender = ChatSender.GEMINI,
                    text = "من متوجه این دستور نشدم. لطفاً برای استفاده از هوش مصنوعی آنلاین، کلید اختصاصی Google Gemini را در بخش تنظیمات هوش مصنوعی وارد نمایید.",
                    isError = true
                )
            )
            _chatMessages.value = currentList
            return
        }

        val currentRole = _selectedRole.value
        val effectiveModel = if (currentProvider.isGoogleFormat) {
            currentRole.modelName
        } else {
            ApiKeyManager.getModel(getApplication(), currentProvider)
        }
        val effectiveBaseUrl = ApiKeyManager.getBaseUrl(getApplication(), currentProvider)
        val activeBadge = "${currentProvider.displayName.substringBefore(' ')} • ${currentRole.badge}"

        viewModelScope.launch {
            _isGeneratingResponse.value = true

            // Build dynamic context
            val todayDate = PersianCalendarHelper.getCurrentJalaliDate().formattedPersian
            val tasksStr = activeTasks.value.take(10).joinToString("\n") { "- ${it.title} (انجام شده: ${it.isCompleted})" }
            val notesStr = activeNotes.value.take(10).joinToString("\n") { "- ${it.title}" }

            val dynamicContext = """
                
                اطلاعات سیستم کاربر:
                تاریخ امروز: $todayDate
                وظایف فعال فعلی:
                ${if (tasksStr.isNotBlank()) tasksStr else "هیچ وظیفه‌ای وجود ندارد"}
                
                یادداشت‌های کاربر:
                ${if (notesStr.isNotBlank()) notesStr else "هیچ یادداشتی وجود ندارد"}
                
                دستورالعمل‌های ویژه (بسیار مهم):
                اگر کاربر از شما خواست وظیفه (تسک) جدیدی اضافه کنید، باید دقیقاً و فقط این خروجی JSON را تولید کنید (هیچ متن اضافه‌ای ننویسید):
                {"action": "ADD_TASK", "title": "عنوان وظیفه"}
                
                اگر کاربر خواست یادداشت جدیدی اضافه کنید، دقیقاً این خروجی JSON را تولید کنید:
                {"action": "ADD_NOTE", "title": "عنوان", "content": "محتوای کامل یادداشت"}
            """.trimIndent()

            val fullSystemInstruction = currentRole.systemInstruction + "\n" + dynamicContext

            val result = GeminiChatService.sendMessage(
                provider = currentProvider,
                apiKey = key,
                history = currentList,
                userMessage = trimmed,
                baseUrl = effectiveBaseUrl,
                modelName = effectiveModel,
                systemInstruction = fullSystemInstruction
            )
            _isGeneratingResponse.value = false

            val updated = _chatMessages.value.toMutableList()
            result.onSuccess { reply ->
                try {
                    val cleanReply = reply.trim().removePrefix("```json").removeSuffix("```").trim()
                    if (cleanReply.startsWith("{") && cleanReply.contains("\"action\"")) {
                        val obj = org.json.JSONObject(cleanReply)
                        val action = obj.optString("action")
                        if (action == "ADD_TASK") {
                            val title = obj.optString("title", "بدون عنوان")
                            val task = TaskEntity(
                                id = UUID.randomUUID().toString(),
                                title = title,
                                persianDueDate = PersianCalendarHelper.getCurrentJalaliDate().formatted,
                                priority = "متوسط",
                                category = "هوش مصنوعی"
                            )
                            repository.insertTask(task)
                            updated.add(ChatMessage(sender = ChatSender.GEMINI, text = "وظیفه جدید با موفقیت اضافه شد: $title", modelBadge = activeBadge))
                            _chatMessages.value = updated
                            return@launch
                        } else if (action == "ADD_NOTE") {
                            val title = obj.optString("title", "بدون عنوان")
                            val content = obj.optString("content", "")
                            val note = NoteEntity(
                                id = UUID.randomUUID().toString(),
                                title = title,
                                content = content,
                                persianDate = PersianCalendarHelper.getCurrentJalaliDate().formattedPersian,
                                colorHex = "#FEF3C7"
                            )
                            repository.insertNote(note)
                            updated.add(ChatMessage(sender = ChatSender.GEMINI, text = "یادداشت جدید با موفقیت ثبت شد: $title", modelBadge = activeBadge))
                            _chatMessages.value = updated
                            return@launch
                        }
                    }
                } catch (e: Exception) {
                    // Not JSON, continue to normal text response
                }

                updated.add(
                    ChatMessage(
                        sender = ChatSender.GEMINI,
                        text = reply,
                        modelBadge = activeBadge
                    )
                )
            }.onFailure { err ->
                updated.add(
                    ChatMessage(
                        sender = ChatSender.GEMINI,
                        text = err.message ?: "خطا در برقراری ارتباط با مدل هوش مصنوعی",
                        isError = true,
                        modelBadge = activeBadge
                    )
                )
            }
            _chatMessages.value = updated
        }
    }

    fun clearChatHistory() {
        val currentRole = _selectedRole.value
        _chatMessages.value = listOf(
            ChatMessage(
                sender = ChatSender.GEMINI,
                text = "تاریخچه گفتگو پاک‌سازی شد. چطور می‌توانم به عنوان «${currentRole.title}» به شما کمک کنم؟",
                modelBadge = currentRole.badge
            )
        )
    }

    private var httpServer: LocalHttpSyncServer? = null

    init {
        checkAndSeedInitialData()
        refreshNetworkInfo()
        initServer()
        checkForAppUpdate(isManual = false)
        startPrayerCountdownTicker()
        refreshGoogleCalendars()
        checkMementoMonthAndYearStatus()
    }

    private fun startPrayerCountdownTicker() {
        viewModelScope.launch(Dispatchers.Default) {
            var lastRecordedDay = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
            var lastRecordedMinute = -1
            while (isActive) {
                val now = Calendar.getInstance()
                val currentDay = now.get(Calendar.DAY_OF_YEAR)
                val currentMinute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
                if (currentDay != lastRecordedDay) {
                    lastRecordedDay = currentDay
                    _prayerTimes.value = calculateCurrentPrayerTimes()
                    checkMementoMonthAndYearStatus()
                }
                if (currentMinute != lastRecordedMinute || currentDay != lastRecordedDay) {
                    lastRecordedMinute = currentMinute
                    _nextPrayerInfo.value = calculateNextPrayerInfo()
                }
                // حداکثر ۱۵ ثانیه صبر می‌کنیم تا پس از خروج از حالت خواب گوشی، شمارنده سریع هماهنگ شود
                val millisToNextMinute = 60_000L - (System.currentTimeMillis() % 60_000L)
                delay(minOf(15_000L, maxOf(1_000L, millisToNextMinute)))
            }
        }
    }

    fun logMessage(msg: String, source: String = "سیستم") {
        val current = _activityLogList.value.toMutableList()
        val timestamp = PersianCalendarHelper.toPersianDigits(
            java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())
        )
        current.add(0, "[$timestamp] $msg")
        if (current.size > 50) current.removeAt(current.size - 1)
        _activityLogList.value = current
        com.example.data.AppLogger.log(getApplication(), source, msg)
    }

    private fun initServer() {
        httpServer = LocalHttpSyncServer(
            repository = repository,
            port = _serverPort.value,
            onLog = { msg -> logMessage(msg) }
        )
        // سرور به صورت پیش‌فرض خاموش است و فقط با درخواست و روشن کردن سوییچ توسط کاربر فعال می‌شود
    }

    fun refreshNetworkInfo() {
        _serverIp.value = NetworkUtils.getLocalIpAddress()
    }

    fun startServer() {
        val ip = NetworkUtils.getLocalIpAddress()
        _serverIp.value = ip
        httpServer?.start { success, err ->
            _isServerRunning.value = success
            if (success) {
                val token = httpServer?.authToken.orEmpty()
                _serverToken.value = token
                logMessage("سرور روی http://$ip:${_serverPort.value}/?token=$token آماده اتصال است")
            } else {
                logMessage("خطا در راه‌اندازی سرور: $err")
            }
        }
    }

    fun stopServer() {
        if (_isServerRunning.value) {
            httpServer?.stop()
            _isServerRunning.value = false
        }
    }

    fun toggleGoogleCalendar(enabled: Boolean) {
        _isGoogleCalendarEnabled.value = enabled
        if (enabled) {
            refreshGoogleCalendars()
            logMessage("همگام‌سازی تقویم گوگل فعال شد")
        } else {
            logMessage("همگام‌سازی تقویم گوگل غیرفعال شد")
        }
    }

    fun refreshGoogleCalendars() {
        val list = googleCalSyncManager.getAvailableCalendars()
        _googleCalendars.value = list
        googleCalSyncManager.ensureCalendarSelected()
        _selectedGoogleCalId.value = googleCalSyncManager.getSelectedCalendarId()
        _selectedGoogleCalName.value = googleCalSyncManager.getSelectedCalendarName()
    }

    fun selectGoogleCalendar(calId: Long, calName: String) {
        googleCalSyncManager.selectCalendar(calId, calName)
        _selectedGoogleCalId.value = calId
        _selectedGoogleCalName.value = calName
        logMessage("تقویم «$calName» برای همگام‌سازی انتخاب شد")
    }

    fun syncPushToGoogle() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val events = repository.allActiveEvents.first()
                val tasks = repository.allActiveTasks.first()
                val notes = repository.allActiveNotes.first()
                val result = googleCalSyncManager.syncAll(events, tasks, notes)
                logMessage(result.message)
                repository.recordLog("تقویم گوگل", result.message, result.eventsAdded + result.tasksAdded + result.notesAdded, result.errors == 0)
            } catch (e: Exception) {
                logMessage("خطا در همگام‌سازی: ${e.message}")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncPullFromGoogle() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val imported = googleCalSyncManager.importEventsFromGoogle()
                if (imported.isEmpty()) {
                    val msg = "هیچ رویدادی در تقویم گوگل یافت نشد یا مجوز دسترسی به تقویم داده نشده است."
                    logMessage(msg)
                    repository.recordLog("تقویم گوگل", msg, 0, true)
                    return@launch
                }

                var added = 0
                val existing = repository.allActiveEvents.first().toMutableList()
                for (event in imported) {
                    val alreadyExists = existing.any {
                        it.title.trim().equals(event.title.trim(), ignoreCase = true) &&
                        (it.persianDate == event.persianDate || it.gregorianDate == event.gregorianDate)
                    }
                    if (!alreadyExists) {
                        repository.insertEvent(event)
                        EventAlarmScheduler.scheduleEventAlarm(getApplication(), event)
                        existing.add(event)
                        added++
                    }
                }

                val msg = if (added > 0) {
                    "✓ $added رویداد جدید از تقویم گوگل دریافت و اضافه شد (${imported.size} رویداد بررسی شد)"
                } else {
                    "تمامی ${imported.size} رویداد تقویم گوگل از قبل در برنامه وجود دارند."
                }
                logMessage(msg)
                repository.recordLog("تقویم گوگل", msg, added, true)
            } catch (e: Exception) {
                logMessage("خطا در دریافت از تقویم گوگل: ${e.message}")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun syncSingleNoteToGoogleCalendar(note: NoteEntity, onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        viewModelScope.launch {
            try {
                val result = googleCalSyncManager.syncNotesToGoogle(listOf(note))
                val success = result.notesAdded > 0
                val msg = if (success) {
                    "یادداشت «${note.title}» با تقویم گوگل همگام شد ✓"
                } else if (result.errors > 0) {
                    if (result.message.isNotBlank()) result.message else "خطا در همگام‌سازی یادداشت با تقویم گوگل"
                } else {
                    "این یادداشت قبلاً با تقویم گوگل همگام شده است."
                }
                logMessage(msg)
                repository.recordLog("تقویم گوگل", msg, result.notesAdded, success)
                onComplete(success, msg)
            } catch (e: Exception) {
                val err = "خطا در همگام‌سازی یادداشت با تقویم گوگل: ${e.message}"
                logMessage(err)
                onComplete(false, err)
            }
        }
    }

    fun syncAllNotesToGoogleCalendar(onComplete: (Boolean, String) -> Unit = { _, _ -> }) {
        if (_isSyncing.value) {
            onComplete(false, "همگام‌سازی دیگری در حال انجام است...")
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val notes = repository.allActiveNotes.first()
                val result = googleCalSyncManager.syncNotesToGoogle(notes)
                logMessage(result.message)
                val success = result.notesAdded > 0 || (result.errors == 0 && result.message.contains("✓"))
                repository.recordLog("تقویم گوگل", result.message, result.notesAdded, success)
                onComplete(success, result.message)
            } catch (e: Exception) {
                val err = "خطا در همگام‌سازی یادداشت‌ها با تقویم گوگل: ${e.message}"
                logMessage(err)
                onComplete(false, err)
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // Event Actions
    fun addEvent(
        title: String,
        description: String,
        persianDate: String,
        time: String,
        category: String,
        colorHex: String,
        isWeeklyRecurring: Boolean = false,
        recurrenceConfig: EventRecurrenceConfig? = null
    ) {
        val normalizedDate = PersianCalendarHelper.normalizePersianDate(persianDate)
        val gDate = parsePersianToGregorian(normalizedDate)

        val effectiveConfig = recurrenceConfig ?: if (isWeeklyRecurring) {
            EventRecurrenceConfig(
                frequency = RecurrenceFrequency.WEEKLY,
                endType = RecurrenceEndType.AFTER_COUNT,
                count = 52
            )
        } else {
            EventRecurrenceConfig(frequency = RecurrenceFrequency.NONE)
        }

        if (effectiveConfig.frequency == RecurrenceFrequency.NONE) {
            val event = EventEntity(
                title = title,
                description = description,
                persianDate = normalizedDate,
                gregorianDate = gDate?.formatted ?: "",
                startTime = time,
                endTime = "",
                category = category,
                colorHex = colorHex,
                recurrenceId = null,
                recurrenceRule = "NONE"
            )
            viewModelScope.launch {
                repository.insertEvent(event)
                EventAlarmScheduler.scheduleEventAlarm(getApplication(), event)
                logMessage("رویداد جدید افزوده و زنگ یادآور تنظیم شد: $title")
            }
        } else {
            val baseEvent = EventEntity(
                title = title,
                description = description,
                persianDate = normalizedDate,
                gregorianDate = gDate?.formatted ?: "",
                startTime = time,
                endTime = "",
                category = category,
                colorHex = colorHex,
                recurrenceId = java.util.UUID.randomUUID().toString(),
                recurrenceRule = effectiveConfig.frequency.name
            )

            val eventsList = EventRecurrenceHelper.generateRecurringEvents(baseEvent, effectiveConfig)

            viewModelScope.launch {
                repository.insertEvents(eventsList)
                // Every occurrence row needs its own alarm; scheduling only the
                // first row leaves all later occurrences silent.
                eventsList.forEach {
                    EventAlarmScheduler.scheduleEventAlarm(getApplication(), it)
                }
                logMessage("رویداد تکرارشونده (${effectiveConfig.getSummaryText(true)}) با موفقیت ثبت شد (${eventsList.size} نوبت): $title")
            }
        }
    }

    fun updateEvent(event: EventEntity) {
        viewModelScope.launch {
            repository.updateEvent(event)
            EventAlarmScheduler.scheduleEventAlarm(getApplication(), event)
        }
    }

    fun deleteEvent(id: String) {
        viewModelScope.launch {
            EventAlarmScheduler.cancelEventAlarm(getApplication(), id)
            repository.deleteEvent(id)
            logMessage("رویداد حذف شد")
        }
    }

    fun deleteRecurringEventsFromDate(recurrenceId: String, fromPersianDate: String) {
        viewModelScope.launch {
            // Cancel the alarms of the affected rows first, or they ring as ghosts.
            repository.getEventsByRecurrenceIdFromDate(recurrenceId, fromPersianDate).forEach {
                EventAlarmScheduler.cancelEventAlarm(getApplication(), it.id)
            }
            repository.deleteRecurringEventsFromDate(recurrenceId, fromPersianDate)
            logMessage("رویدادهای تکرارشونده از تاریخ $fromPersianDate به بعد حذف شدند")
        }
    }

    fun deleteAllRecurringEvents(recurrenceId: String) {
        viewModelScope.launch {
            repository.getEventsByRecurrenceId(recurrenceId).forEach {
                EventAlarmScheduler.cancelEventAlarm(getApplication(), it.id)
            }
            repository.deleteAllRecurringEvents(recurrenceId)
            logMessage("تمام تکرارهای این رویداد حذف شدند")
        }
    }

    fun updateRecurringEventsFromDate(
        recurrenceId: String,
        fromPersianDate: String,
        title: String,
        description: String,
        startTime: String,
        endTime: String,
        category: String,
        colorHex: String
    ) {
        viewModelScope.launch {
            // Reschedule: cancel the old alarms, update, then arm the new ones.
            repository.getEventsByRecurrenceIdFromDate(recurrenceId, fromPersianDate).forEach {
                EventAlarmScheduler.cancelEventAlarm(getApplication(), it.id)
            }
            repository.updateRecurringEventsFromDate(
                recurrenceId = recurrenceId,
                fromPersianDate = fromPersianDate,
                title = title,
                description = description,
                startTime = startTime,
                endTime = endTime,
                category = category,
                colorHex = colorHex
            )
            repository.getEventsByRecurrenceIdFromDate(recurrenceId, fromPersianDate).forEach {
                EventAlarmScheduler.scheduleEventAlarm(getApplication(), it)
            }
            logMessage("رویدادهای تکرارشونده از تاریخ $fromPersianDate به بعد به‌روزرسانی شدند")
        }
    }

    fun updateAllRecurringEvents(
        recurrenceId: String,
        title: String,
        description: String,
        startTime: String,
        endTime: String,
        category: String,
        colorHex: String
    ) {
        viewModelScope.launch {
            repository.getEventsByRecurrenceId(recurrenceId).forEach {
                EventAlarmScheduler.cancelEventAlarm(getApplication(), it.id)
            }
            repository.updateAllRecurringEvents(
                recurrenceId = recurrenceId,
                title = title,
                description = description,
                startTime = startTime,
                endTime = endTime,
                category = category,
                colorHex = colorHex
            )
            repository.getEventsByRecurrenceId(recurrenceId).forEach {
                EventAlarmScheduler.scheduleEventAlarm(getApplication(), it)
            }
            logMessage("تمام تکرارهای این رویداد به‌روزرسانی شدند")
        }
    }

    // Task Actions
    fun addTask(title: String, dueDate: String, priority: String, category: String) {
        val normalizedDue = if (dueDate.isNotBlank()) PersianCalendarHelper.normalizePersianDate(dueDate) else ""
        val gDate = if (normalizedDue.isNotEmpty()) parsePersianToGregorian(normalizedDue) else null
        val task = TaskEntity(
            title = title,
            isCompleted = false,
            persianDueDate = normalizedDue,
            gregorianDueDate = gDate?.formatted ?: "",
            priority = priority,
            category = category
        )
        viewModelScope.launch {
            repository.insertTask(task)
            logMessage("وظیفه جدید ثبت شد: $title")
        }
    }

    fun toggleTask(id: String, isCompleted: Boolean) {
        viewModelScope.launch {
            repository.toggleTask(id, isCompleted)
        }
    }

    fun updateTask(task: TaskEntity) {
        val normalizedDue = if (task.persianDueDate.isNotBlank()) PersianCalendarHelper.normalizePersianDate(task.persianDueDate) else ""
        val gDate = if (normalizedDue.isNotEmpty()) parsePersianToGregorian(normalizedDue) else null
        val updated = task.copy(
            persianDueDate = normalizedDue,
            gregorianDueDate = gDate?.formatted ?: task.gregorianDueDate,
            updatedAt = System.currentTimeMillis()
        )
        viewModelScope.launch {
            repository.updateTask(updated)
            logMessage("وظیفه ویرایش شد: ${task.title}")
        }
    }

    fun deleteTask(id: String) {
        viewModelScope.launch {
            repository.deleteTask(id)
        }
    }

    // Note Actions
    data class SharedNoteSeed(
        val title: String = "",
        val content: String = "",
        val imagePath: String? = null
    )

    private val _sharedNoteSeed = MutableStateFlow<SharedNoteSeed?>(null)
    val sharedNoteSeed: StateFlow<SharedNoteSeed?> = _sharedNoteSeed

    fun onSharedContentReceived(seed: SharedNoteSeed) {
        _sharedNoteSeed.value = seed
    }

    fun consumeSharedNoteSeed() {
        _sharedNoteSeed.value = null
    }

    fun addNote(
        title: String,
        content: String,
        colorHex: String,
        isPinned: Boolean = false,
        drawingPath: String? = null,
        tag: String = "",
        imagePath: String? = null,
        checklistJson: String = "",
        audioPath: String? = null,
        reminderAt: Long = 0,
        blocksJson: String = ""
    ) {
        val note = NoteEntity(
            title = title.ifBlank { if (drawingPath != null) "طرح وایت‌برد" else "یادداشت جدید" },
            content = content,
            persianDate = PersianCalendarHelper.getCurrentJalaliDate().formattedPersian,
            colorHex = colorHex,
            isPinned = isPinned,
            drawingPath = drawingPath,
            tag = tag,
            imagePath = imagePath,
            audioPath = audioPath,
            checklistJson = checklistJson,
            reminderAt = reminderAt,
            blocksJson = blocksJson
        )
        viewModelScope.launch {
            repository.insertNote(note)
            if (reminderAt > System.currentTimeMillis()) {
                com.example.alarm.NoteReminderScheduler.scheduleNoteReminder(getApplication(), note)
            }
            logMessage("یادداشت ذخیره شد: ${note.title}")
        }
    }

    fun updateNote(note: NoteEntity) {
        viewModelScope.launch {
            repository.updateNote(note)
            val app = getApplication<Application>()
            if (note.reminderAt > System.currentTimeMillis() && !note.isDeleted && !note.isArchived) {
                com.example.alarm.NoteReminderScheduler.scheduleNoteReminder(app, note)
            } else {
                com.example.alarm.NoteReminderScheduler.cancelNoteReminder(app, note.id)
            }
        }
    }

    fun duplicateNote(note: NoteEntity) {
        viewModelScope.launch {
            fun copyAttachmentFile(srcPath: String?, newPrefix: String, ext: String): String? {
                if (srcPath.isNullOrBlank()) return srcPath
                return try {
                    val srcFile = File(srcPath)
                    if (!srcFile.exists()) return srcPath
                    val parent = srcFile.parentFile ?: return srcPath
                    val dstFile = File(parent, newPrefix + java.util.UUID.randomUUID().toString() + ext)
                    srcFile.copyTo(dstFile, overwrite = true)
                    dstFile.absolutePath
                } catch (_: Exception) {
                    srcPath
                }
            }
            var newDrawingPath = note.drawingPath
            val srcPath = note.drawingPath
            if (!srcPath.isNullOrBlank()) {
                try {
                    val srcFile = File(srcPath)
                    if (srcFile.exists()) {
                        val newName = "drawing_" + java.util.UUID.randomUUID().toString() + ".png"
                        val dstFile = File(srcFile.parentFile, newName)
                        srcFile.copyTo(dstFile, overwrite = true)
                        val srcJson = File(srcPath.replace(".png", ".json"))
                        if (srcJson.exists()) {
                            srcJson.copyTo(File(dstFile.absolutePath.replace(".png", ".json")), overwrite = true)
                        }
                        newDrawingPath = dstFile.absolutePath
                    }
                } catch (_: Exception) {
                    newDrawingPath = srcPath
                }
            }
            // بلوک‌های درون‌خطی: فایل هر عکس/نقاشی جدا کپی و نشانی‌ها در blocksJson بازنویسی می‌شوند
            var newBlocksJson = ""
            var blockDrawingPath: String? = null
            var blockImagePath: String? = null
            var blockAudioPath: String? = null
            if (note.blocksJson.isNotBlank()) {
                val copiedBlocks = com.example.data.parseNoteBlocksData(note.blocksJson).map { block ->
                    when (block.kind) {
                        "i" -> block.copy(path = copyAttachmentFile(block.path, "img_", ".jpg"))
                        "a" -> block.copy(path = copyAttachmentFile(block.path, "voice_", ".m4a"))
                        "d" -> {
                            val sp = block.path
                            if (sp.isNullOrBlank()) {
                                block
                            } else {
                                try {
                                    val srcFile = File(sp)
                                    if (!srcFile.exists()) {
                                        block
                                    } else {
                                        val dstFile = File(srcFile.parentFile, "drawing_" + java.util.UUID.randomUUID().toString() + ".png")
                                        srcFile.copyTo(dstFile, overwrite = true)
                                        val srcJson = File(sp.replace(".png", ".json"))
                                        if (srcJson.exists()) {
                                            srcJson.copyTo(File(dstFile.absolutePath.replace(".png", ".json")), overwrite = true)
                                        }
                                        block.copy(path = dstFile.absolutePath)
                                    }
                                } catch (_: Exception) {
                                    block
                                }
                            }
                        }
                        else -> block
                    }
                }
                newBlocksJson = com.example.data.noteBlocksDataToJson(copiedBlocks)
                blockDrawingPath = copiedBlocks.firstOrNull { it.kind == "d" && !it.path.isNullOrBlank() }?.path
                blockImagePath = copiedBlocks.firstOrNull { it.kind == "i" && !it.path.isNullOrBlank() }?.path
                blockAudioPath = copiedBlocks.firstOrNull { it.kind == "a" && !it.path.isNullOrBlank() }?.path
            }
            repository.insertNote(
                note.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    drawingPath = blockDrawingPath ?: newDrawingPath,
                    imagePath = blockImagePath ?: copyAttachmentFile(note.imagePath, "img_", ".jpg"),
                    audioPath = blockAudioPath ?: copyAttachmentFile(note.audioPath, "voice_", ".m4a"),
                    blocksJson = newBlocksJson,
                    reminderAt = 0,
                    isArchived = false,
                    isDeleted = false,
                    deletedAt = 0,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    // حذف معمولی: یادداشت به سطل زباله می‌رود و فایل‌هایش نگه داشته می‌شوند تا بشود برگرداند
    fun deleteNote(id: String) {
        viewModelScope.launch {
            com.example.alarm.NoteReminderScheduler.cancelNoteReminder(getApplication(), id)
            repository.deleteNote(id)
        }
    }

    fun restoreNote(id: String) {
        viewModelScope.launch {
            repository.restoreNote(id)
        }
    }

    fun archiveNote(id: String, archived: Boolean) {
        viewModelScope.launch {
            if (archived) {
                com.example.alarm.NoteReminderScheduler.cancelNoteReminder(getApplication(), id)
            }
            repository.setNoteArchived(id, archived)
        }
    }

    // حذف دائمی از سطل زباله: ردیف و همه فایل‌های پیوست پاک می‌شوند
    fun hardDeleteNote(note: NoteEntity) {
        viewModelScope.launch {
            com.example.alarm.NoteReminderScheduler.cancelNoteReminder(getApplication(), note.id)
            val blockMedia = com.example.data.extractNoteBlockMedia(note.blocksJson)
            val drawingPaths = mutableSetOf<String>()
            if (!note.drawingPath.isNullOrBlank()) drawingPaths.add(note.drawingPath)
            blockMedia.filter { it.kind == "d" }.forEach { if (!it.path.isNullOrBlank()) drawingPaths.add(it.path) }
            val allPaths = mutableListOf<String>()
            listOf(note.drawingPath, note.imagePath, note.audioPath).forEach { if (!it.isNullOrBlank()) allPaths.add(it) }
            blockMedia.forEach { if (!it.path.isNullOrBlank()) allPaths.add(it.path) }
            allPaths.distinct().forEach { path ->
                try {
                    val file = File(path)
                    if (file.exists()) file.delete()
                    if (path in drawingPaths) {
                        val jsonFile = File(path.replace(".png", ".json"))
                        if (jsonFile.exists()) jsonFile.delete()
                    }
                } catch (_: Exception) {}
            }
            repository.hardDeleteNote(note.id)
        }
    }

    // پاک‌سازی خودکار سطل زباله: هرچه بیش از ۳۰ روز مانده، دائمی پاک می‌شود
    fun purgeOldTrashedNotes() {
        viewModelScope.launch {
            val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            repository.purgeOldTrashedNotes(cutoff)
        }
    }

    // Backup & Restore
    /** Everything a backup contains, before a container format is chosen. */
    private class BackupParts(
        val base: SyncData,
        val media: List<com.example.data.BackupArchive.MediaItem>
    )

    /**
     * Collects the backup content once: the sync data (occasions, preferences and
     * memento filled in, media maps left empty) plus the media FILES belonging to
     * it. No media bytes are read here; each container builder embeds them its own
     * way (base64 maps for the legacy JSON, raw entries for the ZIP archive).
     */
    private suspend fun buildBackupParts(): BackupParts {
        val app = getApplication<Application>()
        val baseSyncData = repository.getFullSyncData("Android-Backup")

        val media = mutableListOf<com.example.data.BackupArchive.MediaItem>()

        // 1. Whiteboard drawings of notes (+ فایل خط‌های نقاشی کنارش تا بعد از ریکاوری قابل ویرایش بماند)
        for (note in baseSyncData.notes) {
            if (!note.drawingPath.isNullOrBlank()) {
                try {
                    val file = File(note.drawingPath)
                    if (file.exists() && file.isFile) {
                        val jsonFile = File(note.drawingPath.replace(".png", ".json"))
                        media += com.example.data.BackupArchive.MediaItem(
                            noteId = note.id,
                            kind = com.example.data.BackupArchive.KIND_DRAWING,
                            blockKey = null,
                            file = file,
                            sidecarFile = if (jsonFile.exists() && jsonFile.isFile) jsonFile else null
                        )
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // 1b. Image & audio attachments of rich-content notes
        for (note in baseSyncData.notes) {
            if (!note.imagePath.isNullOrBlank()) {
                try {
                    val file = File(note.imagePath)
                    if (file.exists() && file.isFile) {
                        media += com.example.data.BackupArchive.MediaItem(note.id, com.example.data.BackupArchive.KIND_IMAGE, null, file)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            if (!note.audioPath.isNullOrBlank()) {
                try {
                    val file = File(note.audioPath)
                    if (file.exists() && file.isFile) {
                        media += com.example.data.BackupArchive.MediaItem(note.id, com.example.data.BackupArchive.KIND_AUDIO, null, file)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        // 1c. Inline block media (photos/drawings/voice inside the note text flow)
        for (note in baseSyncData.notes) {
            for (blockMedia in com.example.data.extractNoteBlockMedia(note.blocksJson)) {
                val mediaPath = blockMedia.path ?: continue
                try {
                    val file = File(mediaPath)
                    if (file.exists() && file.isFile) {
                        val kind = when (blockMedia.kind) {
                            "i" -> com.example.data.BackupArchive.KIND_BLOCK_IMAGE
                            "a" -> com.example.data.BackupArchive.KIND_BLOCK_AUDIO
                            else -> com.example.data.BackupArchive.KIND_BLOCK_DRAWING
                        }
                        val sidecarFile = if (blockMedia.kind == "d") {
                            val jsonFile = File(mediaPath.replace(".png", ".json"))
                            if (jsonFile.exists() && jsonFile.isFile) jsonFile else null
                        } else null
                        media += com.example.data.BackupArchive.MediaItem(note.id, kind, mediaPath, file, sidecarFile)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }


        // 2. Custom Occasions
        val (occData, occHiddenData) = PersianOccasionsHelper.exportCustomOccasionsRaw(app)

        // 3. App preferences (hamgam_app_preferences, hamgam_prayer_prefs, hijri_offset_prefs)
        // hamgam_gemini_prefs is intentionally excluded for security
        fun getPrefsMap(prefsName: String): Map<String, Any?> {
            val p = app.getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
            return p.all
        }

        val appPrefsMap = getPrefsMap("hamgam_app_preferences")
        val prayerPrefsMap = getPrefsMap("hamgam_prayer_prefs")
        val hijriOffsetPrefsMap = getPrefsMap("hijri_offset_prefs")

        val base = baseSyncData.copy(
            mementoMoriJson = mementoManager.exportToJson(),
            customOccasionsData = occData,
            customOccasionsHiddenData = occHiddenData,
            appPreferences = if (appPrefsMap.isNotEmpty()) appPrefsMap else null,
            prayerPreferences = if (prayerPrefsMap.isNotEmpty()) prayerPrefsMap else null,
            hijriOffsetPreferences = if (hijriOffsetPrefsMap.isNotEmpty()) hijriOffsetPrefsMap else null
        )
        return BackupParts(base, media)
    }

    /**
     * Legacy single-JSON backup text. The media mapping is shared with the archive
     * format through [com.example.data.BackupArchive.toSyncData], so both containers
     * always carry identical content.
     */
    private suspend fun buildBackupJson(): String {
        val parts = buildBackupParts()
        val resolved = parts.media.mapNotNull { item ->
            try {
                com.example.data.BackupArchive.ResolvedMedia(
                    noteId = item.noteId,
                    kind = item.kind,
                    blockKey = item.blockKey,
                    bytes = item.file.readBytes(),
                    sidecarText = item.sidecarFile?.readText()
                )
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
        val archiveData = com.example.data.BackupArchive.ArchiveData(parts.base.toJsonString(), resolved)
        val syncData = com.example.data.BackupArchive.toSyncData(archiveData) {
            android.util.Base64.encodeToString(it, android.util.Base64.NO_WRAP)
        }
        val json = syncData.toJsonString()
        logMessage("پشتیبان کامل JSON با موفقیت تولید شد")
        return json
    }


    /** Live progress of a backup export/restore, observed by the backup screens. */
    sealed interface BackupWork {
        data object Idle : BackupWork
        data class Active(val isImport: Boolean, val fraction: Float?) : BackupWork
    }

    private val _backupWork = MutableStateFlow<BackupWork>(BackupWork.Idle)
    val backupWork: StateFlow<BackupWork> = _backupWork.asStateFlow()

    fun exportBackupJson(onResult: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val json = buildBackupJson()
            withContext(Dispatchers.Main) {
                onResult(json)
            }
        }
    }

    /**
     * File-based export: builds the backup and writes it into a cache file in chunks,
     * then delivers only that File. The backup content never enters Compose state and
     * is never rendered as text (rendering it froze the UI on large backups).
     */
    fun exportBackupToFile(onResult: (File?) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupWork.value = BackupWork.Active(isImport = false, fraction = 0f)
            val file = try {
                val parts = buildBackupParts()
                val app = getApplication<Application>()
                val target = File(app.cacheDir, "MyCalendar_SafetyBackup.zip")
                target.outputStream().buffered().use { out ->
                    com.example.data.BackupArchive.write(parts.base.toJsonString(), parts.media, out) { fraction ->
                        _backupWork.value = BackupWork.Active(isImport = false, fraction = fraction)
                    }
                }
                logMessage("پشتیبان کامل (بستهٔ فشرده) با موفقیت تولید شد")
                target
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
            _backupWork.value = BackupWork.Idle
            withContext(Dispatchers.Main) {
                onResult(file)
            }
        }
    }

    private fun restorePreferencesMap(prefsName: String, map: Map<String, Any?>?) {
        if (map.isNullOrEmpty()) return
        val app = getApplication<Application>()
        val p = app.getSharedPreferences(prefsName, android.content.Context.MODE_PRIVATE)
        val editor = p.edit()
        // Keys that must stay Long: org.json returns Integer for small numbers,
        // so a Long such as 0 round-trips as Int and a later getLong() throws
        // ClassCastException ("Integer cannot be cast to Long").
        val longKeys = setOf("fajr_alarm_next_timestamp")
        for ((key, value) in map) {
            if (key in longKeys && value is Number) {
                editor.putLong(key, value.toLong())
                continue
            }
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Double -> editor.putFloat(key, value.toFloat())
                is String -> editor.putString(key, value)
                is Number -> editor.putInt(key, value.toInt())
                null -> editor.remove(key)
            }
        }
        editor.apply()
    }

    private fun moveOrCopyFile(source: File, target: File) {
        target.parentFile?.mkdirs()
        if (target.exists()) target.delete()
        if (!source.renameTo(target)) {
            source.inputStream().buffered().use { input ->
                target.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            source.delete()
        }
    }

    /**
     * Moves streamed backup media from staging directory directly to final app directories
     * without loading media bytes or Base64 strings into RAM.
     */
    private fun attachExtractedMediaToSyncData(
        rawSyncData: SyncData,
        media: List<com.example.data.BackupArchive.ExtractedMedia>
    ): SyncData {
        if (media.isEmpty()) return rawSyncData
        val app = getApplication<Application>()
        val drawingsDir = File(app.filesDir, "drawings").apply { mkdirs() }
        val imagesDir = File(app.filesDir, "notes_images").apply { mkdirs() }
        val audiosDir = File(app.filesDir, "notes_audio").apply { mkdirs() }

        val byNote = media.groupBy { it.noteId }
        val updatedNotes = rawSyncData.notes.map { note ->
            val items = byNote[note.id] ?: return@map note
            var result = note

            val drawingItem = items.firstOrNull { it.kind == com.example.data.BackupArchive.KIND_DRAWING }
            if (drawingItem != null && drawingItem.file.exists()) {
                val existing = note.drawingPath?.let { File(it) }
                val target = if (existing != null && existing.parentFile?.exists() == true) existing else File(drawingsDir, "drawing_${note.id}.png")
                moveOrCopyFile(drawingItem.file, target)
                drawingItem.sidecarFile?.takeIf { it.exists() }?.let { sidecar ->
                    moveOrCopyFile(sidecar, File(target.absolutePath.replace(".png", ".json")))
                }
                result = result.copy(drawingPath = target.absolutePath)
            }

            val imageItem = items.firstOrNull { it.kind == com.example.data.BackupArchive.KIND_IMAGE }
            if (imageItem != null && imageItem.file.exists()) {
                val existing = note.imagePath?.let { File(it) }
                val target = if (existing != null && existing.parentFile?.exists() == true) existing else File(imagesDir, "img_${note.id}.jpg")
                moveOrCopyFile(imageItem.file, target)
                result = result.copy(imagePath = target.absolutePath)
            }

            val audioItem = items.firstOrNull { it.kind == com.example.data.BackupArchive.KIND_AUDIO }
            if (audioItem != null && audioItem.file.exists()) {
                val existing = note.audioPath?.let { File(it) }
                val target = if (existing != null && existing.parentFile?.exists() == true) existing else File(audiosDir, "voice_${note.id}.m4a")
                moveOrCopyFile(audioItem.file, target)
                result = result.copy(audioPath = target.absolutePath)
            }

            if (result.blocksJson.isNotBlank()) {
                val blocks = com.example.data.parseNoteBlocksData(result.blocksJson)
                if (blocks.any { it.kind != "t" }) {
                    val blockLookup = items.filter { !it.blockKey.isNullOrBlank() }.associateBy { it.kind to it.blockKey!! }
                    var changed = false
                    val newBlocks = blocks.mapIndexed { idx, block ->
                        val path = block.path
                        if (block.kind == "t" || block.kind == "c" || path.isNullOrBlank()) return@mapIndexed block
                        val expectedKind = when (block.kind) {
                            "i" -> com.example.data.BackupArchive.KIND_BLOCK_IMAGE
                            "a" -> com.example.data.BackupArchive.KIND_BLOCK_AUDIO
                            else -> com.example.data.BackupArchive.KIND_BLOCK_DRAWING
                        }
                        val blockItem = blockLookup[expectedKind to path] ?: return@mapIndexed block
                        if (!blockItem.file.exists()) return@mapIndexed block
                        val existing = File(path)
                        val target = when {
                            existing.parentFile?.exists() == true -> existing
                            block.kind == "i" -> File(imagesDir, "img_${note.id}_$idx.jpg")
                            block.kind == "a" -> File(audiosDir, "voice_${note.id}_$idx.m4a")
                            else -> File(drawingsDir, "drawing_${note.id}_$idx.png")
                        }
                        moveOrCopyFile(blockItem.file, target)
                        if (block.kind == "d") {
                            blockItem.sidecarFile?.takeIf { it.exists() }?.let { sidecar ->
                                moveOrCopyFile(sidecar, File(target.absolutePath.replace(".png", ".json")))
                            }
                        }
                        changed = true
                        block.copy(path = target.absolutePath)
                    }
                    if (changed) {
                        result = result.copy(
                            blocksJson = com.example.data.noteBlocksDataToJson(newBlocks),
                            imagePath = newBlocks.firstOrNull { it.kind == "i" && !it.path.isNullOrBlank() }?.path ?: result.imagePath,
                            drawingPath = newBlocks.firstOrNull { it.kind == "d" && !it.path.isNullOrBlank() }?.path ?: result.drawingPath,
                            audioPath = newBlocks.firstOrNull { it.kind == "a" && !it.path.isNullOrBlank() }?.path ?: result.audioPath
                        )
                    }
                }
            }
            result
        }
        return rawSyncData.copy(notes = updatedNotes)
    }

    private fun restoreDrawingFiles(syncData: SyncData): List<NoteEntity> {
        val app = getApplication<Application>()
        val drawingsDir = File(app.filesDir, "drawings")
        if (!drawingsDir.exists()) {
            drawingsDir.mkdirs()
        }

        val drawingsMap = syncData.noteDrawingsBase64 ?: return syncData.notes
        return syncData.notes.map { note ->
            val b64 = drawingsMap[note.id]
            if (!b64.isNullOrBlank()) {
                try {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    val existingFile = note.drawingPath?.let { File(it) }
                    val targetFile = if (existingFile != null && existingFile.parentFile?.exists() == true) {
                        existingFile
                    } else {
                        File(drawingsDir, "drawing_${note.id}.png")
                    }
                    targetFile.writeBytes(bytes)
                    // فایل خط‌های نقاشی هم کنارش برمی‌گردد تا طرح دوباره قابل ویرایش باشد
                    val sidecarText = syncData.noteDrawingSidecars?.get(note.id)
                    if (!sidecarText.isNullOrBlank()) {
                        try {
                            File(targetFile.absolutePath.replace(".png", ".json")).writeText(sidecarText)
                        } catch (_: Exception) {
                        }
                    }
                    note.copy(drawingPath = targetFile.absolutePath)
                } catch (e: Exception) {
                    e.printStackTrace()
                    note
                }
            } else {
                note
            }
        }
    }

    private fun restoreAttachmentFiles(syncData: SyncData): List<NoteEntity> {
        val app = getApplication<Application>()
        val imagesMap = syncData.noteImagesBase64
        val audiosMap = syncData.noteAudiosBase64
        if (imagesMap.isNullOrEmpty() && audiosMap.isNullOrEmpty()) return syncData.notes
        val imagesDir = File(app.filesDir, "notes_images").apply { mkdirs() }
        val audiosDir = File(app.filesDir, "notes_audio").apply { mkdirs() }
        return syncData.notes.map { note ->
            var result = note
            val imgB64 = imagesMap?.get(note.id)
            if (!imgB64.isNullOrBlank()) {
                try {
                    val bytes = android.util.Base64.decode(imgB64, android.util.Base64.DEFAULT)
                    val existingFile = note.imagePath?.let { File(it) }
                    val targetFile = if (existingFile != null && existingFile.parentFile?.exists() == true) {
                        existingFile
                    } else {
                        File(imagesDir, "img_${note.id}.jpg")
                    }
                    targetFile.writeBytes(bytes)
                    result = result.copy(imagePath = targetFile.absolutePath)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            val audB64 = audiosMap?.get(note.id)
            if (!audB64.isNullOrBlank()) {
                try {
                    val bytes = android.util.Base64.decode(audB64, android.util.Base64.DEFAULT)
                    val existingFile = note.audioPath?.let { File(it) }
                    val targetFile = if (existingFile != null && existingFile.parentFile?.exists() == true) {
                        existingFile
                    } else {
                        File(audiosDir, "voice_${note.id}.m4a")
                    }
                    targetFile.writeBytes(bytes)
                    result = result.copy(audioPath = targetFile.absolutePath)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            result
        }
    }

    // بازگردانی فایل‌های رسانه‌ای بلوک‌های درون‌خطی (عکس/نقاشی وسط متن) از نسخه پشتیبان
    private fun restoreBlockFiles(syncData: SyncData): List<NoteEntity> {
        val imgMaps = syncData.noteBlockImagesBase64
        val drawMaps = syncData.noteBlockDrawingsBase64
        val audioMaps = syncData.noteBlockAudiosBase64
        if (imgMaps.isNullOrEmpty() && drawMaps.isNullOrEmpty() && audioMaps.isNullOrEmpty()) return syncData.notes
        val app = getApplication<Application>()
        val imagesDir = File(app.filesDir, "notes_images").apply { mkdirs() }
        val drawingsDir = File(app.filesDir, "drawings").apply { mkdirs() }
        val audiosDir = File(app.filesDir, "notes_audio").apply { mkdirs() }
        return syncData.notes.map { note ->
            if (note.blocksJson.isBlank()) return@map note
            val blocks = com.example.data.parseNoteBlocksData(note.blocksJson)
            if (blocks.none { it.kind != "t" }) return@map note
            var changed = false
            val newBlocks = blocks.mapIndexed { idx, block ->
                val path = block.path
                if (block.kind == "t" || block.kind == "c" || path.isNullOrBlank()) return@mapIndexed block
                val b64 = when (block.kind) {
                    "i" -> imgMaps?.get(note.id)?.get(path)
                    "a" -> audioMaps?.get(note.id)?.get(path)
                    else -> drawMaps?.get(note.id)?.get(path)
                } ?: return@mapIndexed block
                try {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    val existingFile = File(path)
                    val targetFile = if (existingFile.parentFile?.exists() == true) {
                        existingFile
                    } else if (block.kind == "i") {
                        File(imagesDir, "img_${note.id}_$idx.jpg")
                    } else if (block.kind == "a") {
                        File(audiosDir, "voice_${note.id}_$idx.m4a")
                    } else {
                        File(drawingsDir, "drawing_${note.id}_$idx.png")
                    }
                    targetFile.writeBytes(bytes)
                    if (block.kind == "d") {
                        val sidecarText = syncData.noteBlockDrawingSidecars?.get(note.id)?.get(path)
                        if (!sidecarText.isNullOrBlank()) {
                            try {
                                File(targetFile.absolutePath.replace(".png", ".json")).writeText(sidecarText)
                            } catch (_: Exception) {
                            }
                        }
                    }
                    changed = true
                    block.copy(path = targetFile.absolutePath)
                } catch (e: Exception) {
                    e.printStackTrace()
                    block
                }
            }
            if (!changed) {
                note
            } else {
                note.copy(
                    blocksJson = com.example.data.noteBlocksDataToJson(newBlocks),
                    imagePath = newBlocks.firstOrNull { it.kind == "i" && !it.path.isNullOrBlank() }?.path ?: note.imagePath,
                    drawingPath = newBlocks.firstOrNull { it.kind == "d" && !it.path.isNullOrBlank() }?.path ?: note.drawingPath,
                    audioPath = newBlocks.firstOrNull { it.kind == "a" && !it.path.isNullOrBlank() }?.path ?: note.audioPath
                )
            }
        }
    }

    fun importBackupJson(jsonStr: String, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            _backupWork.value = BackupWork.Active(isImport = true, fraction = null)
            val done: (Boolean, String) -> Unit = { ok, msg ->
                _backupWork.value = BackupWork.Idle
                onComplete(ok, msg)
            }
            val parsed = try {
                SyncData.fromJsonString(jsonStr)
            } catch (e: Exception) {
                logMessage("خطا در پردازش فایل پشتیبان: ${e.localizedMessage}")
                withContext(Dispatchers.Main) {
                    done(false, "فایل پشتیبان نامعتبر است")
                }
                return@launch
            }
            importSyncData(parsed, done)
        }
    }

    /**
     * Imports a backup the user picked as a file: a ZIP archive (current format) or
     * a plain JSON file (backups written by older versions). Both end up in the
     * exact same restore pipeline.
     */
    fun importBackupFile(file: File, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val done: (Boolean, String) -> Unit = { ok, msg ->
                _backupWork.value = BackupWork.Idle
                onComplete(ok, msg)
            }
            try {
                if (com.example.data.BackupArchive.isArchive(file)) {
                    _backupWork.value = BackupWork.Active(isImport = true, fraction = 0f)
                    val app = getApplication<Application>()
                    val stagingDir = File(app.cacheDir, "restore_staging_${System.currentTimeMillis()}")
                    try {
                        val extracted = file.inputStream().use {
                            com.example.data.BackupArchive.extractToDirectory(it, stagingDir, file.length()) { fraction ->
                                _backupWork.value = BackupWork.Active(isImport = true, fraction = fraction)
                            }
                        }
                        _backupWork.value = BackupWork.Active(isImport = true, fraction = null)
                        val baseSyncData = SyncData.fromJsonString(extracted.dataJson)
                        val syncDataWithMedia = attachExtractedMediaToSyncData(baseSyncData, extracted.media)
                        importSyncData(syncDataWithMedia, done)
                    } finally {
                        stagingDir.deleteRecursively()
                    }
                } else {
                    _backupWork.value = BackupWork.Active(isImport = true, fraction = null)
                    val text = file.readText()
                    if (text.isBlank()) {
                        withContext(Dispatchers.Main) {
                            done(false, "فایل انتخاب‌شده خالی است")
                        }
                        return@launch
                    }
                    importSyncData(SyncData.fromJsonString(text), done)
                }
            } catch (e: Exception) {
                logMessage("خطا در پردازش فایل پشتیبان: ${e.localizedMessage}")
                withContext(Dispatchers.Main) {
                    done(false, "فایل پشتیبان نامعتبر است")
                }
            }
        }
    }

    /**
     * Imports a backup from a content Uri (system file picker): copies the stream
     * into a cache file first, then lets [importBackupFile] decide the format.
     */
    fun importBackupUri(context: android.content.Context, uri: android.net.Uri, onComplete: (Boolean, String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val tempFile = try {
                val tmp = File(context.cacheDir, "picked_backup_${System.currentTimeMillis()}")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { output -> input.copyTo(output) }
                }
                if (tmp.exists() && tmp.length() > 0) tmp else null
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
            if (tempFile == null) {
                withContext(Dispatchers.Main) {
                    onComplete(false, "فایل انتخاب‌شده خالی است")
                }
            } else {
                importBackupFile(tempFile, onComplete)
            }
        }
    }

    private suspend fun importSyncData(rawSyncData: SyncData, onComplete: (Boolean, String) -> Unit) {
        val app = getApplication<Application>()
        val warnings = mutableListOf<String>()
        try {

            // 1. Restore drawing files and connect drawingPath
            val updatedNotes = restoreDrawingFiles(rawSyncData)
            val notesWithAttachments = restoreAttachmentFiles(rawSyncData.copy(notes = updatedNotes))
            val notesWithBlocks = restoreBlockFiles(rawSyncData.copy(notes = notesWithAttachments))
            val syncData = rawSyncData.copy(notes = notesWithBlocks)

            // 2. Merge database records
            repository.mergeSyncData(syncData, "پشتیبان دستی JSON")

            // 2b. Re-arm note reminders that came back with the backup
            try {
                for (note in syncData.notes) {
                    if (note.reminderAt > System.currentTimeMillis() && !note.isDeleted && !note.isArchived) {
                        com.example.alarm.NoteReminderScheduler.scheduleNoteReminder(app, note)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // 2c. Restored events have no AlarmManager registrations; re-arm them all.
            // Guarded separately so an alarm problem can never fail the restore itself.
            try {
                EventAlarmScheduler.rearmAll(app, repository.allActiveEvents.first())
            } catch (e: Exception) {
                logMessage("تنظیم دوباره زنگ‌های رویدادها بعد از بازیابی انجام نشد: ${e.message}")
            }

            // 3. Restore Memento Mori (a failure here must not void the merge above)
            try {
                val restoredMemento = mementoManager.importFromJson(syncData.mementoMoriJson)
                if (restoredMemento > 0) {
                    _mementoRevision.value += 1
                    checkMementoMonthAndYearStatus()
                }
            } catch (e: Exception) {
                warnings.add("memento")
                e.printStackTrace()
            }

            // 4. Restore Custom Occasions
            try {
                if (syncData.customOccasionsData != null || syncData.customOccasionsHiddenData != null) {
                    PersianOccasionsHelper.importCustomOccasionsRaw(
                        app,
                        syncData.customOccasionsData,
                        syncData.customOccasionsHiddenData
                    )
                    withContext(Dispatchers.Main) {
                        refreshOccasions()
                    }
                }
            } catch (e: Exception) {
                warnings.add("occasions")
                e.printStackTrace()
            }

            // 5. Restore Preferences + re-init (a prefs failure must never
            // report the whole backup "invalid" once the data is merged)
            try {
                restorePreferencesMap("hamgam_app_preferences", syncData.appPreferences)
                restorePreferencesMap("hamgam_prayer_prefs", syncData.prayerPreferences)
                restorePreferencesMap("hijri_offset_prefs", syncData.hijriOffsetPreferences)

                // Re-initialize managers / state affected by restored preferences
                com.example.calendar.HijriOffsetManager.init(app)
                val updatedPrayerSettings = com.example.prayer.FajrAlarmManager.getSettings(app)
                _fajrAlarmSettings.value = updatedPrayerSettings
                _selectedCity.value = com.example.prayer.PrayerTimesCalculator.getCityByName(updatedPrayerSettings.cityName)
                _appLanguage.value = com.example.settings.AppPreferences.getAppLanguage(app)
                _isDarkMode.value = com.example.settings.AppPreferences.isDarkMode(app)
                _calendarViewMode.value = if (com.example.settings.AppPreferences.getCalendarViewMode(app) == "WEEK") CalendarViewMode.WEEK else CalendarViewMode.MONTH
            } catch (e: Exception) {
                warnings.add("preferences")
                e.printStackTrace()
            }

            withContext(Dispatchers.Main) {
                refreshPrayerTimes()
                refreshOccasions()
            }

            logMessage("بازیابی موفقیت‌آمیز فایل پشتیبان (${syncData.events.size} رویداد، ${syncData.tasks.size} کار، ${syncData.notes.size} یادداشت)")
            withContext(Dispatchers.Main) {
                val message = if (warnings.isEmpty()) {
                    "داده‌ها با موفقیت بازیابی شدند"
                } else {
                    "داده‌ها بازیابی شدند، ولی این بخش‌ها کامل برنگشت: ${warnings.joinToString("، ")}"
                }
                onComplete(true, message)
            }
        } catch (e: Exception) {
            logMessage("خطا در پردازش فایل پشتیبان: ${e.localizedMessage}")
            withContext(Dispatchers.Main) {
                onComplete(false, "فایل پشتیبان نامعتبر است")
            }
        }
    }

    fun clearSyncLogs() {
        viewModelScope.launch {
            repository.clearLogs()
            _activityLogList.value = emptyList()
        }
    }

    private fun parsePersianToGregorian(pDate: String): GregorianDate? {
        val normalized = PersianCalendarHelper.normalizePersianDate(pDate)
        val parts = normalized.split("/").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size == 3) {
            return PersianCalendarHelper.jalaliToGregorian(parts[0], parts[1], parts[2])
        }
        return null
    }

    private fun checkAndSeedInitialData() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val upgradedToVersion = AppUpdateManager.checkAndConsumeVersionUpgrade(app)
            val hasPendingSafetyBackup = AppUpdateManager.hasPendingSafetyBackupInPrefs(app)

            val existingEvents = repository.allActiveEvents.first()
            val existingTasks = repository.allActiveTasks.first()
            val existingNotes = repository.allActiveNotes.first()
            val isDatabaseEmpty = existingEvents.isEmpty() && existingTasks.isEmpty() && existingNotes.isEmpty()

            if (upgradedToVersion != null || hasPendingSafetyBackup || isDatabaseEmpty) {
                val safetySyncData = AppUpdateManager.loadLatestSafetyBackupSyncData(app)
                if (safetySyncData != null) {
                    try {
                        val rawSyncData = safetySyncData
                        val updatedNotes = restoreDrawingFiles(rawSyncData)
                        val notesWithAttachments = restoreAttachmentFiles(rawSyncData.copy(notes = updatedNotes))
                        val notesWithBlocks = restoreBlockFiles(rawSyncData.copy(notes = notesWithAttachments))
                        val syncData = rawSyncData.copy(notes = notesWithBlocks)
                        repository.mergeSyncData(syncData, "پشتیبان اضطراری خودکار")
                        // آلارم رویدادهای برگشته با بکاپ اضطراری هم دوباره فعال می‌شوند
                        try {
                            EventAlarmScheduler.rearmAll(app, repository.allActiveEvents.first())
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        // یادآورهای برگشته با بکاپ اضطراری هم دوباره فعال می‌شوند (مثل وارد کردن دستی)
                        try {
                            for (note in syncData.notes) {
                                if (note.reminderAt > System.currentTimeMillis() && !note.isDeleted && !note.isArchived) {
                                    com.example.alarm.NoteReminderScheduler.scheduleNoteReminder(app, note)
                                }
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        val restoredMemento = mementoManager.importFromJson(syncData.mementoMoriJson)
                        if (restoredMemento > 0) {
                            _mementoRevision.value += 1
                        }

                        if (syncData.customOccasionsData != null || syncData.customOccasionsHiddenData != null) {
                            PersianOccasionsHelper.importCustomOccasionsRaw(
                                app,
                                syncData.customOccasionsData,
                                syncData.customOccasionsHiddenData
                            )
                            withContext(Dispatchers.Main) {
                                refreshOccasions()
                            }
                        }

                        restorePreferencesMap("hamgam_app_preferences", syncData.appPreferences)
                        restorePreferencesMap("hamgam_prayer_prefs", syncData.prayerPreferences)
                        restorePreferencesMap("hijri_offset_prefs", syncData.hijriOffsetPreferences)

                        com.example.calendar.HijriOffsetManager.init(app)
                        val updatedPrayerSettings = com.example.prayer.FajrAlarmManager.getSettings(app)
                        _fajrAlarmSettings.value = updatedPrayerSettings
                        _selectedCity.value = com.example.prayer.PrayerTimesCalculator.getCityByName(updatedPrayerSettings.cityName)
                        _appLanguage.value = com.example.settings.AppPreferences.getAppLanguage(app)
                        _isDarkMode.value = com.example.settings.AppPreferences.isDarkMode(app)
                        _calendarViewMode.value = if (com.example.settings.AppPreferences.getCalendarViewMode(app) == "WEEK") CalendarViewMode.WEEK else CalendarViewMode.MONTH

                        withContext(Dispatchers.Main) {
                            refreshPrayerTimes()
                            refreshOccasions()
                        }

                        AppUpdateManager.clearSafetyBackup(app)
                        checkMementoMonthAndYearStatus()
                        if (isDatabaseEmpty && (syncData.events.isNotEmpty() || syncData.tasks.isNotEmpty() || syncData.notes.isNotEmpty() || restoredMemento > 0)) {
                            logMessage("اطلاعات شما با موفقیت از پشتیبان اضطراری بازگردانی شد ✓")
                            if (upgradedToVersion == null) {
                                _updateStatusMessage.value = "اطلاعات شما از نسخه پشتیبان اضطراری بازیابی شد ✓"
                            }
                        }
                    } catch (e: Exception) {
                        logMessage("خطا در بررسی پشتیبان اضطراری: ${e.localizedMessage}")
                    }
                } else if (isDatabaseEmpty && AppUpdateManager.hasUnreadablePublicSafetyBackup(app)) {
                    logMessage("فایل پشتیبان در پوشه Downloads شناسایی شد (نیازمند انتخاب توسط کاربر)")
                    _showExternalBackupPrompt.value = true
                }
            }

            if (upgradedToVersion != null) {
                val isFa = AppPreferences.getAppLanguage(app) != "en"
                val vDisplay = if (isFa) PersianCalendarHelper.toPersianDigits(upgradedToVersion) else upgradedToVersion
                _updateStatusMessage.value = if (isFa) {
                    "🎉 برنامه با موفقیت به نسخه $vDisplay ارتقا یافت"
                } else {
                    "🎉 App successfully updated to v$vDisplay"
                }
            }
        }
    }

    fun checkForAppUpdate(isManual: Boolean = false) {
        if (!com.example.BuildConfig.ENABLE_SELF_UPDATE) {
            val app = getApplication<Application>()
            val currentVersion = AppUpdateManager.getInstalledVersionName(app)
            if (isManual) _isCheckingUpdate.value = true
            com.example.update.StoreUpdateBridge.checkForStoreUpdate(
                context = app,
                scope = viewModelScope,
                currentVersion = currentVersion,
                isManual = isManual,
                onMessage = { msg -> _updateStatusMessage.value = msg },
                onDone = { if (isManual) _isCheckingUpdate.value = false }
            )
            return
        }
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (isManual) _isCheckingUpdate.value = true

            // ۱) نمایش فوری نسخه‌ای که قبلاً (مثلاً توسط سرویس پس‌زمینه) پیدا و ذخیره شده — بدون نیاز به اینترنت
            if (!isManual && _availableUpdate.value == null) {
                val pending = AppUpdateManager.getPendingUpdateInfo(app)
                if (pending != null && pending.isAvailable &&
                    !AppUpdateManager.isUpdateDialogSnoozed(app, pending.latestVersion)
                ) {
                    _availableUpdate.value = pending
                }
            }

            // ۲) بررسی گیت‌هاب (در حالت خودکار حداکثر هر ۱۲ ساعت یک بار)
            try {
                val update = AppUpdateManager.checkForUpdates(app, isManual)
                if (update != null && update.isAvailable) {
                    val snoozed = !isManual && AppUpdateManager.isUpdateDialogSnoozed(app, update.latestVersion)
                    if (!snoozed) {
                        _availableUpdate.value = update
                    }
                    // تنظیم یادآوری هوشمند ساعت ۱۸:۰۰ عصر در صورت عدم نصب
                    com.example.update.UpdateReminderReceiver.scheduleReminder(app, update)
                } else if (isManual) {
                    val currentVersion = AppUpdateManager.getInstalledVersionName(app)
                    _updateStatusMessage.value = if (update == null) {
                        "خطا در ارتباط با گیت‌هاب؛ اتصال اینترنت را بررسی کنید."
                    } else {
                        "برنامه شما به‌روز است (نسخه فعلی: $currentVersion)"
                    }
                }
            } catch (e: Exception) {
                if (isManual) {
                    _updateStatusMessage.value = "خطا در بررسی نسخه جدید: ${e.message}"
                }
            } finally {
                if (isManual) _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        val pending = _availableUpdate.value ?: AppUpdateManager.getPendingUpdateInfo(getApplication())
        if (pending != null && pending.isAvailable) {
            // «بعداً»: تا فردا پنجره خودکار نمایش داده نمی‌شود؛ یادآوری ساعت ۱۸ فعال می‌ماند
            AppUpdateManager.snoozeUpdateDialog(getApplication(), pending.latestVersion)
            com.example.update.UpdateReminderReceiver.scheduleReminder(getApplication(), pending)
        }
        _availableUpdate.value = null
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    fun clearUpdateStatusMessage() {
        _updateStatusMessage.value = null
    }

    fun startUpdateWithSafetyBackup(
        context: android.content.Context,
        updateInfo: UpdateInfo,
        onPermissionNeeded: (() -> Unit)? = null
    ) {
        // روی اندروید ۶ تا ۹ (API 23 تا 28) در صورت نبود مجوز WRITE_EXTERNAL_STORAGE،
        // ابتدا درخواست مجوز به جریان اضافه می‌شود تا فایل پشتیبان در Downloads نوشته شود
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P &&
            !AppUpdateManager.hasStoragePermissionForBackup(context)
        ) {
            if (onPermissionNeeded != null) {
                onPermissionNeeded()
                return
            }
        }
        proceedWithUpdateAndBackup(context, updateInfo)
    }

    fun proceedWithUpdateAndBackup(context: android.content.Context, updateInfo: UpdateInfo) {
        viewModelScope.launch {
            val existingApk = AppUpdateManager.getDownloadedApkIfReady(context, updateInfo.apkName)
            if (existingApk != null) {
                logMessage("فایل نصبی نسخه جدید قبلاً آماده شده است. اجرای نصاب...")
                installDownloadedUpdate(context, existingApk)
                return@launch
            }

            exportBackupToFile { backupFile ->
                viewModelScope.launch {
                    val saved = backupFile != null && withContext(Dispatchers.IO) {
                        AppUpdateManager.performSafetyBackupFromFile(context, backupFile)
                    }
                    if (saved) {
                        logMessage("پشتیبان اضطراری پیش از به‌روزرسانی ذخیره شد ✓")
                    }
                    _updateDownloadState.value = UpdateDownloadState.Downloading(0f, 0L, 0L)
                    val result = AppUpdateManager.downloadApkWithProgress(
                        context = context,
                        downloadUrl = updateInfo.downloadUrl,
                        apkName = updateInfo.apkName,
                        onProgress = { progress, downloaded, total ->
                            _updateDownloadState.value = UpdateDownloadState.Downloading(progress, downloaded, total)
                        }
                    )

                    result.onSuccess { apkFile ->
                        logMessage("دانلود نسخه جدید با موفقیت تکمیل شد.")
                        installDownloadedUpdate(context, apkFile)
                    }.onFailure { error ->
                        val errText = error.message ?: "خطا در برقراری ارتباط با سرور دانلود"
                        logMessage("خطا در دانلود نسخه جدید: $errText")
                        _updateDownloadState.value = UpdateDownloadState.Error(errText)
                    }
                }
            }
        }
    }

    fun installDownloadedUpdate(context: android.content.Context, apkFile: File) {
        if (AppUpdateManager.canInstallPackages(context)) {
            val success = AppUpdateManager.installApk(context, apkFile)
            if (success) {
                // الزام ۴: بلافاصله تمام مودال‌ها و دیالوگ‌های اپلیکیشن dismiss می‌شوند تا زیر دیالوگ سیستمی نمانند
                _availableUpdate.value = null
                _updateDownloadState.value = UpdateDownloadState.Idle
                AppUpdateManager.clearPendingInstallApk(context)
                com.example.update.UpdateReminderReceiver.cancelReminder(context)
                logMessage("اینتنت نصب اندروید با موفقیت فراخوانی شد.")
            } else {
                _updateStatusMessage.value = "امکان باز کردن نصاب اندروید میسر نشد."
                _updateDownloadState.value = UpdateDownloadState.ReadyToInstall(apkFile)
            }
        } else {
            // الزام ۵: ذخیره فایل جهت نصب خودکار پس از دریافت مجوز در onResume
            AppUpdateManager.setPendingInstallApkPath(context, apkFile.absolutePath)
            _updateDownloadState.value = UpdateDownloadState.PermissionRequired(apkFile)
        }
    }

    fun requestInstallPermission(context: android.content.Context) {
        val curState = _updateDownloadState.value
        if (curState is UpdateDownloadState.PermissionRequired) {
            AppUpdateManager.setPendingInstallApkPath(context, curState.apkFile.absolutePath)
        }
        AppUpdateManager.openInstallPermissionSettings(context)
    }

    /**
     * الزام ۵: در بازگشت به برنامه (onResume)، داشتن مجوز خودکار بررسی شده و فایل APK دانلودشده درجا نصب می‌شود.
     */
    fun checkAndResumePendingInstall(context: android.content.Context) {
        val pendingApk = AppUpdateManager.getPendingInstallApk(context)
        if (pendingApk != null && pendingApk.exists() && pendingApk.length() > 500_000) {
            if (AppUpdateManager.canInstallPackages(context)) {
                logMessage("مجوز نصب ناشناخته فعال شد. اجرای خودکار فرآیند نصب...")
                installDownloadedUpdate(context, pendingApk)
            }
        }
    }

    /**
     * الزام ۲: مدیریت کلیک روی نوتیفیکیشن یا دکمه «مشاهده و نصب» یادآوری ۱۸:۰۰
     */
    fun handleUpdateNotificationClick(context: android.content.Context) {
        viewModelScope.launch {
            val pendingInfo = AppUpdateManager.getPendingUpdateInfo(context)
            if (pendingInfo != null && pendingInfo.isAvailable) {
                val existingApk = AppUpdateManager.getDownloadedApkIfReady(context, pendingInfo.apkName)
                if (existingApk != null && AppUpdateManager.canInstallPackages(context)) {
                    installDownloadedUpdate(context, existingApk)
                } else {
                    _availableUpdate.value = pendingInfo
                    if (existingApk != null) {
                        _updateDownloadState.value = if (AppUpdateManager.canInstallPackages(context)) {
                            UpdateDownloadState.ReadyToInstall(existingApk)
                        } else {
                            UpdateDownloadState.PermissionRequired(existingApk)
                        }
                    } else {
                        _updateDownloadState.value = UpdateDownloadState.Idle
                    }
                }
            } else {
                checkForAppUpdate(isManual = true)
            }
        }
    }

    fun cancelUpdateDownload() {
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    override fun onCleared() {
        super.onCleared()
        if (_isServerRunning.value) {
            httpServer?.stop()
            _isServerRunning.value = false
        }
    }
}

sealed interface NoteEditorRequest {
    data object Add : NoteEditorRequest
    data class Edit(val noteId: String) : NoteEditorRequest
}
