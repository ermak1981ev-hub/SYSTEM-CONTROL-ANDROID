package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcessCpuDiagnosticsTest {
    @Test fun parsesSystemAndProcessCpuCountersIncludingNamesWithSpaces() {
        val output = """
            cpu 100 0 50 850 0 0 0 0 0 0
            42 (system server) S 1 1 1 0 0 0 0 0 0 0 120 30 0 0 0 0 0 0 0 0
            43 (com.example.app) S 1 1 1 0 0 0 0 0 0 0 40 10 0 0 0 0 0 0 0 0
        """.trimIndent()
        val snapshot = parseProcCpuSnapshot(output)
        assertEquals(1000L, snapshot?.totalSystemTicks)
        assertEquals(150L, snapshot?.processTicksByPid?.get(42))
        assertEquals(50L, snapshot?.processTicksByPid?.get(43))
        assertEquals("system server", snapshot?.processNamesByPid?.get(42))
    }

    @Test fun calculatesPerCoreCpuPercentFromTwoSnapshots() {
        val before = ProcCpuSnapshot(1000L, mapOf(42 to 100L), mapOf(42 to "system_server"))
        val after = ProcCpuSnapshot(2000L, mapOf(42 to 150L), mapOf(42 to "system_server"))
        val result = calculateProcessCpuUsage(before, after, 1)
        assertEquals(5f, result.single().cpuPercent, 0.001f)
    }

    @Test fun ignoresNewProcessesAndRejectsInvalidCounterIntervals() {
        val before = ProcCpuSnapshot(1000L, mapOf(42 to 100L), mapOf(42 to "old"))
        val after = ProcCpuSnapshot(1000L, mapOf(42 to 150L, 43 to 10L), mapOf(42 to "new", 43 to "new"))
        assertEquals(emptyList<ProcessCpuUsage>(), calculateProcessCpuUsage(before, after, 4))
        assertNull(parseProcCpuSnapshot("not proc data"))
    }
}
