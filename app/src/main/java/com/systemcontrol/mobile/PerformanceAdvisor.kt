package com.systemcontrol.mobile

enum class AdviceLevel { INFO, WARNING }

data class PerformanceAdvice(
    val title: String,
    val description: String,
    val level: AdviceLevel
)

/**
 * Produces conservative recommendations from public device-wide metrics.
 * It does not claim to identify individual apps or to clean other apps' RAM.
 */
fun buildPerformanceAdvice(
    cpuUsagePercent: Int?,
    totalRamBytes: Long,
    availableRamBytes: Long,
    totalStorageBytes: Long,
    availableStorageBytes: Long
): List<PerformanceAdvice> {
    val advice = mutableListOf<PerformanceAdvice>()
    var hasAnyMetric = false

    val validCpu = cpuUsagePercent?.takeIf { it in 0..100 }
    if (validCpu != null) {
        hasAnyMetric = true
        if (validCpu >= 85) {
            advice += PerformanceAdvice(
                title = "Высокая нагрузка процессора",
                description = "Процессор сейчас сильно загружен. Проверьте открытые приложения и закройте зависшее приложение обычным способом.",
                level = AdviceLevel.WARNING
            )
        }
    }

    val freeRamPercent = if (totalRamBytes > 0L && availableRamBytes >= 0L) {
        hasAnyMetric = true
        (availableRamBytes.coerceAtMost(totalRamBytes).toDouble() / totalRamBytes.toDouble()) * 100.0
    } else {
        null
    }
    if (freeRamPercent != null && freeRamPercent <= 10.0) {
        advice += PerformanceAdvice(
            title = "Мало свободной оперативной памяти",
            description = "Android управляет памятью автоматически. Принудительное закрытие всех фоновых приложений часто только замедляет их повторный запуск. Закройте только ненужные или зависшие приложения.",
            level = AdviceLevel.WARNING
        )
    }

    val freeStoragePercent = if (totalStorageBytes > 0L && availableStorageBytes >= 0L) {
        hasAnyMetric = true
        (availableStorageBytes.coerceAtMost(totalStorageBytes).toDouble() / totalStorageBytes.toDouble()) * 100.0
    } else {
        null
    }
    if (freeStoragePercent != null && freeStoragePercent <= 10.0) {
        advice += PerformanceAdvice(
            title = "Мало свободного места",
            description = "Проверьте крупные и ненужные файлы в разделе «Очистка». Перед удалением просмотрите список и не трогайте неизвестные системные данные.",
            level = AdviceLevel.WARNING
        )
    }

    if (advice.isNotEmpty()) return advice
    return listOf(
        if (hasAnyMetric) {
            PerformanceAdvice(
                title = "Критических ограничений не обнаружено",
                description = "По доступным показателям сейчас нет явных признаков высокой нагрузки или нехватки памяти.",
                level = AdviceLevel.INFO
            )
        } else {
            PerformanceAdvice(
                title = "Недостаточно данных для оценки",
                description = "Недостаточно данных: Android пока не предоставил показатели, необходимые для рекомендаций.",
                level = AdviceLevel.INFO
            )
        }
    )
}
