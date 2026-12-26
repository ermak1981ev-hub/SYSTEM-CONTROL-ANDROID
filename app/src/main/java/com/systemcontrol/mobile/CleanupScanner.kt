package com.systemcontrol.mobile

data class CleanupFile(
    val name: String,
    val uri: String,
    val sizeBytes: Long?,
    val isDirectory: Boolean,
    val lastModifiedMs: Long
)

/** Only concrete, non-empty files with a available, non-future modification time are offered. */
fun cleanupCandidates(files: List<CleanupFile>, nowMs: Long = System.currentTimeMillis()): List<CleanupFile> =
    files.asSequence()
        .filter { !it.isDirectory && (it.sizeBytes ?: 0L) > 0L }
        .filter { it.lastModifiedMs == 0L || it.lastModifiedMs in 1L..nowMs }
        .sortedByDescending { it.sizeBytes ?: 0L }
        .toList()

fun selectedCleanupBytes(candidates: List<CleanupFile>, selectedUris: Set<String>): Long =
    candidates.asSequence()
        .filter { it.uri in selectedUris }
        .sumOf { it.sizeBytes ?: 0L }

fun isSafeCleanupSelection(candidates: List<CleanupFile>, selectedUris: Set<String>): Boolean =
    selectedUris.isNotEmpty() && selectedUris.all { uri -> candidates.any { it.uri == uri } }
