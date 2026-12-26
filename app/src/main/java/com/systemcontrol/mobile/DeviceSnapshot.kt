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
    val availableStorageBytes: Long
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
