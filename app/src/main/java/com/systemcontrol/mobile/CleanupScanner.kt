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


enum class CleanupCategory(val title: String) {
    PHOTOS("Фотографии"),
    VIDEOS("Видео"),
    MUSIC("Музыка и аудио"),
    DOCUMENTS("Документы"),
    INSTALLERS("Установочные файлы"),
    ARCHIVES("Архивы"),
    OTHER("Другие файлы")
}

fun cleanupCategory(fileName: String): CleanupCategory = when (fileName.substringAfterLast('.', "").lowercase()) {
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif" -> CleanupCategory.PHOTOS
    "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v" -> CleanupCategory.VIDEOS
    "mp3", "m4a", "aac", "wav", "ogg", "flac", "opus" -> CleanupCategory.MUSIC
    "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "rtf", "csv" -> CleanupCategory.DOCUMENTS
    "apk", "apks", "xapk" -> CleanupCategory.INSTALLERS
    "zip", "rar", "7z", "tar", "gz" -> CleanupCategory.ARCHIVES
    else -> CleanupCategory.OTHER
}

/**
 * Only stale temporary download fragments are suggested. This is a review list,
 * never an instruction to delete personal files automatically.
 */
fun recommendedCleanupUris(
    candidates: List<CleanupFile>,
    nowMs: Long = System.currentTimeMillis()
): Set<String> {
    val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
    val temporaryExtensions = setOf("tmp", "temp", "part", "crdownload", "download")
    return candidates.asSequence()
        .filter { !it.isDirectory && (it.sizeBytes ?: 0L) > 0L }
        .filter { it.lastModifiedMs > 0L && it.lastModifiedMs <= nowMs - sevenDaysMs }
        .filter { it.name.substringAfterLast('.', "").lowercase() in temporaryExtensions }
        .map { it.uri }
        .toSet()
}
