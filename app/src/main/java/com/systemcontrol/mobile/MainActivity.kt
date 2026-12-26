package com.systemcontrol.mobile

import android.app.ActivityManager
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Navy = Color(0xFF071321)
private val Panel = Color(0xFF102438)
private val Turquoise = Color(0xFF36D6CF)
private val Muted = Color(0xFF9CB2C5)

class MainActivity : ComponentActivity() {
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
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(15_000)
                        snapshot.value = readSnapshot()
                    }
                }
                Dashboard(snapshot.value) { snapshot.value = readSnapshot() }
            }
        }
    }

    private fun readSnapshot(): DeviceSnapshot {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else null
        val status = when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Заряжается"
            BatteryManager.BATTERY_STATUS_FULL -> "Заряжен"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Разряжается"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Не заряжается"
            else -> "Нет данных"
        }
        val temp = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1) ?: -1
        val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val batteryManager = getSystemService(BATTERY_SERVICE) as BatteryManager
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

    private fun readCpuTimes(): CpuTimes? = try {
        parseCpuStatLine(File("/proc/stat").useLines { it.first() })
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun Dashboard(data: DeviceSnapshot, onRefresh: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = Navy) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("SYSTEM CONTROL", color = Turquoise, fontSize = 13.sp, letterSpacing = 3.sp)
            Text("Состояние устройства", style = MaterialTheme.typography.headlineMedium)
            Text("${data.manufacturer} ${data.model}", color = Muted)
            Button(
                onClick = onRefresh,
                colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Turquoise)
            ) { Text("Обновить показатели") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricCard("АККУМУЛЯТОР", data.batteryPercent?.let { "$it%" } ?: "Нет данных", data.batteryStatus, Modifier.weight(1f))
                MetricCard("ANDROID", data.androidVersion, "SDK ${data.sdkInt}", Modifier.weight(1f))
            }
            MetricCard("СОСТОЯНИЕ БАТАРЕИ", data.batteryHealth,
                "Ток: ${formatBatteryCurrent(data.batteryCurrentMicroAmps)} · Мощность: ${data.batteryPowerMilliWatts?.let { String.format(java.util.Locale.US, "%.0f мВт", it) } ?: "Недоступно"} · Счётчик заряда: ${formatChargeCounter(data.batteryChargeCounterMicroAh)}",
                Modifier.fillMaxWidth())
            MetricCard("СКОРОСТЬ РАЗРЯДА",
                data.batteryDrainPercentPerHour?.let { String.format(java.util.Locale.US, "%.2f%%/ч", it) } ?: "Накопление данных",
                data.batteryDrainPercentPerHour?.let { rate ->
                    val hours = data.batteryPercent?.div(rate)
                    if (hours != null && hours.isFinite()) "Расчётное время до 0%: около " + String.format(java.util.Locale.US, "%.1f ч", hours) else "Измеряется по изменению заряда"
                } ?: "Нужны интервальные измерения не менее минуты", Modifier.fillMaxWidth())
            MetricCard("НАГРУЗКА ПРОЦЕССОРА", data.cpuUsagePercent?.let { "$it%" } ?: "Сбор данных…",
                "Общая загрузка CPU · обновление каждые 15 секунд", Modifier.fillMaxWidth())
            MetricCard("ОПЕРАТИВНАЯ ПАМЯТЬ",
                "${formatBytes(data.totalRamBytes - data.availableRamBytes)} занято",
                "Всего ${formatBytes(data.totalRamBytes)} · свободно ${formatBytes(data.availableRamBytes)} · занято ${usedPercent(data.totalRamBytes, data.availableRamBytes)?.let { "$it%" } ?: "нет данных"}",
                Modifier.fillMaxWidth())
            MetricCard("ПАМЯТЬ УСТРОЙСТВА", "${formatBytes(data.availableStorageBytes)} свободно",
                "Всего ${formatBytes(data.totalStorageBytes)} · занято ${usedPercent(data.totalStorageBytes, data.availableStorageBytes)?.let { "$it%" } ?: "нет данных"}", Modifier.fillMaxWidth())
            MetricCard("ТЕМПЕРАТУРА БАТАРЕИ",
                data.batteryTemperatureC?.let { String.format(java.util.Locale.US, "%.1f °C", it) } ?: "Нет данных",
                "Напряжение: ${data.batteryVoltageV?.let { String.format(java.util.Locale.US, "%.2f В", it) } ?: "нет данных"}", Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Text("Диагностика системы", color = Turquoise, style = MaterialTheme.typography.titleMedium)
            Text("Показатели обновляются автоматически каждые 15 секунд. Ток, счётчик заряда и состояние батареи зависят от поддержки датчиков устройством. Скорость разряда является приблизительной оценкой по изменению процента заряда.",
                color = Muted, style = MaterialTheme.typography.bodyMedium)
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
