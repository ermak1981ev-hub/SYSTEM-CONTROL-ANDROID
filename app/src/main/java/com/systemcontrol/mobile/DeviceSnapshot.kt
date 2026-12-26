package com.systemcontrol.mobile

enum class AppSection(val title: String) {
    HOME("Главная"),
    CLEAN("Очистка"),
    BOOST("Ускорение"),
    BATTERY("Батарея"),
    TOOLS("Инструменты")
}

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


/**
 * Prefer Android's dedicated BatteryManager capacity property when available.
 * Fall back to the sticky battery broadcast only when the property is invalid.
 */
fun resolveBatteryPercent(broadcastPercent: Int?, capacityPercent: Int): Int? {
    if (capacityPercent in 0..100) return capacityPercent
    return broadcastPercent?.takeIf { it in 0..100 }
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
    val timestampMs: Long,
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
    if (samples.zipWithNext().any { (a, b) -> b.timestampMs <= a.timestampMs }) return null

    val elapsed = samples.last().timestampMs - samples.first().timestampMs
    if (elapsed < 300_000L) return null

    // Theil-Sen trend: median of pairwise slopes. A single noisy battery
    // percentage reading has much less influence than it does on endpoint math.
    val slopes = ArrayList<Double>(samples.size * (samples.size - 1) / 2)
    for (i in 0 until samples.lastIndex) {
        val earlier = samples[i]
        for (j in i + 1 until samples.size) {
            val later = samples[j]
            val deltaMs = later.timestampMs - earlier.timestampMs
            val deltaHours = deltaMs / 3_600_000.0
            slopes += (later.levelPercent - earlier.levelPercent) / deltaHours
        }
    }
    if (slopes.isEmpty()) return null
    slopes.sort()
    val middle = slopes.size / 2
    val trend = if (slopes.size % 2 == 0) {
        (slopes[middle - 1] + slopes[middle]) / 2.0
    } else {
        slopes[middle]
    }

    if (trend > 0.0) {
        return BatteryDrainAnalysis(0.0, BatteryDrainStatus.CHARGING)
    }

    val rate = -trend
    val status = if (rate > highDrainThresholdPercentPerHour) {
        BatteryDrainStatus.HIGH_DRAIN
    } else {
        BatteryDrainStatus.NORMAL
    }
    return BatteryDrainAnalysis(rate, status)
}


/**
 * Compact, version-tolerant text format for locally persisted battery samples.
 * Missing sensor readings are represented by empty CSV fields.
 */
fun encodeBatteryHistory(
    samples: List<BatteryHistorySample>,
    maxSamples: Int = 300
): String {
    require(maxSamples > 0) { "maxSamples must be positive" }
    return samples
        .filter { it.timestampMs > 0L && it.levelPercent in 0..100 }
        .takeLast(maxSamples)
        .joinToString("\n") { sample ->
            listOf(
                sample.timestampMs.toString(),
                sample.levelPercent.toString(),
                sample.currentMicroAmps?.toString().orEmpty(),
                sample.voltageMilliVolts?.toString().orEmpty()
            ).joinToString(",")
        }
}

fun decodeBatteryHistory(
    encoded: String,
    maxSamples: Int = 300
): List<BatteryHistorySample> {
    if (encoded.isBlank() || maxSamples <= 0) return emptyList()
    val parsed = encoded.lineSequence().mapNotNull { line ->
        // Parse the four CSV fields by comma positions so trailing empty
        // sensor fields are preserved on every Kotlin/JVM version.
        val firstComma = line.indexOf(',')
        if (firstComma < 0) return@mapNotNull null
        val secondComma = line.indexOf(',', firstComma + 1)
        if (secondComma < 0) return@mapNotNull null
        val thirdComma = line.indexOf(',', secondComma + 1)
        if (thirdComma < 0 || line.indexOf(',', thirdComma + 1) >= 0) {
            return@mapNotNull null
        }

        val timestamp = line.substring(0, firstComma).toLongOrNull()
            ?.takeIf { it > 0L } ?: return@mapNotNull null
        val level = line.substring(firstComma + 1, secondComma).toIntOrNull()
            ?.takeIf { it in 0..100 } ?: return@mapNotNull null
        val currentText = line.substring(secondComma + 1, thirdComma)
        val voltageText = line.substring(thirdComma + 1)
        val current = if (currentText.isBlank()) null else currentText.toIntOrNull()
            ?: return@mapNotNull null
        val voltage = if (voltageText.isBlank()) null else voltageText.toIntOrNull()
            ?: return@mapNotNull null

        BatteryHistorySample(timestamp, level, current, voltage)
    }.toList()

    val ordered = parsed.sortedBy { it.timestampMs }
        .distinctBy { it.timestampMs }
    return ordered.takeLast(maxSamples)
}
