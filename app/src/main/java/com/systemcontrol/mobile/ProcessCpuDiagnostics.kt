package com.systemcontrol.mobile

data class ProcCpuSnapshot(
    val totalSystemTicks: Long,
    val processTicksByPid: Map<Int, Long>,
    val processNamesByPid: Map<Int, String>
)

data class ProcessCpuUsage(
    val pid: Int,
    val name: String,
    val cpuPercent: Float
)

/**
 * Parses a combined read-only dump of /proc/stat and /proc/[pid]/stat.
 * Process names are read between the first '(' and the final ')' because
 * Linux comm values may contain spaces and parentheses.
 */
fun parseProcCpuSnapshot(output: String): ProcCpuSnapshot? {
    if (output.isBlank()) return null
    var totalSystemTicks: Long? = null
    val ticks = linkedMapOf<Int, Long>()
    val names = linkedMapOf<Int, String>()

    output.lineSequence().forEach { raw ->
        val line = raw.trim()
        if (line.startsWith("cpu ")) {
            val counters = line.removePrefix("cpu ").trim()
                .split(Regex("\\s+"))
                .mapNotNull { it.toLongOrNull() }
            if (counters.size >= 4) {
                var total = 0L
                for (counter in counters) {
                    if (counter < 0L || Long.MAX_VALUE - total < counter) {
                        total = -1L
                        break
                    }
                    total += counter
                }
                if (total > 0L) totalSystemTicks = total
            }
        }

        val open = line.indexOf(" (")
        val close = line.lastIndexOf(')')
        if (open <= 0 || close <= open + 2 || close + 2 >= line.length) return@forEach
        val pid = line.substring(0, open).toIntOrNull()?.takeIf { it > 0 } ?: return@forEach
        val name = line.substring(open + 2, close).trim()
        if (name.isEmpty()) return@forEach
        val fields = line.substring(close + 1).trim().split(Regex("\\s+"))
        // fields[0] is state (field 3); utime/stime are fields 14/15.
        if (fields.size <= 12) return@forEach
        val userTicks = fields[11].toLongOrNull()?.takeIf { it >= 0L } ?: return@forEach
        val systemTicks = fields[12].toLongOrNull()?.takeIf { it >= 0L } ?: return@forEach
        if (Long.MAX_VALUE - userTicks < systemTicks) return@forEach
        ticks[pid] = userTicks + systemTicks
        names[pid] = name
    }

    val total = totalSystemTicks ?: return null
    if (ticks.isEmpty()) return null
    return ProcCpuSnapshot(total, ticks, names)
}

/**
 * Calculates process CPU use between two snapshots. Result is percent of one
 * logical CPU, so a multi-threaded process may legitimately exceed 100%.
 */
fun calculateProcessCpuUsage(
    before: ProcCpuSnapshot,
    after: ProcCpuSnapshot,
    logicalCpuCount: Int
): List<ProcessCpuUsage> {
    if (logicalCpuCount <= 0) return emptyList()
    val systemDelta = after.totalSystemTicks - before.totalSystemTicks
    if (systemDelta <= 0L) return emptyList()

    return after.processTicksByPid.mapNotNull { (pid, currentTicks) ->
        val previousTicks = before.processTicksByPid[pid] ?: return@mapNotNull null
        val processDelta = currentTicks - previousTicks
        if (processDelta <= 0L) return@mapNotNull null
        val percent = processDelta.toDouble() / systemDelta.toDouble() *
            logicalCpuCount.toDouble() * 100.0
        if (!percent.isFinite() || percent < 0.0) return@mapNotNull null
        ProcessCpuUsage(
            pid = pid,
            name = after.processNamesByPid[pid] ?: before.processNamesByPid[pid] ?: "PID $pid",
            cpuPercent = percent.toFloat()
        )
    }.sortedWith(compareByDescending<ProcessCpuUsage> { it.cpuPercent }.thenBy { it.name })
}
