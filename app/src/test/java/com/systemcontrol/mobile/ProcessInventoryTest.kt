package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcessInventoryTest {
    @Test fun parsesPidRssAndProcessNameUsingHeaderColumns() {
        val output = """
            USER PID PPID VSZ RSS WCHAN ADDR S NAME
            root 1 0 1234 456 0 0 S init
            u0_a123 1420 1 2345 678 0 0 S com.example.app
        """.trimIndent()

        assertEquals(
            listOf(
                ProcessMemoryEntry(1, "init", 456),
                ProcessMemoryEntry(1420, "com.example.app", 678)
            ),
            parseProcessMemorySnapshot(output, 0)
        )
    }

    @Test fun supportsPidFirstHeaderAndNamesContainingSpaces() {
        val output = """
            PID USER RSS NAME
            10 root 2048 system server
            11 shell 512 sh
        """.trimIndent()

        assertEquals(
            listOf(
                ProcessMemoryEntry(10, "system server", 2048),
                ProcessMemoryEntry(11, "sh", 512)
            ),
            parseProcessMemorySnapshot(output, 0)
        )
    }

    @Test fun rejectsMissingColumnsFailedCommandsAndMalformedRows() {
        assertNull(parseProcessMemorySnapshot("ps: inaccessible", 0))
        assertNull(parseProcessMemorySnapshot("PID USER NAME\n10 root init", 0))
        assertNull(parseProcessMemorySnapshot("PID RSS NAME\nnot-a-pid 100 init", 0))
        assertNull(parseProcessMemorySnapshot("PID RSS NAME\n10 100 init", 1))
    }

    @Test fun rootReportIncludesTopMemoryProcessesOnlyAfterConfirmedRoot() {
        val output = "PID USER RSS NAME\\n10 root 100 init\\n11 shell 900 system_server"
        val granted = buildRootDiagnosticReport(
            identityOutput = "uid=0(root)", identityExitCode = 0,
            selinuxOutput = "Enforcing", selinuxExitCode = 0, buildTags = "release-keys",
            processOutput = output, processExitCode = 0
        )
        val denied = buildRootDiagnosticReport(
            identityOutput = "uid=2000(shell)", identityExitCode = 0,
            selinuxOutput = "Enforcing", selinuxExitCode = 0, buildTags = "release-keys",
            processOutput = output, processExitCode = 0
        )

        assertEquals(listOf("system_server", "init"), granted.topMemoryProcesses.map { it.name })
        assertEquals(1000L, granted.totalProcessRssKb)
        assertEquals(emptyList<ProcessMemoryEntry>(), denied.topMemoryProcesses)
        assertEquals(null, denied.totalProcessRssKb)
    }

    @Test fun processMemoryTotalUsesLongArithmetic() {
        val entries = listOf(
            ProcessMemoryEntry(1, "one", Int.MAX_VALUE),
            ProcessMemoryEntry(2, "two", Int.MAX_VALUE)
        )
        assertEquals(Int.MAX_VALUE.toLong() * 2L, totalProcessRssKb(entries))
    }
}
