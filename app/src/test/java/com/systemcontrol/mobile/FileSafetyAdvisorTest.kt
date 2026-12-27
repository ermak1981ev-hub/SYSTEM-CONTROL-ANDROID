package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSafetyAdvisorTest {
    @Test
    fun backupArchivesAreNeverMarkedSafeForAutomaticDeletion() {
        val advice = analyzeFileSafety(CleanupFile("phone_backup.zip", "content://backup", 500L, false, 10L))
        assertEquals(FileSafetyLevel.REVIEW, advice.level)
        assertTrue(advice.purpose.contains("резервн", ignoreCase = true))
        assertTrue(advice.deletionConsequence.contains("потер", ignoreCase = true))
        assertFalse(advice.safeForAutomaticDeletion)
    }

    @Test
    fun installerDeletionDoesNotClaimThatInstalledAppWillBeRemoved() {
        val advice = analyzeFileSafety(CleanupFile("setup.apk", "content://apk", 500L, false, 10L))
        assertEquals(FileSafetyLevel.REVIEW, advice.level)
        assertTrue(advice.deletionConsequence.contains("установленное приложение останется", ignoreCase = true))
        assertFalse(advice.safeForAutomaticDeletion)
    }

    @Test
    fun oldTemporaryFragmentsCanBeCandidatesButAreNotDeletedWithoutReview() {
        val advice = analyzeFileSafety(CleanupFile("download.part", "content://part", 500L, false, 10L))
        assertEquals(FileSafetyLevel.CANDIDATE, advice.level)
        assertTrue(advice.purpose.contains("незаверш", ignoreCase = true))
        assertFalse(advice.safeForAutomaticDeletion)
    }

    @Test
    fun everySafetyLevelHasAPlainRussianLabel() {
        assertEquals("Можно рассмотреть", fileSafetyLevelTitle(FileSafetyLevel.CANDIDATE))
        assertEquals("Нужна проверка", fileSafetyLevelTitle(FileSafetyLevel.REVIEW))
        assertEquals("Не удалять", fileSafetyLevelTitle(FileSafetyLevel.PROTECTED))
        assertEquals("Назначение неизвестно", fileSafetyLevelTitle(FileSafetyLevel.UNKNOWN))
    }

    @Test
    fun unknownFilesAreTreatedAsUnknownAndProtected() {
        val advice = analyzeFileSafety(CleanupFile("mystery.xyz", "content://unknown", 500L, false, 10L))
        assertEquals(FileSafetyLevel.UNKNOWN, advice.level)
        assertTrue(advice.deletionConsequence.contains("неизвест", ignoreCase = true))
        assertFalse(advice.safeForAutomaticDeletion)
    }
}
