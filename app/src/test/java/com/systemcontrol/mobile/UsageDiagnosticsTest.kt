package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageDiagnosticsTest {
    @Test fun aggregatesRepeatedPackageBucketsAndSortsByForegroundTime() {
        val result = summarizeAppUsage(
            listOf(
                AppUsageSample("com.alpha", 60_000L, 100L),
                AppUsageSample("com.beta", 180_000L, 200L),
                AppUsageSample("com.alpha", 90_000L, 300L)
            )
        )

        assertEquals(listOf("com.beta", "com.alpha"), result.map { it.packageName })
        assertEquals(180_000L, result.first().foregroundTimeMs)
        assertEquals(200L, result.first().lastUsedTimeMs)
        assertEquals(150_000L, result.last().foregroundTimeMs)
        assertEquals(300L, result.last().lastUsedTimeMs)
    }

    @Test fun ignoresInvalidEntriesAndCapsResults() {
        val samples = (1..8).map {
            AppUsageSample("pkg.$it", it * 1000L, it * 100L)
        } + listOf(
            AppUsageSample("", 5000L, 500L),
            AppUsageSample("bad.negative", -1L, 1L)
        )

        val result = summarizeAppUsage(samples, maxEntries = 3)
        assertEquals(3, result.size)
        assertEquals("pkg.8", result.first().packageName)
        assertTrue(result.all { it.foregroundTimeMs > 0L })
    }

    @Test fun formatsUsageDurationWithoutInventingMissingValues() {
        assertEquals("Недоступно", formatUsageDuration(null))
        assertEquals("0 мин", formatUsageDuration(0L))
        assertEquals("1 ч 5 мин", formatUsageDuration(3_900_000L))
        assertEquals("2 мин", formatUsageDuration(120_000L))
    }
}
