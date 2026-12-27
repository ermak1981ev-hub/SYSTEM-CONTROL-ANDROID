package com.systemcontrol.mobile

data class AppUsageSample(
    val packageName: String,
    val foregroundTimeMs: Long,
    val lastUsedTimeMs: Long
)

data class AppUsageSummary(
    val packageName: String,
    val foregroundTimeMs: Long,
    val lastUsedTimeMs: Long
)

/** Aggregates daily UsageStats buckets without assuming one row per package. */
fun summarizeAppUsage(
    samples: List<AppUsageSample>,
    maxEntries: Int = 10
): List<AppUsageSummary> {
    if (maxEntries <= 0) return emptyList()
    val totals = linkedMapOf<String, Pair<Long, Long>>()
    samples.forEach { sample ->
        val packageName = sample.packageName.trim()
        if (packageName.isEmpty() || sample.foregroundTimeMs <= 0L) return@forEach
        val previous = totals[packageName]
        val previousTime = previous?.first ?: 0L
        val combined = if (Long.MAX_VALUE - previousTime < sample.foregroundTimeMs) {
            Long.MAX_VALUE
        } else {
            previousTime + sample.foregroundTimeMs
        }
        val latest = maxOf(previous?.second ?: 0L, sample.lastUsedTimeMs.coerceAtLeast(0L))
        totals[packageName] = combined to latest
    }
    return totals.map { (name, values) ->
        AppUsageSummary(name, values.first, values.second)
    }.sortedWith(
        compareByDescending<AppUsageSummary> { it.foregroundTimeMs }
            .thenBy { it.packageName }
    ).take(maxEntries)
}

fun formatUsageDuration(durationMs: Long?): String {
    if (durationMs == null || durationMs < 0L) return "Недоступно"
    val totalMinutes = durationMs / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours} ч ${minutes} мин"
        else -> "${minutes} мин"
    }
}
