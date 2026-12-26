package com.systemcontrol.mobile

data class DeviceSnapshot(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val batteryPercent: Int?,
    val batteryStatus: String,
    val batteryTemperatureC: Float?,
    val batteryVoltageV: Float?,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val cpuUsagePercent: Int?,
    val batteryDrainPercentPerHour: Double?,
    val batteryCurrentMicroAmps: Int?,
    val batteryChargeCounterMicroAh: Int?,
    val batteryHealth: String,
    val batteryPowerMilliWatts: Double?
)

fun percent(part: Long, total: Long): Int? {
    if (total <= 0L) return null
    return ((part.coerceIn(0L, total).toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
}

fun formatBytes(bytes: Long): String {
    if (bytes < 0L) return "Недоступно"
    val units = listOf("Б", "КБ", "МБ", "ГБ", "ТБ")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024.0 && unit < units.lastIndex) { value /= 1024.0; unit++ }
    return String.format(java.util.Locale("ru", "RU"), "%.1f %s", value, units[unit])
}

fun usedPercent(total: Long, available: Long): Int? {
    if (total <= 0L) return null
    val used = (total - available.coerceIn(0L, total)).coerceIn(0L, total)
    return percent(used, total)
}

data class CpuTimes(val user: Long, val nice: Long, val system: Long, val idle: Long)

fun parseCpuStatLine(line: String): CpuTimes? {
    val fields = line.trim().split(Regex("\\s+"))
    if (fields.firstOrNull() != "cpu" || fields.size < 5) return null
    return try {
        val values = fields.drop(1).take(8).map { it.toLong() }
        CpuTimes(
            user = values[0],
            nice = values[1],
            system = values[2] + (values.getOrNull(4) ?: 0L) +
                (values.getOrNull(5) ?: 0L) + (values.getOrNull(6) ?: 0L),
            idle = values[3] + (values.getOrNull(7) ?: 0L)
        )
    } catch (_: NumberFormatException) {
        null
    }
}

fun cpuUsagePercent(previous: CpuTimes?, current: CpuTimes): Int? {
    if (previous == null) return null
    val totalBefore = previous.user + previous.nice + previous.system + previous.idle
    val totalAfter = current.user + current.nice + current.system + current.idle
    val totalDelta = totalAfter - totalBefore
    val idleDelta = current.idle - previous.idle
    if (totalDelta <= 0L || idleDelta < 0L) return null
    val busyDelta = (totalDelta - idleDelta).coerceIn(0L, totalDelta)
    return ((busyDelta.toDouble() / totalDelta.toDouble()) * 100.0)
        .toInt().coerceIn(0, 100)
}

data class BatteryDrainSample(val levelPercent: Int, val elapsedRealtimeMs: Long)

fun batteryDrainPercentPerHour(
    previous: BatteryDrainSample?,
    current: BatteryDrainSample
): Double? {
    if (previous == null) return null
    if (previous.levelPercent !in 0..100 || current.levelPercent !in 0..100) return null
    val elapsed = current.elapsedRealtimeMs - previous.elapsedRealtimeMs
    val drop = previous.levelPercent - current.levelPercent
    if (elapsed < 60_000L || drop <= 0) return null
    return drop.toDouble() * 3_600_000.0 / elapsed.toDouble()
}

fun formatBatteryCurrent(microAmps: Int?): String {
    if (microAmps == null || microAmps == Int.MIN_VALUE) return "Недоступно"
    val milliamps = microAmps / 1000.0
    val sign = if (milliamps > 0) "+" else if (milliamps < 0) "−" else ""
    return sign + String.format(java.util.Locale("ru", "RU"), "%.0f мА", kotlin.math.abs(milliamps))
}

fun formatChargeCounter(microAmpHours: Int?): String {
    if (microAmpHours == null || microAmpHours <= 0 || microAmpHours == Int.MIN_VALUE) return "Недоступно"
    val milliAmpHours = microAmpHours / 1000.0
    return String.format(java.util.Locale("ru", "RU"), "%.0f мА·ч", milliAmpHours)
}

fun batteryHealthLabel(health: Int): String = when (health) {
    2 -> "Норма"
    3 -> "Перегрев"
    4 -> "Неисправен"
    5 -> "Перенапряжение"
    6 -> "Сбой датчика"
    7 -> "Переохлаждение"
    else -> "Неизвестно"
}

fun batteryPowerMilliWatts(currentMicroAmps: Int?, voltageMilliVolts: Int?): Double? {
    if (currentMicroAmps == null || currentMicroAmps == Int.MIN_VALUE ||
        voltageMilliVolts == null || voltageMilliVolts <= 0
    ) return null
    return kotlin.math.abs(currentMicroAmps.toDouble() * voltageMilliVolts.toDouble() / 1_000_000.0)
}


data class BatteryHistorySample(
    val elapsedRealtimeMs: Long,
    val levelPercent: Int,
    val currentMicroAmps: Int?,
    val voltageMilliVolts: Int?
)

enum class BatteryDrainStatus { NORMAL, HIGH_DRAIN, CHARGING }

data class BatteryDrainAnalysis(
    val ratePercentPerHour: Double,
    val status: BatteryDrainStatus
)

fun analyzeBatteryDrain(
    samples: List<BatteryHistorySample>,
    highDrainThresholdPercentPerHour: Double = 5.0
): BatteryDrainAnalysis? {
    if (samples.size < 3) return null
    if (samples.any { it.levelPercent !in 0..100 }) return null
    if (samples.zipWithNext().any { (a, b) -> b.elapsedRealtimeMs <= a.elapsedRealtimeMs }) return null

    val first = samples.first()
    val last = samples.last()
    val elapsed = last.elapsedRealtimeMs - first.elapsedRealtimeMs
    if (elapsed < 300_000L) return null

    val change = last.levelPercent - first.levelPercent
    if (change > 0) return BatteryDrainAnalysis(0.0, BatteryDrainStatus.CHARGING)

    val rate = -change.toDouble() * 3_600_000.0 / elapsed.toDouble()
    val status = if (rate > highDrainThresholdPercentPerHour) {
        BatteryDrainStatus.HIGH_DRAIN
    } else {
        BatteryDrainStatus.NORMAL
    }
    return BatteryDrainAnalysis(rate, status)
}
