package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class DeveloperAccessTest {
    @Test fun developerOptionsHaveClearRussianStatus() {
        assertEquals("Включён", developerOptionsLabel(true))
        assertEquals("Выключен", developerOptionsLabel(false))
    }

    @Test fun unavailableDeveloperSettingsAreNotReportedAsDisabled() {
        assertEquals("Недоступно", developerOptionsLabel(null))
        assertEquals("Недоступно", debuggingLabel(null))
    }

    @Test fun usbDebuggingIsReportedSeparately() {
        assertEquals("Включена", debuggingLabel(true))
        assertEquals("Выключена", debuggingLabel(false))
    }

    @Test fun unavailableWirelessDebuggingIsNotReportedAsDisabled() {
        assertEquals("Недоступно", wirelessDebuggingLabel(null))
        assertEquals("Включена", wirelessDebuggingLabel(true))
        assertEquals("Выключена", wirelessDebuggingLabel(false))
    }

    @Test fun developerModeDoesNotImplyRoot() {
        assertEquals("ROOT не проверен", rootStatusLabel(RootAccessState.UNKNOWN))
    }

    @Test fun rootRequiresSuccessfulUidZeroResponse() {
        assertEquals(RootAccessState.GRANTED, parseRootIdentity("uid=0(root) gid=0(root)", 0))
        assertEquals(RootAccessState.GRANTED, parseRootIdentity("prefix uid=0(root) gid=0(root)", 0))
        assertEquals(RootAccessState.NOT_GRANTED, parseRootIdentity("uid=1000(app) gid=1000(app)", 0))
        assertEquals(RootAccessState.NOT_GRANTED, parseRootIdentity("uid=2000(shell) gid=2000(shell)", 0))
        assertEquals(RootAccessState.CHECK_FAILED, parseRootIdentity("", 1))
        assertEquals(RootAccessState.CHECK_FAILED, parseRootIdentity("uid=2000(shell)", 124))
    }
    @Test fun selinuxModeIsParsedConservatively() {
        assertEquals(SelinuxMode.ENFORCING, parseSelinuxMode("Enforcing", 0))
        assertEquals(SelinuxMode.PERMISSIVE, parseSelinuxMode("Permissive", 0))
        assertEquals(SelinuxMode.DISABLED, parseSelinuxMode("Disabled", 0))
        assertEquals(SelinuxMode.UNKNOWN, parseSelinuxMode("unknown", 0))
        assertEquals(SelinuxMode.UNKNOWN, parseSelinuxMode("Enforcing", 1))
    }

    @Test fun rootDiagnosticDoesNotClaimRootFromBuildTags() {
        val report = buildRootDiagnosticReport(
            identityOutput = "uid=2000(shell)",
            identityExitCode = 0,
            selinuxOutput = "Enforcing",
            selinuxExitCode = 0,
            buildTags = "test-keys"
        )
        assertEquals(RootAccessState.NOT_GRANTED, report.rootState)
        assertEquals(SelinuxMode.ENFORCING, report.selinuxMode)
        assertEquals("test-keys", report.buildTags)
    }

    @Test fun rootDiagnosticConfirmsOnlyUidZeroAndKeepsUnavailableSelinuxUnknown() {
        val report = buildRootDiagnosticReport(
            identityOutput = "uid=0(root)",
            identityExitCode = 0,
            selinuxOutput = "",
            selinuxExitCode = 127,
            buildTags = null
        )
        assertEquals(RootAccessState.GRANTED, report.rootState)
        assertEquals(SelinuxMode.UNKNOWN, report.selinuxMode)
        assertEquals(null, report.buildTags)
    }

    @Test fun systemPropertyIsNotExposedWithoutConfirmedRoot() {
        val report = buildRootDiagnosticReport(
            identityOutput = "uid=2000(shell)",
            identityExitCode = 0,
            selinuxOutput = "Enforcing",
            selinuxExitCode = 0,
            buildTags = "release-keys",
            propertyOutput = "15",
            propertyExitCode = 0
        )
        assertEquals(null, report.systemAndroidVersion)
        assertEquals(RootCapabilityState.UNAVAILABLE,
            report.capabilities.stateOf(RootCapability.SYSTEM_PROPERTY_READ))
    }

    @Test fun diagnosticLabelsExplainBuildAndSelinuxStates() {
        assertEquals("Enforcing · защита активна", selinuxModeLabel(SelinuxMode.ENFORCING))
        assertEquals("Permissive · нарушения регистрируются без блокировки", selinuxModeLabel(SelinuxMode.PERMISSIVE))
        assertEquals("Disabled · SELinux отключён", selinuxModeLabel(SelinuxMode.DISABLED))
        assertEquals("Недоступно", selinuxModeLabel(SelinuxMode.UNKNOWN))
        assertEquals("release-keys · релизная сборка", buildTagsLabel("release-keys"))
        assertEquals("test-keys · тестовая сборка", buildTagsLabel("test-keys"))
        assertEquals("Недоступны", buildTagsLabel(null))
    }

}
