package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceAdvisorTest {
    @Test
    fun highCpuLoadProducesActionableWarning() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = 92,
            totalRamBytes = 8_000,
            availableRamBytes = 4_000,
            totalStorageBytes = 64_000,
            availableStorageBytes = 32_000
        )

        assertEquals(AdviceLevel.WARNING, advice.first().level)
        assertEquals("Высокая нагрузка процессора", advice.first().title)
    }

    @Test
    fun lowAvailableRamExplainsAndroidMemoryManagement() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = 20,
            totalRamBytes = 8_000,
            availableRamBytes = 400,
            totalStorageBytes = 64_000,
            availableStorageBytes = 32_000
        )

        assertTrue(advice.any { it.title == "Мало свободной оперативной памяти" })
        assertTrue(advice.any { it.description.contains("Android управляет памятью автоматически") })
    }

    @Test
    fun lowStorageRecommendsReviewingFiles() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = 20,
            totalRamBytes = 8_000,
            availableRamBytes = 4_000,
            totalStorageBytes = 64_000,
            availableStorageBytes = 3_000
        )

        assertTrue(advice.any { it.title == "Мало свободного места" })
        assertTrue(advice.any { it.description.contains("разделе «Очистка»") })
    }

    @Test
    fun healthyMetricsProduceCalmInformationalAdvice() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = 25,
            totalRamBytes = 8_000,
            availableRamBytes = 2_000,
            totalStorageBytes = 64_000,
            availableStorageBytes = 20_000
        )

        assertEquals(1, advice.size)
        assertEquals(AdviceLevel.INFO, advice.single().level)
    }

    @Test
    fun unavailableMetricsDoNotPretendTheDeviceIsHealthy() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = null,
            totalRamBytes = 0,
            availableRamBytes = 0,
            totalStorageBytes = 0,
            availableStorageBytes = 0
        )

        assertEquals(1, advice.size)
        assertEquals(AdviceLevel.INFO, advice.single().level)
        assertTrue(advice.single().description.contains("недостаточно данных", ignoreCase = true))
    }

    @Test
    fun invalidCpuAndNegativeStorageValuesAreIgnored() {
        val advice = buildPerformanceAdvice(
            cpuUsagePercent = 150,
            totalRamBytes = 8_000,
            availableRamBytes = -1,
            totalStorageBytes = 64_000,
            availableStorageBytes = -1
        )

        assertEquals(1, advice.size)
        assertEquals(AdviceLevel.INFO, advice.single().level)
    }
}
