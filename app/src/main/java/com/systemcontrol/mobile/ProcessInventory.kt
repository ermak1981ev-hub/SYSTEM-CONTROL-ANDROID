package com.systemcontrol.mobile

data class ProcessMemoryEntry(
    val pid: Int,
    val name: String,
    val residentMemoryKb: Int
)

/**
 * Parses a read-only Android "ps -A" snapshot using its own header.
 * Column positions are never assumed: devices differ in ps output layout.
 * Returns null when the command or required columns cannot be verified.
 */
fun parseProcessMemorySnapshot(output: String, exitCode: Int): List<ProcessMemoryEntry>? {
    if (exitCode != 0 || output.isBlank()) return null

    val lines = output.lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toList()
    if (lines.isEmpty()) return null

    val headerIndex = lines.indexOfFirst { line ->
        val columns = line.split(Regex("\\s+"))
        columns.any { it.equals("PID", ignoreCase = true) } &&
            columns.any { it.equals("RSS", ignoreCase = true) } &&
            (columns.any { it.equals("NAME", ignoreCase = true) } ||
                columns.any { it.equals("CMD", ignoreCase = true) } ||
                columns.any { it.equals("ARGS", ignoreCase = true) })
    }
    if (headerIndex < 0) return null

    val header = lines[headerIndex].split(Regex("\\s+"))
    val pidIndex = header.indexOfFirst { it.equals("PID", ignoreCase = true) }
    val rssIndex = header.indexOfFirst { it.equals("RSS", ignoreCase = true) }
    val nameIndex = listOf("NAME", "CMD", "ARGS")
        .map { name -> header.indexOfFirst { it.equals(name, ignoreCase = true) } }
        .firstOrNull { it >= 0 } ?: return null

    val entries = lines.drop(headerIndex + 1).mapNotNull { line ->
        val columns = line.split(Regex("\\s+"))
        val requiredIndex = maxOf(pidIndex, rssIndex, nameIndex)
        if (columns.size <= requiredIndex) return@mapNotNull null

        val pid = columns[pidIndex].toIntOrNull()
            ?.takeIf { it > 0 } ?: return@mapNotNull null
        val rss = columns[rssIndex].toIntOrNull()
            ?.takeIf { it >= 0 } ?: return@mapNotNull null
        val name = columns.drop(nameIndex).joinToString(" ").trim()
            .takeIf { it.isNotEmpty() } ?: return@mapNotNull null

        ProcessMemoryEntry(pid, name, rss)
    }

    return entries.takeIf { it.isNotEmpty() }
}

fun totalProcessRssKb(entries: List<ProcessMemoryEntry>): Long =
    entries.sumOf { it.residentMemoryKb.toLong() }
