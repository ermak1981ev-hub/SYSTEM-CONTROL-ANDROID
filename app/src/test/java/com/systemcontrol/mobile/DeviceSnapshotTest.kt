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
}
