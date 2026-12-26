package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceSnapshotTest {
    @Test fun percentageIsCalculatedAndBounded() {
        assertEquals(50, percent(50, 100))
        assertEquals(100, percent(150, 100))
        assertEquals(0, percent(-5, 100))
    }
    @Test fun percentageRejectsZeroTotal() { assertNull(percent(10, 0)) }
    @Test fun bytesAreFormattedInRussianUnits() { assertEquals("1,0 КБ", formatBytes(1024)) }
    @Test fun negativeBytesAreUnavailable() { assertEquals("Недоступно", formatBytes(-1)) }
    @Test fun memoryUsageIsCalculatedFromAvailableMemory() {
        assertEquals(75, usedPercent(8_000, 2_000))
        assertEquals(100, usedPercent(8_000, 0))
        assertEquals(0, usedPercent(8_000, 9_000))
    }
    @Test fun memoryUsageRejectsUnknownTotal() { assertNull(usedPercent(0, 0)) }
    @Test fun cpuUsageIsCalculatedFromCounterDeltas() {
        val before = CpuTimes(100, 20, 30, 50)
        val after = CpuTimes(150, 30, 40, 80)
        assertEquals(70, cpuUsagePercent(before, after))
    }
    @Test fun cpuUsageRejectsMissingOrUnchangedSamples() {
        val sample = CpuTimes(100, 20, 30, 50)
        assertNull(cpuUsagePercent(null, sample))
        assertNull(cpuUsagePercent(sample, sample))
    }
    @Test fun batteryDrainRateUsesElapsedTimeAndOnlyReportsDischarge() {
        val before = BatteryDrainSample(80, 0L)
        val after = BatteryDrainSample(78, 3_600_000L)
        assertEquals(2.0, batteryDrainPercentPerHour(before, after)!!, 0.001)
    }
    @Test fun batteryDrainRateRejectsShortIntervalsAndCharging() {
        assertNull(batteryDrainPercentPerHour(BatteryDrainSample(80, 0L), BatteryDrainSample(79, 30_000L)))
        assertNull(batteryDrainPercentPerHour(BatteryDrainSample(78, 0L), BatteryDrainSample(80, 3_600_000L)))
    }
    @Test fun batteryCurrentAndChargeAreFormatted() {
        assertEquals("−450 мА", formatBatteryCurrent(-450_000))
        assertEquals("3200 мА·ч", formatChargeCounter(3_200_000))
        assertEquals("Недоступно", formatBatteryCurrent(null))
        assertEquals("Недоступно", formatChargeCounter(null))
    }
    @Test fun batteryPowerIsCalculatedOnlyFromValidReadings() {
        assertEquals(1_800.0, batteryPowerMilliWatts(-500_000, 3_600)!!, 0.1)
        assertNull(batteryPowerMilliWatts(null, 3_600))
        assertNull(batteryPowerMilliWatts(500_000, null))
    }
    @Test fun batteryHealthIsMappedToRussianLabels() {
        assertEquals("Норма", batteryHealthLabel(2))
        assertEquals("Перегрев", batteryHealthLabel(3))
        assertEquals("Неизвестно", batteryHealthLabel(-1))
    }
    @Test fun cpuStatLineIsParsedSafely() {
        assertEquals(CpuTimes(100, 20, 48, 58), parseCpuStatLine("cpu 100 20 30 50 5 6 7 8"))
        assertNull(parseCpuStatLine("cpu invalid"))
    }

    @Test fun batteryHistoryNeedsThreeSamplesAndFiveMinutes() {
        val shortHistory = listOf(
            BatteryHistorySample(0L, 90, -300_000, 3_900),
            BatteryHistorySample(60_000L, 89, -300_000, 3_890)
        )
        assertNull(analyzeBatteryDrain(shortHistory))
        val tooShort = listOf(
            BatteryHistorySample(0L, 90, -300_000, 3_900),
            BatteryHistorySample(60_000L, 89, -300_000, 3_890),
            BatteryHistorySample(120_000L, 88, -300_000, 3_880)
        )
        assertNull(analyzeBatteryDrain(tooShort))
    }

    @Test fun batteryHistoryCalculatesRateAndFlagsHighDrain() {
        val history = listOf(
            BatteryHistorySample(0L, 90, -400_000, 3_900),
            BatteryHistorySample(300_000L, 89, -420_000, 3_890),
            BatteryHistorySample(600_000L, 88, -430_000, 3_880)
        )
        val result = analyzeBatteryDrain(history)!!
        assertEquals(12.0, result.ratePercentPerHour, 0.001)
        assertEquals(BatteryDrainStatus.HIGH_DRAIN, result.status)
    }

    @Test fun batteryHistoryDoesNotFlagNormalDrainOrCharging() {
        val normal = listOf(
            BatteryHistorySample(0L, 80, -100_000, 3_900),
            BatteryHistorySample(900_000L, 80, -100_000, 3_890),
            BatteryHistorySample(1_800_000L, 79, -100_000, 3_880)
        )
        assertEquals(BatteryDrainStatus.NORMAL, analyzeBatteryDrain(normal)!!.status)
        val charging = listOf(
            BatteryHistorySample(0L, 70, 300_000, 3_800),
            BatteryHistorySample(300_000L, 71, 300_000, 3_900),
            BatteryHistorySample(600_000L, 72, 300_000, 4_000)
        )
        assertEquals(BatteryDrainStatus.CHARGING, analyzeBatteryDrain(charging)!!.status)
    }

    @Test fun batteryHistoryRejectsInvalidOrOutOfOrderSamples() {
        assertNull(analyzeBatteryDrain(listOf(
            BatteryHistorySample(0L, 80, null, null),
            BatteryHistorySample(300_000L, 79, null, null),
            BatteryHistorySample(600_000L, 101, null, null)
        )))
        assertNull(analyzeBatteryDrain(listOf(
            BatteryHistorySample(0L, 80, null, null),
            BatteryHistorySample(600_000L, 79, null, null),
            BatteryHistorySample(300_000L, 78, null, null)
        )))
    }


    @Test fun batteryHistoryUsesMedianTrendInsteadOfOneNoisyReading() {
        val noisy = listOf(
            BatteryHistorySample(1_000L, 80, null, null),
            BatteryHistorySample(301_000L, 80, null, null),
            BatteryHistorySample(601_000L, 80, null, null),
            BatteryHistorySample(901_000L, 70, null, null),
            BatteryHistorySample(1_201_000L, 79, null, null),
            BatteryHistorySample(1_501_000L, 79, null, null),
            BatteryHistorySample(1_801_000L, 79, null, null)
        )
        val result = analyzeBatteryDrain(noisy)!!
        assertEquals(2.4, result.ratePercentPerHour, 0.001)
        assertEquals(BatteryDrainStatus.NORMAL, result.status)
    }

    @Test fun batteryHistoryUsesTrendAcrossAllSamples() {
        val history = listOf(
            BatteryHistorySample(1_000L, 90, null, null),
            BatteryHistorySample(301_000L, 89, null, null),
            BatteryHistorySample(601_000L, 88, null, null),
            BatteryHistorySample(901_000L, 87, null, null)
        )
        val result = analyzeBatteryDrain(history)!!
        assertEquals(12.0, result.ratePercentPerHour, 0.001)
        assertEquals(BatteryDrainStatus.HIGH_DRAIN, result.status)
    }

    @Test fun batteryHistoryCodecRoundTripsOptionalSensorValues() {
        val samples = listOf(
            BatteryHistorySample(1_000L, 90, -320_000, 3_900),
            BatteryHistorySample(2_000L, 89, null, null)
        )
        assertEquals(samples, decodeBatteryHistory(encodeBatteryHistory(samples)))
    }

    @Test fun batteryHistoryCodecSkipsMalformedRowsAndKeepsNewestSamples() {
        val encoded = listOf(
            "1000,90,-300000,3900",
            "broken,row",
            "2000,89,,",
            "3000,101,-300000,3900",
            "4000,88,-250000,3850"
        ).joinToString("\n")
        assertEquals(
            listOf(
                BatteryHistorySample(1_000L, 90, -300_000, 3_900),
                BatteryHistorySample(2_000L, 89, null, null),
                BatteryHistorySample(4_000L, 88, -250_000, 3_850)
            ),
            decodeBatteryHistory(encoded)
        )
    }

    @Test fun batteryHistoryCodecLimitsStoredHistoryToNewestEntries() {
        val samples = (1..305).map {
            BatteryHistorySample(it * 1_000L, it % 101, null, null)
        }
        val restored = decodeBatteryHistory(encodeBatteryHistory(samples))
        assertEquals(300, restored.size)
        assertEquals(6_000L, restored.first().timestampMs)
        assertEquals(305_000L, restored.last().timestampMs)
    }


    @Test fun batteryPercentPrefersBatteryManagerCapacityOverBroadcastWhenTheyDisagree() {
        assertEquals(88, resolveBatteryPercent(67, 88))
    }

    @Test fun batteryPercentFallsBackToValidBroadcastWhenCapacityIsUnavailable() {
        assertEquals(67, resolveBatteryPercent(67, Int.MIN_VALUE))
        assertEquals(67, resolveBatteryPercent(67, -1))
    }

    @Test fun batteryPercentRejectsInvalidValuesFromBothSources() {
        assertNull(resolveBatteryPercent(101, 120))
        assertNull(resolveBatteryPercent(-1, Int.MIN_VALUE))
    }


    @Test fun appNavigationHasFiveClearSectionsInExpectedOrder() {
        assertEquals(
            listOf("Главная", "Очистка", "Ускорение", "Батарея", "Инструменты"),
            AppSection.values().map { it.title }
        )
    }
}
