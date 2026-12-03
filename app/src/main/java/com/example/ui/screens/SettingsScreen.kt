package com.example.ui.screens

import android.R
import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import com.example.calendar.PersianCalendarHelper
import com.example.update.UpdateDownloadState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.sync.NetworkUtils
import com.example.ui.MainViewModel
import com.example.ui.components.EditOccasionDialog
import com.example.ui.components.JsonBackupDialog
import com.example.ui.components.PairingInfoDialog
import com.example.ui.components.FeedbackDialog
import com.example.ui.components.ShareAppDialog
import com.example.ui.rememberAppStrings

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val strings = rememberAppStrings()
    val clipboardManager: ClipboardManager = LocalClipboardManager.current

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val readGranted = permissions[Manifest.permission.READ_CALENDAR] ?: false
        val writeGranted = permissions[Manifest.permission.WRITE_CALENDAR] ?: false
        if (readGranted && writeGranted) {
            viewModel.toggleGoogleCalendar(true)
        } else {
            Toast.makeText(context, "مجوز دسترسی به تقویم داده نشد", Toast.LENGTH_SHORT).show()
            viewModel.toggleGoogleCalendar(false)
        }
    }

    val isServerRunning by viewModel.isServerRunning.collectAsState()
    val serverIp by viewModel.serverIp.collectAsState()
    val serverPort by viewModel.serverPort.collectAsState()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsState()
    val updateStatusMessage by viewModel.updateStatusMessage.collectAsState()
    val updateDownloadState by viewModel.updateDownloadState.collectAsState()

    LaunchedEffect(updateStatusMessage) {
        updateStatusMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearUpdateStatusMessage()
        }
    }

    var showPairingDialog by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showShareAppDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var backupExportFile by remember { mutableStateOf<java.io.File?>(null) }
    var isExportingBackup by remember { mutableStateOf(false) }
    var showFajrCityDialog by remember { mutableStateOf(false) }
    var occasionToEditInSettings by remember { mutableStateOf<com.example.calendar.PersianOccasion?>(null) }
    var customOccasionsVersion by remember { mutableStateOf(0) }

    val serverUrl = "http://$serverIp:$serverPort"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ==========================================
        // 1. Unified Sync Settings Card
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Section Title
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.syncTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // --- 1.1 Local Wi-Fi ---
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isServerRunning) Color(0xFF10B981) else Color(0xFF94A3B8))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(strings.localWifiServer, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (isServerRunning) "${strings.activeStatus} ($serverUrl)" else strings.inactiveStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isServerRunning) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(checked = isServerRunning, onCheckedChange = { if (it) viewModel.startServer() else viewModel.stopServer() })
                }

                if (isServerRunning) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            clipboardManager.setText(AnnotatedString(serverUrl))
                            Toast.makeText(context, strings.addressCopied, Toast.LENGTH_SHORT).show()
                        }) { Text(strings.copyAddress, fontSize = 11.sp) }
                        TextButton(onClick = { showPairingDialog = true }) { Text(strings.guide, fontSize = 11.sp) }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                Spacer(modifier = Modifier.height(12.dp))

                // --- 1.2 Google Calendar ---
                val googleCalendars by viewModel.googleCalendars.collectAsState()
                val selectedGCalName by viewModel.selectedGoogleCalName.collectAsState()
                val selectedGCalId by viewModel.selectedGoogleCalId.collectAsState()
                val isSyncing by viewModel.isSyncing.collectAsState()

                val hasCalendarPerms = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED &&
                                     ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

                LaunchedEffect(hasCalendarPerms) {
                    if (hasCalendarPerms) {
                        viewModel.refreshGoogleCalendars()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (hasCalendarPerms) Icons.Default.CloudQueue else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (hasCalendarPerms) MaterialTheme.colorScheme.primary else Color.Gray,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(strings.googleCalendarCloud, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (hasCalendarPerms) {
                                    if (selectedGCalName.isNotBlank()) "${strings.accessGranted} — $selectedGCalName" else "${strings.accessGranted} — ${strings.noCalendarSelected}"
                                } else strings.requiresCalendarPerm,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasCalendarPerms) MaterialTheme.colorScheme.primary else Color.Gray
                            )
                        }
                    }
                    if (!hasCalendarPerms) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text(strings.grantPermission, fontSize = 11.sp)
                        }
                    }
                }

                if (hasCalendarPerms) {
                    Spacer(modifier = Modifier.height(8.dp))

                    // Calendar account picker
                    if (googleCalendars.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(strings.selectCalendar, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
                            IconButton(
                                onClick = { viewModel.refreshGoogleCalendars() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            googleCalendars.forEach { cal ->
                                val isSelected = selectedGCalId == cal.id || (selectedGCalId == -1L && selectedGCalName == cal.displayName)
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectGoogleCalendar(cal.id, cal.displayName) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Gray)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = cal.displayName.ifBlank { cal.accountName },
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (cal.isGoogle) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "Google",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (cal.accountName.isNotBlank() && cal.accountName != cal.displayName) {
                                                Text(
                                                    text = cal.accountName,
                                                    fontSize = 10.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            strings.noCalendarFound,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Sync action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncPushToGoogle() },
                            enabled = selectedGCalName.isNotBlank() && !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4285F4)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSyncing) strings.uploading else strings.uploadToGoogle, fontSize = 10.sp)
                        }

                        OutlinedButton(
                            onClick = { viewModel.syncPullFromGoogle() },
                            enabled = selectedGCalName.isNotBlank() && !isSyncing,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isSyncing) strings.downloading else strings.downloadFromGoogle, fontSize = 10.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.googleSyncNote,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        // ==========================================
        // 2. Calendar Settings
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Section Title
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.calendarSettingsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.hijriDayAdjustment, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = strings.hijriAdjustmentDesc,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val currentOffset = com.example.calendar.HijriOffsetManager.currentOffset
                    val offsetOptions = listOf(-2, -1, 0, 1, 2)

                    offsetOptions.forEach { offset ->
                        FilterChip(
                            selected = currentOffset == offset,
                            onClick = { com.example.calendar.HijriOffsetManager.setOffset(offset) },
                            label = { Text(strings.daysOffsetLabel(offset), fontSize = 10.sp) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ==========================================
        // 3. Offline JSON Backup Card
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(18.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Section Title
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.offlineBackupTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.offlineJsonFile, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = strings.saveFileOnPhone,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        TextButton(onClick = { backupExportFile = null; showBackupDialog = true }) { Text(strings.importBackup, fontSize = 11.sp) }
                        TextButton(
                            enabled = !isExportingBackup,
                            onClick = {
                                isExportingBackup = true
                                viewModel.exportBackupToFile { file ->
                                    isExportingBackup = false
                                    if (file != null) {
                                        backupExportFile = file
                                        showBackupDialog = true
                                    } else {
                                        Toast.makeText(context, if (strings.isFa) "ساخت فایل پشتیبان ناموفق بود" else "Could not create the backup file", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        ) { Text(if (isExportingBackup) (if (strings.isFa) "در حال ساخت…" else "Working…") else strings.exportBackup, fontSize = 11.sp) }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = if (strings.isFa) {
                        "📌 پشتیبان خودکار پیش از آپدیت در مسیر Downloads/MyCalendar_SafetyBackup.zip ذخیره می‌شود و از دکمه «ورود» قابل فراخوانی است."
                    } else {
                        "📌 Pre-update auto-backups are saved at Downloads/MyCalendar_SafetyBackup.zip and can be restored anytime via Import."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )
            }
        }

        // ==========================================
        // 3. Fajr Smart Alarm Settings Card
        // ==========================================
        FajrSmartAlarmCard(
            viewModel = viewModel,
            strings = strings,
            onOpenCityDialog = { showFajrCityDialog = true }
        )

        // ==========================================
        // 3. Custom Occasions Management
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Event, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.userCustomOccasions, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(8.dp))

                val customOccasions = remember(customOccasionsVersion) { com.example.calendar.PersianOccasionsHelper.getCustomOccasions() }
                if (customOccasions.isEmpty()) {
                    Text(
                        strings.noCustomOccasionsYet,
                        fontSize = 11.sp,
                        color = Color.Gray,
                        lineHeight = 18.sp
                    )
                } else {
                    customOccasions.forEach { occ ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(occ.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                val monthName = strings.jalaliMonths.getOrElse(occ.customMonth - 1) { "" }
                                Text(
                                    "${strings.formatDigits(occ.customDay.toString())} $monthName" + if (occ.isHoliday) "  ${strings.holidayBadge}" else "",
                                    fontSize = 10.sp,
                                    color = Color.Gray
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        occasionToEditInSettings = occ
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = strings.edit,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        com.example.calendar.PersianOccasionsHelper.removeCustomOccasion(context, occ)
                                        viewModel.refreshOccasions()
                                        customOccasionsVersion++
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = strings.delete,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Edit Occasion Dialog in Settings
        occasionToEditInSettings?.let { occ ->
            val occJalaliDate = com.example.calendar.JalaliDate(
                year = 1403,
                month = if (occ.customMonth != -1) occ.customMonth else 1,
                day = if (occ.customDay != -1) occ.customDay else 1
            )
            EditOccasionDialog(
                occasion = occ,
                currentDate = occJalaliDate,
                onDismiss = { occasionToEditInSettings = null },
                onConfirm = { newTitle, newMonth, newDay, newIsHoliday ->
                    com.example.calendar.PersianOccasionsHelper.updateCustomOccasion(
                        context, occ, newTitle, newMonth, newDay, newIsHoliday
                    )
                    viewModel.refreshOccasions()
                    customOccasionsVersion++
                    occasionToEditInSettings = null
                },
                onDelete = {
                    com.example.calendar.PersianOccasionsHelper.removeCustomOccasion(context, occ)
                    viewModel.refreshOccasions()
                    customOccasionsVersion++
                    occasionToEditInSettings = null
                }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // ==========================================
        // 4. Live Activity & Sync Logs
        // ==========================================
        ActivityAndSyncLogsCard(
            viewModel = viewModel,
            strings = strings
        )

        // ==========================================
        // Language & Onboarding Setup Card
        // ==========================================
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (strings.isFa) "ظاهر و زبان برنامه" else "Appearance & Language", fontWeight = FontWeight.Bold)
                }

                // Dark / Night Mode Toggle
                val isDarkMode by viewModel.isDarkMode.collectAsState()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isDarkMode) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = if (isDarkMode) Color(0xFFFBBF24) else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = if (strings.isFa) "حالت شب (تم تاریک)" else "Night / Dark Mode",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (strings.isFa) "کاهش خستگی چشم و صرفه‌جویی در باتری" else "Reduces eye strain in low-light environments",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = isDarkMode,
                        onCheckedChange = { viewModel.setDarkMode(it) }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                val currentAppLang by viewModel.appLanguage.collectAsState()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.languageSettings + ":", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = currentAppLang == "fa",
                            onClick = {
                                viewModel.setAppLanguage("fa")
                                Toast.makeText(context, "زبان روی فارسی تنظیم شد", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text("فارسی", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = currentAppLang == "en",
                            onClick = {
                                viewModel.setAppLanguage("en")
                                Toast.makeText(context, "Language set to English", Toast.LENGTH_SHORT).show()
                            },
                            label = { Text("English", fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        com.example.settings.AppPreferences.setOnboardingCompleted(context, false)
                        Toast.makeText(context, if (strings.isFa) "راهنمای راه‌اندازی اولیه در ورود بعدی نمایش داده خواهد شد" else "Welcome wizard will appear on next launch", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.recheckOnboarding, fontSize = 11.sp)
                }
            }
        }

        // Technical Specs & Update Checker
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val currentVersion = remember(context) { com.example.update.AppUpdateManager.getInstalledVersionName(context) }
                    Text("${strings.appVersion} ${strings.formatDigits(currentVersion)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)

                    OutlinedButton(
                        onClick = { viewModel.checkForAppUpdate(isManual = true) },
                        enabled = !isCheckingUpdate && updateDownloadState !is UpdateDownloadState.Downloading
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.checkingForUpdate, fontSize = 10.sp)
                        } else {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.checkNewVersion, fontSize = 10.sp)
                        }
                    }
                }

                // نوار وضعیت دانلود یا دکمه نصب نسخه آماده‌شده
                if (updateDownloadState is UpdateDownloadState.Downloading) {
                    val progress = (updateDownloadState as UpdateDownloadState.Downloading).progress
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("در حال دریافت نسخه جدید...", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            if (progress >= 0f) {
                                Text(PersianCalendarHelper.toPersianDigits("${(progress * 100).toInt()}%"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        if (progress >= 0f) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else if (updateDownloadState is UpdateDownloadState.ReadyToInstall) {
                    val apk = (updateDownloadState as UpdateDownloadState.ReadyToInstall).apkFile
                    Button(
                        onClick = { viewModel.installDownloadedUpdate(context, apk) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("نصب نسخه جدید آماده شده", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // دکمه ارسال نرم‌افزار به دیگران
                Button(
                    onClick = { showShareAppDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.shareAppWithOthers,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                // دکمه ارسال نظر و پیشنهاد به توسعه‌دهنده
                Button(
                    onClick = { showFeedbackDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Feedback,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.feedbackTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val uriHandler = LocalUriHandler.current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { uriHandler.openUri("https://github.com/sh-statistic") }
                            .padding(4.dp)
                    ) {
                        Text("created by: sh-statistic", style = MaterialTheme.typography.bodySmall, fontSize = 9.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            painter = painterResource(id = com.example.R.drawable.ic_github),
                            contentDescription = "GitHub",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // Dialogs
    if (showPairingDialog) {
        PairingInfoDialog(
            ip = serverIp,
            port = serverPort,
            onDismiss = { showPairingDialog = false }
        )
    }

    val backupWork by viewModel.backupWork.collectAsState()
    val activeBackupWork = backupWork as? MainViewModel.BackupWork.Active
    if (activeBackupWork != null) {
        AlertDialog(
            onDismissRequest = {},
            title = {
                Text(
                    if (activeBackupWork.isImport) {
                        if (strings.isFa) "در حال برگردوندن بکاپ" else "Restoring backup"
                    } else {
                        if (strings.isFa) "در حال ساخت بکاپ" else "Creating backup"
                    }
                )
            },
            text = {
                Column {
                    val fraction = activeBackupWork.fraction
                    if (fraction != null) {
                        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        val pctText = "${(fraction * 100).toInt()}%"
                        Text(if (strings.isFa) PersianCalendarHelper.toPersianDigits(pctText) else pctText, fontSize = 13.sp)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {}
        )
    }

    if (showBackupDialog) {
        JsonBackupDialog(
            backupFile = backupExportFile,
            onDismiss = { showBackupDialog = false },
            onImport = { json ->
                viewModel.importBackupJson(json) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                showBackupDialog = false
            },
            onImportFile = { file ->
                viewModel.importBackupFile(file) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                showBackupDialog = false
            }
        )
    }

    if (showFajrCityDialog) {
        val fajrSettings by viewModel.fajrAlarmSettings.collectAsState()
        AlertDialog(
            onDismissRequest = { showFajrCityDialog = false },
            title = { Text(strings.selectCityForPrayerTimes, fontWeight = FontWeight.Bold) },
            text = {
                com.example.ui.components.CityPickerContent(
                    selectedCityName = fajrSettings.cityName,
                    onSelectCity = { city ->
                        viewModel.selectCity(city)
                        showFajrCityDialog = false
                    },
                    isFa = strings.isFa,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(430.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = { showFajrCityDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showShareAppDialog) {
        ShareAppDialog(
            onDismiss = { showShareAppDialog = false }
        )
    }

    if (showFeedbackDialog) {
        FeedbackDialog(
            strings = strings,
            onDismiss = { showFeedbackDialog = false }
        )
    }
}

private fun formatLogTime(timestamp: Long): String {
    val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestamp }
    val jDate = PersianCalendarHelper.gregorianToJalali(
        cal.get(java.util.Calendar.YEAR),
        cal.get(java.util.Calendar.MONTH) + 1,
        cal.get(java.util.Calendar.DAY_OF_MONTH)
    )
    val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
    val minute = cal.get(java.util.Calendar.MINUTE)
    val second = cal.get(java.util.Calendar.SECOND)
    val timeFormatted = PersianCalendarHelper.toPersianDigits(
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hour, minute, second)
    )
    return "${jDate.formattedPersian} $timeFormatted"
}

@Composable
private fun FajrSmartAlarmCard(
    viewModel: MainViewModel,
    strings: com.example.ui.AppStrings,
    onOpenCityDialog: () -> Unit
) {
    val fajrSettings by viewModel.fajrAlarmSettings.collectAsState()
    val context = LocalContext.current
    var showPrayerManagementDialog by remember { mutableStateOf(false) }

    if (showPrayerManagementDialog) {
        PrayerAlarmsManagementDialog(
            fajrSettings = fajrSettings,
            strings = strings,
            onDismiss = { showPrayerManagementDialog = false },
            onUpdateSettings = { transform -> viewModel.updatePrayerAlarms(transform) }
        )
    }

    val activePrayers = buildList {
        if (fajrSettings.isEnabled) add(if (strings.isFa) "صبح" else "Fajr")
        if (fajrSettings.dhuhrEnabled) add(if (strings.isFa) "ظهر" else "Dhuhr")
        if (fajrSettings.maghribEnabled) add(if (strings.isFa) "مغرب" else "Maghrib")
    }
    val statusSummary = if (activePrayers.isEmpty()) {
        strings.inactiveStatus
    } else {
        "${strings.activeStatus}: ${activePrayers.joinToString("، ")} (${fajrSettings.cityName})"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showPrayerManagementDialog = true }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Alarm,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (strings.isFa) "مدیریت اذان‌ها و اوقات شرعی" else "Prayer Alarms Management",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = statusSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (activePrayers.isNotEmpty()) Color(0xFF15803D) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { showPrayerManagementDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (strings.isFa) "مدیریت اذان‌های صبح، ظهر و مغرب" else "Manage Fajr, Dhuhr & Maghrib Alarms",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${strings.calendarPrayerHorizonCity} ${fajrSettings.cityName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = onOpenCityDialog) {
                    Text(strings.changeCity, fontSize = 11.sp)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)

            var persistentNotifEnabled by remember {
                mutableStateOf(com.example.widget.PersistentCalendarNotifier.isEnabled(context))
            }
            var systemNotificationsEnabled by remember {
                mutableStateOf(com.example.widget.PersistentCalendarNotifier.areSystemNotificationsEnabled(context))
            }
            val notifLifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
            androidx.compose.runtime.DisposableEffect(notifLifecycleOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        val nowAllowed = com.example.widget.PersistentCalendarNotifier.areSystemNotificationsEnabled(context)
                        systemNotificationsEnabled = nowAllowed
                        if (nowAllowed && persistentNotifEnabled) {
                            com.example.widget.PersistentCalendarNotifier.refresh(context)
                        }
                    }
                }
                notifLifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    notifLifecycleOwner.lifecycle.removeObserver(observer)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = if (strings.isFa) "نوار دائمی تاریخ و اوقات شرعی" else "Persistent Date & Prayer Notification",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (strings.isFa) "نمایش همیشگی تاریخ و اذان بعدی در بالای گوشی (نوار اعلان)" else "Always show today's date & next prayer time in notification shade",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = persistentNotifEnabled,
                    onCheckedChange = { enabled ->
                        persistentNotifEnabled = enabled
                        com.example.widget.PersistentCalendarNotifier.setEnabled(context, enabled)
                        systemNotificationsEnabled = com.example.widget.PersistentCalendarNotifier.areSystemNotificationsEnabled(context)
                    }
                )
            }
            if (persistentNotifEnabled && !systemNotificationsEnabled) {
                Spacer(modifier = Modifier.height(10.dp))
                androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (strings.isFa) {
                                "اعلان‌های برنامه در تنظیمات گوشی مسدود شده‌اند؛ به همین دلیل نوار تاریخ و اوقات شرعی نمایش داده نمی‌شود."
                            } else {
                                "App notifications are blocked in device settings, so the persistent date & prayer bar cannot be displayed."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                com.example.widget.PersistentCalendarNotifier.openNotificationSettings(context)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (strings.isFa) "باز کردن تنظیمات اعلان" else "Open Notification Settings",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerAlarmsManagementDialog(
    fajrSettings: com.example.prayer.FajrAlarmSettings,
    strings: com.example.ui.AppStrings,
    onDismiss: () -> Unit,
    onUpdateSettings: ((com.example.prayer.FajrAlarmSettings) -> com.example.prayer.FajrAlarmSettings) -> Unit
) {
    val context = LocalContext.current
    var pickingForPrayer by remember { mutableStateOf<String?>(null) }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: android.net.Uri? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI, android.net.Uri::class.java)
            } else {
                result.data?.getParcelableExtra(android.media.RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriStr = uri?.toString() ?: ""
            val title = if (uri != null) {
                android.media.RingtoneManager.getRingtone(context, uri)?.getTitle(context) ?: "زنگ انتخاب‌شده"
            } else {
                ""
            }
            when (pickingForPrayer) {
                "fajr" -> onUpdateSettings { it.copy(fajrRingtoneUri = uriStr, fajrRingtoneTitle = title) }
                "dhuhr" -> onUpdateSettings { it.copy(dhuhrRingtoneUri = uriStr, dhuhrRingtoneTitle = title) }
                "maghrib" -> onUpdateSettings { it.copy(maghribRingtoneUri = uriStr, maghribRingtoneTitle = title) }
            }
        }
        pickingForPrayer = null
    }

    fun launchRingtonePicker(prayerKey: String, currentUri: String, prayerTitle: String) {
        pickingForPrayer = prayerKey
        val intent = android.content.Intent(android.media.RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TYPE, android.media.RingtoneManager.TYPE_ALL)
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_TITLE, "انتخاب زنگ $prayerTitle")
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            if (currentUri.isNotBlank()) {
                putExtra(android.media.RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, android.net.Uri.parse(currentUri))
            }
        }
        ringtonePickerLauncher.launch(intent)
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides if (strings.isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .heightIn(max = 680.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Alarm, contentDescription = null, tint = Color(0xFFF59E0B))
                            Text(
                                text = if (strings.isFa) "مدیریت یادآوری اذان‌ها" else "Prayer Alarms",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text(if (strings.isFa) "بستن" else "Close", fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PrayerAlarmConfigCard(
                            title = if (strings.isFa) "اذان صبح" else "Fajr Prayer",
                            enabled = fajrSettings.isEnabled,
                            offsetMinutes = fajrSettings.offsetMinutesBefore.coerceIn(-30, 30),
                            mode = fajrSettings.fajrMode,
                            ringtoneTitle = fajrSettings.fajrRingtoneTitle,
                            isFa = strings.isFa,
                            onToggle = { enabled -> onUpdateSettings { it.copy(isEnabled = enabled) } },
                            onOffsetChange = { offset -> onUpdateSettings { it.copy(offsetMinutesBefore = offset) } },
                            onModeChange = { newMode -> onUpdateSettings { it.copy(fajrMode = newMode) } },
                            onPickRingtone = { launchRingtonePicker("fajr", fajrSettings.fajrRingtoneUri, "اذان صبح") },
                            onResetRingtone = { onUpdateSettings { it.copy(fajrRingtoneUri = "", fajrRingtoneTitle = "") } }
                        )

                        PrayerAlarmConfigCard(
                            title = if (strings.isFa) "اذان ظهر" else "Dhuhr Prayer",
                            enabled = fajrSettings.dhuhrEnabled,
                            offsetMinutes = fajrSettings.dhuhrOffsetMinutes.coerceIn(-30, 30),
                            mode = fajrSettings.dhuhrMode,
                            ringtoneTitle = fajrSettings.dhuhrRingtoneTitle,
                            isFa = strings.isFa,
                            onToggle = { enabled -> onUpdateSettings { it.copy(dhuhrEnabled = enabled) } },
                            onOffsetChange = { offset -> onUpdateSettings { it.copy(dhuhrOffsetMinutes = offset) } },
                            onModeChange = { newMode -> onUpdateSettings { it.copy(dhuhrMode = newMode) } },
                            onPickRingtone = { launchRingtonePicker("dhuhr", fajrSettings.dhuhrRingtoneUri, "اذان ظهر") },
                            onResetRingtone = { onUpdateSettings { it.copy(dhuhrRingtoneUri = "", dhuhrRingtoneTitle = "") } }
                        )

                        PrayerAlarmConfigCard(
                            title = if (strings.isFa) "اذان مغرب" else "Maghrib Prayer",
                            enabled = fajrSettings.maghribEnabled,
                            offsetMinutes = fajrSettings.maghribOffsetMinutes.coerceIn(-30, 30),
                            mode = fajrSettings.maghribMode,
                            ringtoneTitle = fajrSettings.maghribRingtoneTitle,
                            isFa = strings.isFa,
                            onToggle = { enabled -> onUpdateSettings { it.copy(maghribEnabled = enabled) } },
                            onOffsetChange = { offset -> onUpdateSettings { it.copy(maghribOffsetMinutes = offset) } },
                            onModeChange = { newMode -> onUpdateSettings { it.copy(maghribMode = newMode) } },
                            onPickRingtone = { launchRingtonePicker("maghrib", fajrSettings.maghribRingtoneUri, "اذان مغرب") },
                            onResetRingtone = { onUpdateSettings { it.copy(maghribRingtoneUri = "", maghribRingtoneTitle = "") } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerAlarmConfigCard(
    title: String,
    enabled: Boolean,
    offsetMinutes: Int,
    mode: String,
    ringtoneTitle: String,
    isFa: Boolean,
    onToggle: (Boolean) -> Unit,
    onOffsetChange: (Int) -> Unit,
    onModeChange: (String) -> Unit,
    onPickRingtone: () -> Unit,
    onResetRingtone: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            if (enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Switch(checked = enabled, onCheckedChange = onToggle)
            }

            if (enabled) {
                val primaryColor = MaterialTheme.colorScheme.primary
                val trackInactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
                val density = LocalDensity.current
                val thumbRadiusDp = 9.dp
                fun offsetToFraction(off: Int): Float = ((30 - off) / 60f).coerceIn(0f, 1f)
                fun fractionToOffset(frac: Float): Int = (30 - (frac * 60f).roundToInt()).coerceIn(-30, 30)

                var previewOffset by remember(offsetMinutes) { mutableIntStateOf(offsetMinutes.coerceIn(-30, 30)) }
                var sliderFraction by remember(offsetMinutes) { mutableFloatStateOf(offsetToFraction(offsetMinutes.coerceIn(-30, 30))) }
                var isDragging by remember { mutableStateOf(false) }

                LaunchedEffect(offsetMinutes) {
                    val clamped = offsetMinutes.coerceIn(-30, 30)
                    if (!isDragging && previewOffset != clamped) {
                        previewOffset = clamped
                        sliderFraction = offsetToFraction(clamped)
                    }
                }

                val offsetLabel = when {
                    previewOffset > 0 -> {
                        val digits = if (isFa) PersianCalendarHelper.toPersianDigits(previewOffset.toString()) else previewOffset.toString()
                        if (isFa) "$digits دقیقه قبل از اذان" else "$digits min before prayer"
                    }
                    previewOffset < 0 -> {
                        val after = -previewOffset
                        val digits = if (isFa) PersianCalendarHelper.toPersianDigits(after.toString()) else after.toString()
                        if (isFa) "$digits دقیقه بعد از اذان" else "$digits min after prayer"
                    }
                    else -> if (isFa) "همزمان با اذان" else "At prayer time"
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = offsetLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp)
                )

                // جهت اسلایدر و دکمه‌های سریع چپ‌به‌راست ثابت می‌ماند تا (-) سمت چپ (قبل) و (+) سمت راست (بعد) باشد
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            val canMoveEarlier = previewOffset < 30
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .border(
                                        width = 1.2.dp,
                                        color = if (canMoveEarlier) primaryColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        shape = CircleShape
                                    )
                                    .clip(CircleShape)
                                    .clickable(enabled = canMoveEarlier) {
                                        val newOffset = (previewOffset + 1).coerceAtMost(30)
                                        previewOffset = newOffset
                                        sliderFraction = offsetToFraction(newOffset)
                                        onOffsetChange(newOffset)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Remove,
                                    contentDescription = "زودتر (قبل از اذان)",
                                    tint = if (canMoveEarlier) primaryColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .padding(horizontal = 10.dp)
                                    .pointerInput(density) {
                                        val thumbRadiusPx = with(density) { thumbRadiusDp.toPx() }
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val availableWidth = (size.width - thumbRadiusPx * 2).coerceAtLeast(1f)
                                            val touchX = (down.position.x - thumbRadiusPx).coerceIn(0f, availableWidth)
                                            val initialFraction = touchX / availableWidth
                                            sliderFraction = initialFraction
                                            previewOffset = fractionToOffset(initialFraction)
                                            isDragging = true
                                            down.consume()

                                            val pointerId = down.id
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                if (change.pressed) {
                                                    val currentX = (change.position.x - thumbRadiusPx).coerceIn(0f, availableWidth)
                                                    val fraction = currentX / availableWidth
                                                    sliderFraction = fraction
                                                    previewOffset = fractionToOffset(fraction)
                                                    change.consume()
                                                } else {
                                                    change.consume()
                                                    break
                                                }
                                            }
                                            isDragging = false
                                            val finalOffset = fractionToOffset(sliderFraction)
                                            previewOffset = finalOffset
                                            sliderFraction = offsetToFraction(finalOffset)
                                            if (finalOffset != offsetMinutes) {
                                                onOffsetChange(finalOffset)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(36.dp)
                                ) {
                                    val trackH = 6.dp.toPx()
                                    val trackY = (size.height - trackH) / 2f
                                    val radius = trackH / 2f
                                    val thumbRadiusPx = thumbRadiusDp.toPx()
                                    val availableW = (size.width - thumbRadiusPx * 2).coerceAtLeast(1f)
                                    val thumbCenterXPx = thumbRadiusPx + (sliderFraction.coerceIn(0f, 1f) * availableW)

                                    drawRoundRect(
                                        color = trackInactiveColor,
                                        topLeft = Offset(0f, trackY),
                                        size = Size(size.width, trackH),
                                        cornerRadius = CornerRadius(radius, radius)
                                    )
                                    if (thumbCenterXPx > 0f) {
                                        drawRoundRect(
                                            color = primaryColor,
                                            topLeft = Offset(0f, trackY),
                                            size = Size(thumbCenterXPx.coerceAtMost(size.width), trackH),
                                            cornerRadius = CornerRadius(radius, radius)
                                        )
                                    }
                                    drawCircle(
                                        color = Color.White,
                                        radius = thumbRadiusPx,
                                        center = Offset(thumbCenterXPx, size.height / 2f)
                                    )
                                    drawCircle(
                                        color = primaryColor,
                                        radius = thumbRadiusPx - 2.5.dp.toPx(),
                                        center = Offset(thumbCenterXPx, size.height / 2f)
                                    )
                                }
                            }

                            val canMoveLater = previewOffset > -30
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .border(
                                        width = 1.2.dp,
                                        color = if (canMoveLater) primaryColor.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        shape = CircleShape
                                    )
                                    .clip(CircleShape)
                                    .clickable(enabled = canMoveLater) {
                                        val newOffset = (previewOffset - 1).coerceAtLeast(-30)
                                        previewOffset = newOffset
                                        sliderFraction = offsetToFraction(newOffset)
                                        onOffsetChange(newOffset)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "دیرتر (بعد از اذان)",
                                    tint = if (canMoveLater) primaryColor else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f),
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val quickPresets = if (isFa) {
                                listOf(30 to "۳۰ دقیقه قبل", 0 to "همزمان با اذان", -30 to "۳۰ دقیقه بعد")
                            } else {
                                listOf(30 to "30m before", 0 to "At prayer", -30 to "30m after")
                            }
                            quickPresets.forEach { (valMin, label) ->
                                val isSel = previewOffset == valMin
                                Surface(
                                    onClick = {
                                        previewOffset = valMin
                                        sliderFraction = offsetToFraction(valMin)
                                        onOffsetChange(valMin)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = if (isSel) BorderStroke(1.2.dp, primaryColor) else null,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp, horizontal = 2.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    textDirection = if (isFa) TextDirection.Rtl else TextDirection.Ltr
                                                ),
                                                fontSize = 11.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSel) primaryColor else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                PrayerModeRow(
                    label = if (isFa) "نحوه نمایش:" else "Alert style:",
                    mode = mode,
                    isFa = isFa,
                    onModeChange = onModeChange
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isFa) "صدای زنگ هشدار:" else "Alarm Sound:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ringtoneTitle.ifBlank { if (isFa) "زنگ پیش‌فرض گوشی" else "Default" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (ringtoneTitle.isNotBlank()) {
                            TextButton(onClick = onResetRingtone) {
                                Text(if (isFa) "پیش‌فرض" else "Default", fontSize = 11.sp)
                            }
                        }
                        OutlinedButton(onClick = onPickRingtone) {
                            Text(if (isFa) "انتخاب از گوشی" else "Choose", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerModeRow(
    label: String,
    mode: String,
    isFa: Boolean,
    onModeChange: (String) -> Unit
) {
    CompositionLocalProvider(LocalLayoutDirection provides if (isFa) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    com.example.prayer.FajrAlarmSettings.MODE_FULLSCREEN to (if (isFa) "تمام‌صفحه (زنگ)" else "Full-screen"),
                    com.example.prayer.FajrAlarmSettings.MODE_NOTIFICATION to (if (isFa) "نوتیف ساده" else "Simple Notif")
                )
                options.forEach { (optionMode, optionLabel) ->
                    val isSelected = mode == optionMode
                    Surface(
                        onClick = { onModeChange(optionMode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(
                            width = if (isSelected) 1.2.dp else 0.8.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = optionLabel,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivityAndSyncLogsCard(
    viewModel: MainViewModel,
    strings: com.example.ui.AppStrings
) {
    val logs by viewModel.activityLogList.collectAsState()
    val dbLogs by viewModel.syncLogs.collectAsState()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.appLogs, fontWeight = FontWeight.Bold)
                }

                IconButton(onClick = { viewModel.clearSyncLogs() }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = strings.clearLogs, modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (dbLogs.isEmpty() && logs.isEmpty()) {
                Text(
                    text = strings.noSyncLogsYet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (dbLogs.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    dbLogs.take(25).forEach { log ->
                        Surface(
                            color = if (log.isSuccess) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (log.isSuccess) Color(0xFFE0F2FE) else Color(0xFFFEE2E2),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = com.example.data.AppLogger.localizeSource(log.source, strings.isFa),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (log.isSuccess) Color(0xFF0369A1) else Color(0xFFDC2626),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = com.example.data.AppLogger.localizeDetails(log.details, strings.isFa),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        lineHeight = 18.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (strings.isFa) formatLogTime(log.timestamp) else com.example.data.AppLogger.toLatinDigits(
                                            java.text.SimpleDateFormat("yyyy/MM/dd HH:mm", java.util.Locale.US).format(java.util.Date(log.timestamp))
                                        ),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    logs.take(10).forEach { log ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = com.example.data.AppLogger.localizeDetails(log, strings.isFa),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

