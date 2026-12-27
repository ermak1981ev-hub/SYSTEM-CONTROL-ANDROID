package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class RootOperationPolicyTest {
    @Test fun readOnlyDiagnosticsAreAllowedWithoutRoot() {
        val decision = evaluateRootOperation(
            operation = RootOperation.READ_SYSTEM_DIAGNOSTICS,
            rootState = RootAccessState.NOT_GRANTED,
            userConfirmed = false
        )
        assertEquals(RootOperationDecision.ALLOWED_READ_ONLY, decision)
    }

    @Test fun modifyingOperationAlwaysRequiresExplicitConfirmation() {
        val withoutConfirmation = evaluateRootOperation(
            RootOperation.CLEAR_APPLICATION_CACHE,
            RootAccessState.GRANTED,
            userConfirmed = false
        )
        val withConfirmation = evaluateRootOperation(
            RootOperation.CLEAR_APPLICATION_CACHE,
            RootAccessState.GRANTED,
            userConfirmed = true
        )
        assertEquals(RootOperationDecision.REQUIRES_CONFIRMATION, withoutConfirmation)
        assertEquals(RootOperationDecision.REQUIRES_REVIEW, withConfirmation)
    }

    @Test fun blockedSystemChangesCannotBeAuthorizedByConfirmation() {
        val decision = evaluateRootOperation(
            RootOperation.CHANGE_SELINUX_POLICY,
            RootAccessState.GRANTED,
            userConfirmed = true
        )
        assertEquals(RootOperationDecision.BLOCKED_UNSUPPORTED, decision)
    }

    @Test fun criticalSystemChangesStayBlockedEvenWhenRootIsUnavailable() {
        val decision = evaluateRootOperation(
            RootOperation.CHANGE_SELINUX_POLICY,
            RootAccessState.NOT_GRANTED,
            userConfirmed = false
        )
        assertEquals(RootOperationDecision.BLOCKED_UNSUPPORTED, decision)
    }

    @Test fun rootDependentOperationDoesNotRunWithoutConfirmedRoot() {
        val denied = evaluateRootOperation(
            RootOperation.READ_PRIVILEGED_PROCESS_DETAILS,
            RootAccessState.NOT_GRANTED,
            userConfirmed = false
        )
        val unknown = evaluateRootOperation(
            RootOperation.READ_PRIVILEGED_PROCESS_DETAILS,
            RootAccessState.CHECK_FAILED,
            userConfirmed = false
        )
        assertEquals(RootOperationDecision.REQUIRES_ROOT, denied)
        assertEquals(RootOperationDecision.REQUIRES_ROOT, unknown)
    }

    @Test fun operationMetadataExplainsRiskAndScope() {
        assertEquals(RootOperationRisk.LOW, RootOperation.READ_SYSTEM_DIAGNOSTICS.risk)
        assertEquals(RootOperationRisk.MEDIUM, RootOperation.CLEAR_APPLICATION_CACHE.risk)
        assertEquals(RootOperationRisk.CRITICAL, RootOperation.CHANGE_SELINUX_POLICY.risk)
        assertEquals(false, RootOperation.CHANGE_SELINUX_POLICY.isImplemented)
    }
}
