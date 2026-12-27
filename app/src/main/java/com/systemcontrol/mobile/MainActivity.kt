package com.systemcontrol.mobile

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.content.IntentFilter
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.SystemClock
import android.os.Process
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF102438)
private val Turquoise = Color(0xFF36D6CF)
private val Muted = Color(0xFF9CB2C5)

class MainActivity : ComponentActivity() {
    private val batteryHistoryStore by lazy { BatteryHistoryStore(applicationContext) }
    private var previousCpuTimes: CpuTimes? = null
    private var batteryBaseline: BatteryDrainSample? = null
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                background = Navy, surface = Panel, primary = Turquoise,
                onBackground = Color.White, onSurface = Color.White
            )) {
                val snapshot = remember { mutableStateOf(readSnapshot()) }
                val history = remember {
                    mutableStateListOf<BatteryHistorySample>().apply {
                        addAll(batteryHistoryStore.load())
                        toBatteryHistorySample(snapshot.value)?.let { add(it) }
                        while (size > 300) removeAt(0)
                        batteryHistoryStore.save(toList())
                    }
                }
                val refresh: () -> Unit = {
                    val updated = readSnapshot()
                    snapshot.value = updated
                    val sample = toBatteryHistorySample(updated)
                    if (sample != null) {
                        history.add(sample)
                        if (history.size > 300) history.removeAt(0)
                        batteryHistoryStore.save(history.toList())
                    }
                    Unit
                }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(15_000)
                        refresh()
                    }
                }
                Dashboard(snapshot.value, history.toList(), refresh)
            }
        }
    }

    private fun readSnapshot(): DeviceSnapshot {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
        val broadcastPercent = if (level >= 0 && scale > 0) level * 100 / scale else null
        val capacityPercent = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val pct = resolveBatteryPercent(broadcastPercent, capacityPercent)
        val status = when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Заряжается"
            BatteryManager.BATTERY_STATUS_FULL -> "Заряжен"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Разряжается"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Не заряжается"
            else -> "Нет данных"
        }
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val currentRaw = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val chargeRaw = batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        val currentMicroAmps = currentRaw.takeUnless { it == Int.MIN_VALUE }
        val chargeCounterMicroAh = chargeRaw.takeUnless { it == Int.MIN_VALUE || it <= 0 }
        val health = batteryHealthLabel(intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1)
        val batterySample = pct?.let { BatteryDrainSample(it, SystemClock.elapsedRealtime()) }
        val batteryDrainRate = if (status == "Разряжается" && batterySample != null) {
            val rate = batteryDrainPercentPerHour(batteryBaseline, batterySample)
            val baseline = batteryBaseline
            if (baseline == null || batterySample.levelPercent > baseline.levelPercent ||
                batterySample.elapsedRealtimeMs - baseline.elapsedRealtimeMs >= 300_000L
            ) batteryBaseline = batterySample
            rate
        } else {
            batteryBaseline = batterySample
            null
        }
        val stat = StatFs(android.os.Environment.getDataDirectory().path)
        val memoryInfo = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memoryInfo)
        val currentCpuTimes = readCpuTimes()
        val cpuUsage = currentCpuTimes?.let { cpuUsagePercent(previousCpuTimes, it) }
        if (currentCpuTimes != null) previousCpuTimes = currentCpuTimes
        return DeviceSnapshot(
            Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty(), Build.VERSION.RELEASE.orEmpty(),
            Build.VERSION.SDK_INT, pct, status,
            if (temp >= 0) temp / 10f else null,
            if (voltage > 0) voltage / 1000f else null,
            stat.totalBytes, stat.availableBytes,
            memoryInfo.totalMem, memoryInfo.availMem, cpuUsage, batteryDrainRate,
            currentMicroAmps, chargeCounterMicroAh, health,
            batteryPowerMilliWatts(currentMicroAmps, voltage.takeIf { it > 0 })
        )
    }

    private fun toBatteryHistorySample(snapshot: DeviceSnapshot): BatteryHistorySample? =
        snapshot.batteryPercent?.let { level ->
            BatteryHistorySample(
                timestampMs = System.currentTimeMillis(),
                levelPercent = level,
                currentMicroAmps = snapshot.batteryCurrentMicroAmps,
                voltageMilliVolts = snapshot.batteryVoltageV?.let { (it * 1000f).toInt() }
            )
        }

    private fun readCpuTimes(): CpuTimes? = try {
        parseCpuStatLine(File("/proc/stat").useLines { it.first() })
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun Dashboard(data: DeviceSnapshot, history: List<BatteryHistorySample>, onRefresh: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val developerAccess = remember { mutableStateOf(readDeveloperAccess(context)) }
    val rootReport = remember { mutableStateOf(RootDiagnosticReport(RootAccessState.UNKNOWN, SelinuxMode.UNKNOWN, Build.TAGS)) }
    val rootCheckRunning = remember { mutableStateOf(false) }
    val processCpuUsage = remember { mutableStateOf<List<ProcessCpuUsage>?>(null) }
    val processCpuMessage = remember { mutableStateOf("Нагрузка отдельных процессов ещё не измерялась.") }
    val processCpuRunning = remember { mutableStateOf(false) }
    val usageAccessGranted = remember { mutableStateOf(hasUsageStatsAccess(context)) }
    val appUsage = remember { mutableStateOf<List<AppUsageSummary>?>(null) }
    val usageLoading = remember { mutableStateOf(false) }
    val cleanupFiles = remember { mutableStateOf<List<CleanupFile>>(emptyList()) }
    val selectedCleanupUris = remember { mutableStateOf<Set<String>>(emptySet()) }
    val cleanupMessage = remember { mutableStateOf("Выберите папку, которую нужно проверить.") }
    val showDeleteConfirmation = remember { mutableStateOf(false) }
    val selectedFileInfo = remember { mutableStateOf<CleanupFile?>(null) }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                cleanupMessage.value = "Сканирование выбранной папки…"
                scope.launch {
                    val scanned = withContext(Dispatchers.IO) { scanCleanupTree(context, treeUri) }
                    cleanupFiles.value = scanned
                    selectedCleanupUris.value = emptySet()
                    cleanupMessage.value = if (scanned.isEmpty()) {
                        "Подходящих файлов не найдено или папка недоступна."
                    } else {
                        "Найдено файлов: ${scanned.size}. Ничего не удалено."
                    }
                }
            } catch (_: SecurityException) {
                cleanupMessage.value = "Android не выдал разрешение на чтение выбранной папки."
            }
        }
    }

    val selectedSection = remember { mutableStateOf(AppSection.HOME) }
    val sections = AppSection.values()
    val sectionIcons = listOf(
        Icons.Filled.Home,
        Icons.Filled.CleaningServices,
        Icons.Filled.Speed,
        Icons.Filled.BatteryFull,
        Icons.Filled.Build
    )

    MaterialTheme(colorScheme = darkColorScheme(
        background = Navy, surface = Panel, primary = Turquoise,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(
            containerColor = Navy,
            bottomBar = {
                NavigationBar(containerColor = Panel, contentColor = Turquoise) {
                    sections.forEachIndexed { index, section ->
                        NavigationBarItem(
                            selected = selectedSection.value == section,
                            onClick = { selectedSection.value = section },
                            icon = { Icon(sectionIcons[index], contentDescription = section.title) },
                            label = { Text(section.title, fontSize = 10.sp) },
                            alwaysShowLabel = true
                        )
                    }
                }
            }
        ) { innerPadding ->
            Column(
                Modifier.fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Filled.PhoneAndroid, contentDescription = "Телефон",
                        tint = Turquoise, modifier = Modifier.height(30.dp))
                    Column {
                        Text("SYSTEM CONTROL", color = Turquoise, fontSize = 13.sp, letterSpacing = 2.sp)
                        Text(selectedSection.value.title, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                when (selectedSection.value) {
                    AppSection.HOME -> {
                        Text("${data.manufacturer} ${data.model}", color = Muted)
                        Button(
                            onClick = onRefresh,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) { Text("Проверить состояние телефона") }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricCard("АККУМУЛЯТОР", data.batteryPercent?.let { "$it%" } ?: "Нет данных",
                                data.batteryStatus, Modifier.weight(1f))
                            MetricCard("СИСТЕМА", data.androidVersion, "Android · SDK ${data.sdkInt}",
                                Modifier.weight(1f))
                        }
                        MetricCard("ОПЕРАТИВНАЯ ПАМЯТЬ",
                            "${formatBytes(data.totalRamBytes - data.availableRamBytes)} занято",
                            "Свободно ${formatBytes(data.availableRamBytes)} из ${formatBytes(data.totalRamBytes)}",
                            Modifier.fillMaxWidth())
                        MetricCard("ХРАНИЛИЩЕ", "${formatBytes(data.availableStorageBytes)} свободно",
                            "Всего ${formatBytes(data.totalStorageBytes)} · занято ${usedPercent(data.totalStorageBytes, data.availableStorageBytes)?.let { "$it%" } ?: "нет данных"}",
                            Modifier.fillMaxWidth())
                        MetricCard("ПРОЦЕССОР", data.cpuUsagePercent?.let { "$it%" } ?: "Сбор данных…",
                            "Общая текущая загрузка CPU", Modifier.fillMaxWidth())
                        Text("Показатели обновляются автоматически каждые 15 секунд.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    AppSection.CLEAN -> {
                        val candidates = cleanupFiles.value
                        val selectedBytes = selectedCleanupBytes(candidates, selectedCleanupUris.value)
                        Text("Сканирование только выбранной тобой папки. Системные и личные данные вне неё не затрагиваются.",
                            color = Muted, style = MaterialTheme.typography.bodyMedium)
                        MetricCard("СВОБОДНО В ХРАНИЛИЩЕ", formatBytes(data.availableStorageBytes),
                            "Общий объём: ${formatBytes(data.totalStorageBytes)}",
                            Modifier.fillMaxWidth())
                        Button(onClick = { folderPicker.launch(null) }, modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) { Text("Выбрать папку для проверки") }
                        Text(cleanupMessage.value, color = Turquoise, style = MaterialTheme.typography.bodySmall)
                        if (candidates.isNotEmpty()) {
                            MetricCard("НАЙДЕНО ФАЙЛОВ", candidates.size.toString(),
                                "Отмечено: ${selectedCleanupUris.value.size} · объём: ${formatBytes(selectedBytes)}",
                                Modifier.fillMaxWidth())
                            val suggestedUris = recommendedCleanupUris(candidates)
                            if (suggestedUris.isNotEmpty()) {
                                Button(
                                    onClick = { selectedCleanupUris.value = suggestedUris },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF245B62), contentColor = Color.White)
                                ) { Text("Отметить старые временные файлы · ${suggestedUris.size}") }
                                Text("Это только предварительный подбор. Перед удалением проверь список и подтверди действие.",
                                    color = Muted, style = MaterialTheme.typography.bodySmall)
                            }
                            candidates.groupBy { cleanupCategory(it.name) }.forEach { (category, files) ->
                                Text(category.title, color = Turquoise, style = MaterialTheme.typography.titleMedium)
                                files.forEach { file ->
                                    Row(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).clickable { selectedFileInfo.value = file }.padding(10.dp),
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Checkbox(
                                            checked = file.uri in selectedCleanupUris.value,
                                            onCheckedChange = { checked ->
                                                selectedCleanupUris.value = if (checked) {
                                                    selectedCleanupUris.value + file.uri
                                                } else {
                                                    selectedCleanupUris.value - file.uri
                                                }
                                            }
                                        )
                                        if (cleanupCategory(file.name) == CleanupCategory.PHOTOS) {
                                            AsyncImage(
                                                model = Uri.parse(file.uri),
                                                contentDescription = "Предпросмотр ${file.name}",
                                                modifier = Modifier.height(54.dp).width(72.dp).clip(RoundedCornerShape(8.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            val fileIcon = when (category) {
                                                CleanupCategory.VIDEOS -> Icons.Filled.VideoLibrary
                                                CleanupCategory.MUSIC -> Icons.Filled.MusicNote
                                                CleanupCategory.DOCUMENTS -> Icons.Filled.Description
                                                CleanupCategory.INSTALLERS -> Icons.Filled.Android
                                                CleanupCategory.ARCHIVES -> Icons.Filled.FolderZip
                                                CleanupCategory.PHOTOS -> Icons.Filled.Image
                                                CleanupCategory.OTHER -> Icons.Filled.InsertDriveFile
                                            }
                                            Icon(fileIcon, contentDescription = category.title, tint = Turquoise,
                                                modifier = Modifier.height(44.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(file.name, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                            Text(formatBytes(file.sizeBytes ?: 0L), color = Muted,
                                                style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                }
                            }
                            Button(
                                onClick = { showDeleteConfirmation.value = true },
                                enabled = isSafeCleanupSelection(candidates, selectedCleanupUris.value),
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB84C55), contentColor = Color.White)
                            ) { Text("Удалить выбранные файлы") }
                        }
                        Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(
                            containerColor = Panel, contentColor = Turquoise
                        )) { Text("Обновить сведения о памяти") }
                        selectedFileInfo.value?.let { file ->
                            val advice = analyzeFileSafety(file)
                            AlertDialog(
                                onDismissRequest = { selectedFileInfo.value = null },
                                title = { Text(file.name) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("ОЦЕНКА: ${fileSafetyLevelTitle(advice.level)}",
                                            color = when (advice.level) {
                                                FileSafetyLevel.CANDIDATE -> Turquoise
                                                FileSafetyLevel.REVIEW -> Color(0xFFFFC45C)
                                                FileSafetyLevel.PROTECTED -> Color(0xFFFF7777)
                                                FileSafetyLevel.UNKNOWN -> Muted
                                            },
                                            style = MaterialTheme.typography.titleSmall)
                                        Text("Размер: ${formatBytes(file.sizeBytes ?: 0L)}")
                                        val modified = if (file.lastModifiedMs > 0L) {
                                            java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault())
                                                .format(java.util.Date(file.lastModifiedMs))
                                        } else "Дата недоступна"
                                        Text("Изменён: $modified")
                                        Text("Предполагаемое назначение", style = MaterialTheme.typography.titleSmall)
                                        Text(advice.purpose)
                                        Text("Что будет при удалении", style = MaterialTheme.typography.titleSmall)
                                        Text(advice.deletionConsequence)
                                        Text("Рекомендация", style = MaterialTheme.typography.titleSmall)
                                        Text(advice.recommendation, color = Turquoise)
                                        Text("Оценка сделана по имени и расширению. Это предварительная подсказка, а не гарантия назначения файла.",
                                            color = Muted, style = MaterialTheme.typography.bodySmall)
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { selectedFileInfo.value = null }) { Text("Понятно") }
                                }
                            )
                        }
                        if (showDeleteConfirmation.value) {
                            AlertDialog(
                                onDismissRequest = { showDeleteConfirmation.value = false },
                                title = { Text("Подтвердить удаление?") },
                                text = { Text("Будет удалено файлов: ${selectedCleanupUris.value.size}, объём: ${formatBytes(selectedBytes)}. Отменить это действие может быть невозможно.") },
                                confirmButton = {
                                    TextButton(onClick = {
                                        showDeleteConfirmation.value = false
                                        val chosen = selectedCleanupUris.value
                                        scope.launch {
                                            val deleted = withContext(Dispatchers.IO) {
                                                deleteCleanupFiles(context, candidates, chosen)
                                            }
                                            cleanupFiles.value = candidates.filterNot { it.uri in deleted }
                                            selectedCleanupUris.value = emptySet()
                                            cleanupMessage.value = "Удалено файлов: ${deleted.size}. Остальные оставлены без изменений."
                                        }
                                    }) { Text("Удалить") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showDeleteConfirmation.value = false }) { Text("Отмена") }
                                }
                            )
                        }
                    }
                    AppSection.BOOST -> {
                        Text("АНАЛИЗ ИСПОЛЬЗОВАНИЯ ПРИЛОЖЕНИЙ", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        MetricCard(
                            "ДОСТУП К СТАТИСТИКЕ",
                            if (usageAccessGranted.value) "Разрешён" else "Не предоставлен",
                            "Android требует отдельного разрешения Usage Access. Приложение только читает статистику.",
                            Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { openSystemSettings(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Turquoise)
                        ) { Text("Открыть доступ к статистике использования") }
                        Button(
                            onClick = {
                                if (!usageLoading.value) {
                                    usageLoading.value = true
                                    scope.launch {
                                        val granted = withContext(Dispatchers.IO) { hasUsageStatsAccess(context) }
                                        usageAccessGranted.value = granted
                                        appUsage.value = if (granted) {
                                            withContext(Dispatchers.IO) { readAppUsage(context) }
                                        } else null
                                        usageLoading.value = false
                                    }
                                }
                            },
                            enabled = !usageLoading.value,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) { Text(if (usageLoading.value) "Считываем…" else "Проверить доступ и обновить статистику") }
                        when {
                            !usageAccessGranted.value -> Text(
                                "После выдачи разрешения вернитесь сюда и нажмите «Проверить доступ и обновить статистику».",
                                color = Muted, style = MaterialTheme.typography.bodySmall
                            )
                            appUsage.value == null -> Text(
                                "Статистика ещё не загружена. Нажмите кнопку обновления.",
                                color = Muted, style = MaterialTheme.typography.bodySmall
                            )
                            appUsage.value!!.isEmpty() -> Text(
                                "За последние сутки статистика использования приложений не найдена.",
                                color = Muted, style = MaterialTheme.typography.bodySmall
                            )
                            else -> {
                                Text("НАИБОЛЕЕ ИСПОЛЬЗУЕМЫЕ ПРИЛОЖЕНИЯ · 24 ЧАСА",
                                    color = Turquoise, style = MaterialTheme.typography.titleSmall)
                                appUsage.value!!.forEach { item ->
                                    MetricCard(
                                        resolveAppLabel(context, item.packageName),
                                        formatUsageDuration(item.foregroundTimeMs),
                                        "Последняя активность: " +
                                            if (item.lastUsedTimeMs > 0L) java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.lastUsedTimeMs))
                                            else "Недоступно",
                                        Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        Text("Время на экране показывает активность приложения, но не является прямым измерением расхода батареи. Фоновые службы и системные процессы анализируются отдельно.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("Проверяем нагрузку и подсказываем безопасные способы ускорить телефон.",
                            color = Muted, style = MaterialTheme.typography.bodyMedium)
                        MetricCard("ЗАГРУЗКА ПРОЦЕССОРА",
                            data.cpuUsagePercent?.let { "$it%" } ?: "Сбор данных…",
                            "Общая загрузка CPU · интервал 15 секунд", Modifier.fillMaxWidth())
                        MetricCard("ОПЕРАТИВНАЯ ПАМЯТЬ",
                            "${formatBytes(data.totalRamBytes - data.availableRamBytes)} занято",
                            "Свободно ${formatBytes(data.availableRamBytes)} · всего ${formatBytes(data.totalRamBytes)}",
                            Modifier.fillMaxWidth())
                        Text("РЕКОМЕНДАЦИИ", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        buildPerformanceAdvice(
                            cpuUsagePercent = data.cpuUsagePercent,
                            totalRamBytes = data.totalRamBytes,
                            availableRamBytes = data.availableRamBytes,
                            totalStorageBytes = data.totalStorageBytes,
                            availableStorageBytes = data.availableStorageBytes
                        ).forEach { advice ->
                            Column(
                                Modifier.fillMaxWidth()
                                    .background(Panel, RoundedCornerShape(14.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(advice.title, color = if (advice.level == AdviceLevel.WARNING) {
                                    Color(0xFFFFC857)
                                } else {
                                    Turquoise
                                }, style = MaterialTheme.typography.titleSmall)
                                Text(advice.description, color = Muted,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Button(
                            onClick = { openSystemSettings(context, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) { Text("Управление приложениями") }
                        Button(
                            onClick = {
                                val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    StorageManager.ACTION_MANAGE_STORAGE
                                } else {
                                    Settings.ACTION_SETTINGS
                                }
                                openSystemSettings(context, action)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Turquoise)
                        ) { Text("Настройки хранилища") }
                        Text("Важно: Android сам распределяет оперативную память. Приложение не будет принудительно завершать чужие процессы или обещать фиктивную очистку RAM.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    AppSection.BATTERY -> {
                        MetricCard("ЗАРЯД", data.batteryPercent?.let { "$it%" } ?: "Нет данных",
                            data.batteryStatus, Modifier.fillMaxWidth())
                        MetricCard("СОСТОЯНИЕ БАТАРЕИ", data.batteryHealth,
                            "Ток: ${formatBatteryCurrent(data.batteryCurrentMicroAmps)} · Мощность: ${data.batteryPowerMilliWatts?.let { String.format(java.util.Locale.US, "%.0f мВт", it) } ?: "Недоступно"} · Счётчик: ${formatChargeCounter(data.batteryChargeCounterMicroAh)}",
                            Modifier.fillMaxWidth())
                        MetricCard("СКОРОСТЬ РАЗРЯДА",
                            data.batteryDrainPercentPerHour?.let { String.format(java.util.Locale.US, "%.2f%%/ч", it) } ?: "Накопление данных",
                            "Оценка по изменению уровня заряда", Modifier.fillMaxWidth())
                        MetricCard("ТЕМПЕРАТУРА",
                            data.batteryTemperatureC?.let { String.format(java.util.Locale.US, "%.1f °C", it) } ?: "Нет данных",
                            "Напряжение: ${data.batteryVoltageV?.let { String.format(java.util.Locale.US, "%.2f В", it) } ?: "нет данных"}",
                            Modifier.fillMaxWidth())
                        BatteryHistoryCard(history)
                    }
                    AppSection.TOOLS -> {
                        Text("РАСШИРЕННЫЕ ВОЗМОЖНОСТИ ANDROID", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        val access = developerAccess.value
                        MetricCard("РЕЖИМ РАЗРАБОТЧИКА",
                            developerOptionsLabel(access.developerOptionsEnabled),
                            "Дополнительные системные параметры Android",
                            Modifier.fillMaxWidth())
                        MetricCard("ОТЛАДКА ПО USB",
                            debuggingLabel(access.usbDebuggingEnabled),
                            "Состояние считывается без изменения настроек",
                            Modifier.fillMaxWidth())
                        MetricCard("БЕСПРОВОДНАЯ ОТЛАДКА",
                            wirelessDebuggingLabel(access.wirelessDebuggingEnabled),
                            "Если прошивка не предоставляет этот параметр, будет показано «Недоступно»",
                            Modifier.fillMaxWidth())
                        MetricCard("ROOT-ДОСТУП", rootStatusLabel(rootReport.value.rootState),
                            "ROOT подтверждается только ответом uid=0 от su. Наличие режима разработчика не считается ROOT.",
                            Modifier.fillMaxWidth())
                        MetricCard("SELINUX", selinuxModeLabel(rootReport.value.selinuxMode),
                            "Текущий режим системной политики безопасности. Приложение его не изменяет.",
                            Modifier.fillMaxWidth())
                        MetricCard("ТИП СИСТЕМНОЙ СБОРКИ", buildTagsLabel(rootReport.value.buildTags),
                            "Build tags являются справочной информацией и сами по себе не подтверждают ROOT.",
                            Modifier.fillMaxWidth())
                        rootReport.value.systemAndroidVersion?.let { version ->
                            MetricCard("ВЕРСИЯ ANDROID ИЗ ROOT-СЕАНСА", version,
                                "Свойство ro.build.version.release прочитано отдельной командой su.",
                                Modifier.fillMaxWidth())
                        }
                        MetricCard(
                            "ЗАПУЩЕННЫЕ ПРОЦЕССЫ",
                            rootReport.value.processCount?.toString() ?: "Недоступно",
                            "Количество строк процессов из read-only команды ps -A. Список процессов не изменяется.",
                            Modifier.fillMaxWidth()
                        )
                        MetricCard(
                            "ПАМЯТЬ ПРОЦЕССОВ",
                            rootReport.value.totalProcessRssKb?.let { formatBytes(it * 1024L) } ?: "Недоступно",
                            "Суммарный RSS только для распознанных строк ps. Это снимок, а не полное потребление RAM системой.",
                            Modifier.fillMaxWidth()
                        )
                        if (rootReport.value.topMemoryProcesses.isNotEmpty()) {
                            Text("ПРОЦЕССЫ С НАИБОЛЬШИМ RSS", color = Turquoise,
                                style = MaterialTheme.typography.titleMedium)
                            rootReport.value.topMemoryProcesses.forEach { process ->
                                MetricCard(
                                    process.name,
                                    formatBytes(process.residentMemoryKb.toLong() * 1024L),
                                    "PID ${process.pid} · RSS ${process.residentMemoryKb} KiB",
                                    Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Text("ТЕКУЩАЯ НАГРУЗКА ПРОЦЕССОРА ПО ПРОЦЕССАМ", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        Text(processCpuMessage.value, color = Muted,
                            style = MaterialTheme.typography.bodySmall)
                        processCpuUsage.value?.forEach { process ->
                            MetricCard(
                                process.name,
                                String.format(java.util.Locale.US, "%.1f%%", process.cpuPercent),
                                "PID ${process.pid} · процент от одного логического ядра",
                                Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = {
                                if (!processCpuRunning.value &&
                                    rootReport.value.rootState == RootAccessState.GRANTED
                                ) {
                                    processCpuRunning.value = true
                                    processCpuMessage.value = "Снимаем два системных измерения…"
                                    scope.launch {
                                        try {
                                            val before = withContext(Dispatchers.IO) { readProcessCpuSnapshot() }
                                            if (before == null) {
                                                processCpuUsage.value = null
                                                processCpuMessage.value = "Не удалось прочитать счётчики процессов. Проверьте доступ ROOT."
                                            } else {
                                                kotlinx.coroutines.delay(1_200L)
                                                val after = withContext(Dispatchers.IO) { readProcessCpuSnapshot() }
                                                val measured = if (after != null) {
                                                    calculateProcessCpuUsage(
                                                        before, after,
                                                        Runtime.getRuntime().availableProcessors()
                                                    ).take(8)
                                                } else emptyList()
                                                processCpuUsage.value = measured
                                                processCpuMessage.value = when {
                                                    after == null -> "Второй снимок недоступен. Повторите измерение."
                                                    measured.isEmpty() -> "За интервал не обнаружена измеримая нагрузка либо процессы недоступны для чтения."
                                                    else -> "Измерено за 1,2 секунды. Показаны до 8 наиболее активных процессов."
                                                }
                                            }
                                        } catch (_: Exception) {
                                            processCpuUsage.value = null
                                            processCpuMessage.value = "Измерение прервано. Повторите проверку."
                                        } finally {
                                            processCpuRunning.value = false
                                        }
                                    }
                                }
                            },
                            enabled = !processCpuRunning.value &&
                                rootReport.value.rootState == RootAccessState.GRANTED,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) {
                            Text(if (processCpuRunning.value) "Измеряем нагрузку…" else "Измерить нагрузку процессов")
                        }
                        if (rootReport.value.rootState != RootAccessState.GRANTED) {
                            Text("Для этого измерения требуется подтверждённый ROOT-доступ. Без него Android ограничивает чтение статистики чужих процессов.",
                                color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("Процент рассчитан по двум снимкам системных счётчиков. Это кратковременная нагрузка, а не доказательство расхода батареи.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("ПРОВЕРЕННЫЕ ВОЗМОЖНОСТИ ROOT", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        rootReport.value.capabilities.items.forEach { capability ->
                            MetricCard(
                                rootCapabilityLabel(capability.capability),
                                rootCapabilityStateLabel(capability.state),
                                capability.detail,
                                Modifier.fillMaxWidth()
                            )
                        }
                        Text("КАТАЛОГ ROOT-ОПЕРАЦИЙ", color = Turquoise,
                            style = MaterialTheme.typography.titleMedium)
                        Text("Здесь перечислены возможные направления обслуживания. Не реализованные операции заблокированы и не выполняют команды на устройстве.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        RootOperation.entries.forEach { operation ->
                            MetricCard(
                                rootOperationLabel(operation),
                                if (operation.isImplemented) "Реализована · только чтение"
                                else "Не реализована · выполнение заблокировано",
                                "Риск: ${rootOperationRiskLabel(operation.risk)}. ${operation.description}",
                                Modifier.fillMaxWidth()
                            )
                        }
                        Button(
                            onClick = {
                                if (!rootCheckRunning.value) {
                                    rootCheckRunning.value = true
                                    scope.launch {
                                        rootReport.value = withContext(Dispatchers.IO) { checkRootDiagnostics() }
                                        rootCheckRunning.value = false
                                    }
                                }
                            },
                            enabled = !rootCheckRunning.value,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Turquoise)
                        ) { Text(if (rootCheckRunning.value) "Проверяем ROOT…" else "Проверить ROOT-доступ") }
                        Button(onClick = { developerAccess.value = readDeveloperAccess(context) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Turquoise, contentColor = Navy)
                        ) { Text("Обновить сведения о режиме разработчика") }
                        Button(onClick = {
                            try {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                            } catch (_: Exception) {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_SETTINGS))
                                } catch (_: Exception) { }
                            }
                        },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Turquoise)
                        ) { Text("Открыть настройки разработчика") }
                        Text("USB- и Wi-Fi-отладка здесь только отображаются. Само приложение не является ADB-клиентом и не получает shell-доступ от одного факта включения этих переключателей. Для ADB потребуется отдельное авторизованное подключение к компьютеру или штатная процедура сопряжения Android.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        Text("Приложение только читает эти параметры. Оно не включает режим разработчика, USB-отладку или беспроводную отладку самостоятельно.",
                            color = Muted, style = MaterialTheme.typography.bodySmall)
                        MetricCard("УСТРОЙСТВО", "${data.manufacturer} ${data.model}",
                            "Версия Android ${data.androidVersion} · SDK ${data.sdkInt}",
                            Modifier.fillMaxWidth())
                        MetricCard("ДАТЧИКИ БАТАРЕИ", data.batteryHealth,
                            "Температура: ${data.batteryTemperatureC?.let { String.format(java.util.Locale.US, "%.1f °C", it) } ?: "Недоступно"} · Напряжение: ${data.batteryVoltageV?.let { String.format(java.util.Locale.US, "%.2f В", it) } ?: "Недоступно"}",
                            Modifier.fillMaxWidth())
                        MetricCard("ОБНОВЛЕНИЕ", "Каждые 15 секунд",
                            "Нажмите кнопку на главной для ручного обновления",
                            Modifier.fillMaxWidth())
                        Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(
                            containerColor = Panel, contentColor = Turquoise
                        )) { Text("Обновить показатели") }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun BatteryHistoryCard(samples: List<BatteryHistorySample>) {
    val recent = samples.takeLast(60)
    val analysis = analyzeBatteryDrain(samples)
    val statusText = when (analysis?.status) {
        BatteryDrainStatus.HIGH_DRAIN -> "Повышенный расход: проверьте активность и настройки приложений"
        BatteryDrainStatus.CHARGING -> "Заряд увеличивается"
        BatteryDrainStatus.NORMAL -> "Расход в пределах выбранного порога"
        null -> "Нужно не менее 5 минут наблюдения"
    }
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("ИСТОРИЯ АККУМУЛЯТОРА", color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        Text(
            analysis?.let { String.format(java.util.Locale.US, "%.2f%%/ч", it.ratePercentPerHour) }
                ?: "Сбор данных",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge
        )
        Text(statusText, color = Turquoise, style = MaterialTheme.typography.bodySmall)
        if (recent.size >= 2) {
            Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                val stepX = size.width / (recent.size - 1).toFloat()
                val points = recent.mapIndexed { index, sample ->
                    Offset(
                        x = index * stepX,
                        y = size.height - (sample.levelPercent.coerceIn(0, 100) / 100f * size.height)
                    )
                }
                points.zipWithNext().forEach { (start, end) ->
                    drawLine(color = Turquoise, start = start, end = end, strokeWidth = 4f)
                }
            }
            Text(
                "Последние ${recent.size} измерений · ${recent.first().levelPercent}% → ${recent.last().levelPercent}%",
                color = Muted,
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Text("График появится после нескольких измерений.", color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MetricCard(title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(18.dp)).padding(16.dp)) {
        Text(title, color = Muted, fontSize = 10.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(8.dp))
        Text(value, color = Color.White, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(4.dp))
        Text(detail, color = Turquoise, style = MaterialTheme.typography.bodySmall)
    }
}




private data class FixedCommandResult(val output: String, val exitCode: Int)

private fun runFixedCommand(
    command: List<String>,
    timeoutMs: Long,
    maxOutputChars: Int = 16_384
): FixedCommandResult {
    require(maxOutputChars in 1_024..524_288) { "Output limit must remain bounded" }
    return try {
        val process = ProcessBuilder(command)
            .redirectErrorStream(true)
            .start()
        val output = StringBuilder()
        val reader = Thread {
            try {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(output) {
                            val remaining = maxOutputChars - output.length
                            if (remaining > 0) {
                                output.append((line + '\n').take(remaining))
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Process termination may close the stream while it is being read.
            }
        }.apply {
            name = "system-control-command-reader"
            isDaemon = true
            start()
        }
        val finished = process.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        if (!finished) {
            process.destroyForcibly()
            process.waitFor()
            reader.join(500L)
            FixedCommandResult("", 124)
        } else {
            reader.join(500L)
            val captured = synchronized(output) { output.toString() }
            FixedCommandResult(captured, process.exitValue())
        }
    } catch (_: Exception) {
        FixedCommandResult("", 127)
    }
}

private fun resolveAppLabel(context: Context, packageName: String): String {
    return try {
        val applicationInfo = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(applicationInfo).toString()
            .takeIf { it.isNotBlank() } ?: packageName
    } catch (_: Exception) {
        packageName
    }
}

private fun hasUsageStatsAccess(context: Context): Boolean = try {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    appOps.checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS,
        Process.myUid(),
        context.packageName
    ) == AppOpsManager.MODE_ALLOWED
} catch (_: Exception) {
    false
}

private fun readAppUsage(context: Context): List<AppUsageSummary>? {
    if (!hasUsageStatsAccess(context)) return null
    return try {
        val now = System.currentTimeMillis()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val stats = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 86_400_000L, now)
            ?: return emptyList()
        summarizeAppUsage(stats.map {
            AppUsageSample(it.packageName, it.totalTimeInForeground, it.lastTimeUsed)
        })
    } catch (_: Exception) {
        null
    }
}

private fun readProcessCpuSnapshot(): ProcCpuSnapshot? {
    // Fixed read-only shell command. Output is capped to 512 KiB and never accepts user input.
    val command = "cat /proc/stat; for f in /proc/[0-9]*/stat; do cat \"\$f\" 2>/dev/null; done"
    val result = runFixedCommand(
        listOf("su", "-c", command),
        timeoutMs = 7_000L,
        maxOutputChars = 512 * 1024
    )
    if (result.exitCode != 0) return null
    return parseProcCpuSnapshot(result.output)
}

private fun checkRootDiagnostics(): RootDiagnosticReport {
    // Fixed read-only commands only. No user-supplied shell text is accepted.
    val identity = runFixedCommand(listOf("su", "-c", "id"), 15_000L)
    val selinux = runFixedCommand(listOf("getenforce"), 3_000L)
    val rootGranted = parseRootIdentity(identity.output, identity.exitCode) == RootAccessState.GRANTED
    val property = if (rootGranted) {
        runFixedCommand(listOf("su", "-c", "getprop ro.build.version.release"), 3_000L)
    } else {
        FixedCommandResult("", 127)
    }
    val processes = if (rootGranted) {
        runFixedCommand(listOf("su", "-c", "ps -A"), 5_000L)
    } else {
        FixedCommandResult("", 127)
    }
    return buildRootDiagnosticReport(
        identityOutput = identity.output,
        identityExitCode = identity.exitCode,
        selinuxOutput = selinux.output,
        selinuxExitCode = selinux.exitCode,
        buildTags = Build.TAGS,
        propertyOutput = property.output,
        propertyExitCode = property.exitCode,
        processOutput = processes.output,
        processExitCode = processes.exitCode
    )
}

private fun readDeveloperAccess(context: Context): DeveloperAccessSnapshot {
    val resolver = context.contentResolver
    val developerOptions = try {
        when (Settings.Global.getInt(resolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, -1)) {
            1 -> true
            0 -> false
            else -> null
        }
    } catch (_: Exception) { null }
    val usbDebugging = try {
        when (Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, -1)) {
            1 -> true
            0 -> false
            else -> null
        }
    } catch (_: Exception) { null }
    val wirelessDebugging = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        try {
            val value = Settings.Global.getInt(resolver, "adb_wifi_enabled", -1)
            when (value) { 1 -> true; 0 -> false; else -> null }
        } catch (_: Exception) { null }
    } else null
    return DeveloperAccessSnapshot(developerOptions, usbDebugging, wirelessDebugging)
}

private fun scanCleanupTree(context: Context, treeUri: Uri): List<CleanupFile> {
    val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
    val found = mutableListOf<CleanupFile>()
    fun walk(directory: DocumentFile, depth: Int) {
        if (depth > 8 || found.size >= 2_000) return
        val children = try { directory.listFiles() } catch (_: Exception) { emptyArray() }
        for (child in children) {
            if (found.size >= 2_000) break
            if (child.isDirectory) {
                walk(child, depth + 1)
            } else {
                found += CleanupFile(
                    name = child.name ?: "Без имени",
                    uri = child.uri.toString(),
                    sizeBytes = child.length().takeIf { it > 0L },
                    isDirectory = false,
                    lastModifiedMs = child.lastModified()
                )
            }
        }
    }
    walk(root, 0)
    return cleanupCandidates(found)
}

private fun deleteCleanupFiles(
    context: Context,
    candidates: List<CleanupFile>,
    selectedUris: Set<String>
): Set<String> {
    if (!isSafeCleanupSelection(candidates, selectedUris)) return emptySet()
    return candidates.asSequence()
        .filter { it.uri in selectedUris }
        .filter { file ->
            try { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(file.uri)) }
            catch (_: Exception) { false }
        }
        .map { it.uri }
        .toSet()
}

private fun openSystemSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action))
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            // Keep the app usable if the device exposes no matching Settings activity.
        }
    }
}
