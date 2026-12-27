package com.systemcontrol.mobile

enum class FileSafetyLevel { CANDIDATE, REVIEW, PROTECTED, UNKNOWN }

data class FileSafetyAdvice(
    val level: FileSafetyLevel,
    val purpose: String,
    val deletionConsequence: String,
    val recommendation: String,
    val safeForAutomaticDeletion: Boolean = false
)

/**
 * Conservative, extension-based guidance only. File names cannot prove ownership,
 * whether a backup is the only copy, or whether another app is using a file.
 */
fun analyzeFileSafety(file: CleanupFile): FileSafetyAdvice {
    val extension = file.name.substringAfterLast('.', "").lowercase()
    return when (extension) {
        "tmp", "temp", "part", "crdownload", "download" -> FileSafetyAdvice(
            level = FileSafetyLevel.CANDIDATE,
            purpose = "Похоже на временный файл или фрагмент незавершённой загрузки.",
            deletionConsequence = "Если загрузка ещё продолжается или приложение использует файл, операция может прерваться или данные окажутся неполными.",
            recommendation = "Проверьте дату изменения и убедитесь, что загрузка завершена или отменена. Удалять только после проверки."
        )
        "zip", "rar", "7z", "tar", "gz", "ab" -> FileSafetyAdvice(
            level = FileSafetyLevel.REVIEW,
            purpose = "Архив. Внутри могут находиться документы, фотографии или резервная копия данных.",
            deletionConsequence = "Удаление уничтожит сам архив. Если это единственная резервная копия, данные могут быть потеряны без возможности восстановления.",
            recommendation = "Сначала проверьте содержимое архива и наличие другой копии. Не включать в автоматическую очистку."
        )
        "bak", "backup", "old" -> FileSafetyAdvice(
            level = FileSafetyLevel.PROTECTED,
            purpose = "Возможная резервная копия или предыдущая версия файла.",
            deletionConsequence = "Можно потерять возможность восстановить прежние данные или настройки.",
            recommendation = "Оставить до выяснения происхождения и проверки других копий."
        )
        "apk", "apks", "xapk" -> FileSafetyAdvice(
            level = FileSafetyLevel.REVIEW,
            purpose = "Установочный пакет Android-приложения.",
            deletionConsequence = "Удалится установочный файл; уже установленное приложение останется на телефоне. Повторно установить его из этого файла уже не получится.",
            recommendation = "Удаляйте только если установочный пакет больше не нужен и его можно скачать заново."
        )
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "mp4", "mkv", "mov",
        "mp3", "m4a", "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt" -> FileSafetyAdvice(
            level = FileSafetyLevel.PROTECTED,
            purpose = "Пользовательский медиафайл или документ.",
            deletionConsequence = "Фотография, видео, аудио или документ будут удалены. Если копии нет, восстановление может быть невозможно.",
            recommendation = "Не удалять автоматически. Откройте файл и проверьте, нужна ли резервная копия."
        )
        else -> FileSafetyAdvice(
            level = FileSafetyLevel.UNKNOWN,
            purpose = "Назначение файла по имени и расширению определить не удалось.",
            deletionConsequence = "Неизвестно, какие приложения или данные зависят от этого файла. Удаление может нарушить работу приложения или привести к потере данных.",
            recommendation = "Оставить без изменений до дополнительной проверки расположения, источника и содержимого."
        )
    }
}

fun fileSafetyLevelTitle(level: FileSafetyLevel): String = when (level) {
    FileSafetyLevel.CANDIDATE -> "Можно рассмотреть"
    FileSafetyLevel.REVIEW -> "Нужна проверка"
    FileSafetyLevel.PROTECTED -> "Не удалять"
    FileSafetyLevel.UNKNOWN -> "Назначение неизвестно"
}
