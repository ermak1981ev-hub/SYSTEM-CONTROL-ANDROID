package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class RootCapabilitiesTest {
    @Test fun confirmedRootEnablesOnlyVerifiedReadOnlyCapabilities() {
        val report = buildRootCapabilityReport(
            rootState = RootAccessState.GRANTED,
            selinuxMode = SelinuxMode.ENFORCING,
            propertyOutput = "15",
            propertyExitCode = 0
        )

        assertEquals(RootCapabilityState.AVAILABLE, report.stateOf(RootCapability.PRIVILEGED_SHELL))
        assertEquals(RootCapabilityState.AVAILABLE, report.stateOf(RootCapability.SELINUX_STATUS))
        assertEquals(RootCapabilityState.AVAILABLE, report.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
    }

    @Test fun missingRootNeverClaimsPrivilegedCapabilities() {
        val report = buildRootCapabilityReport(
            rootState = RootAccessState.NOT_GRANTED,
            selinuxMode = SelinuxMode.ENFORCING,
            propertyOutput = "",
            propertyExitCode = 127
        )

        assertEquals(RootCapabilityState.UNAVAILABLE, report.stateOf(RootCapability.PRIVILEGED_SHELL))
        assertEquals(RootCapabilityState.AVAILABLE, report.stateOf(RootCapability.SELINUX_STATUS))
        assertEquals(RootCapabilityState.UNAVAILABLE, report.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
    }

    @Test fun failedChecksRemainNotCheckedInsteadOfBeingReportedAsUnavailable() {
        val report = buildRootCapabilityReport(
            rootState = RootAccessState.CHECK_FAILED,
            selinuxMode = SelinuxMode.UNKNOWN,
            propertyOutput = null,
            propertyExitCode = null
        )

        assertEquals(RootCapabilityState.NOT_CHECKED, report.stateOf(RootCapability.PRIVILEGED_SHELL))
        assertEquals(RootCapabilityState.NOT_CHECKED, report.stateOf(RootCapability.SELINUX_STATUS))
        assertEquals(RootCapabilityState.NOT_CHECKED, report.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
    }

    @Test fun propertyReadRequiresSuccessfulNonBlankResponse() {
        val empty = buildRootCapabilityReport(
            RootAccessState.GRANTED, SelinuxMode.UNKNOWN, "  ", 0
        )
        val failed = buildRootCapabilityReport(
            RootAccessState.GRANTED, SelinuxMode.UNKNOWN, "15", 1
        )

        assertEquals(RootCapabilityState.UNAVAILABLE, empty.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
        assertEquals(RootCapabilityState.UNAVAILABLE, failed.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
    }

    @Test fun processListParserCountsRowsAndRejectsFailedCommands() {
        val sample = """
            USER PID PPID VSZ RSS WCHAN ADDR S NAME
            root 1 0 1234 456 0 0 S init
            u0_a123 1420 1 2345 678 0 0 S com.example.app
        """.trimIndent()
        assertEquals(2, parseProcessListCount(sample, 0))
        assertEquals(null, parseProcessListCount(sample, 1))
        assertEquals(null, parseProcessListCount("", 0))
        assertEquals(null, parseProcessListCount("ps: inaccessible", 0))
    }

    @Test fun processCountIsIncludedOnlyAfterRootAndSuccessfulProcessRead() {
        val report = buildRootDiagnosticReport(
            identityOutput = "uid=0(root)",
            identityExitCode = 0,
            selinuxOutput = "Enforcing",
            selinuxExitCode = 0,
            buildTags = "release-keys",
            processOutput = "USER PID PPID NAME\nroot 1 0 init",
            processExitCode = 0
        )
        assertEquals(1, report.processCount)
        assertEquals(RootCapabilityState.AVAILABLE,
            report.capabilities.stateOf(RootCapability.PROCESS_LIST_READ))
    }

    @Test fun capabilityLabelsExplainReadOnlyScope() {
        assertEquals("Доступно", rootCapabilityStateLabel(RootCapabilityState.AVAILABLE))
        assertEquals("Недоступно", rootCapabilityStateLabel(RootCapabilityState.UNAVAILABLE))
        assertEquals("Не проверено", rootCapabilityStateLabel(RootCapabilityState.NOT_CHECKED))
        assertEquals("Чтение системных свойств", rootCapabilityLabel(RootCapability.SYSTEM_PROPERTY_READ))
    }
}
