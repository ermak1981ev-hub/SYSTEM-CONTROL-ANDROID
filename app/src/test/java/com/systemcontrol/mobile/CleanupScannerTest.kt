package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupScannerTest {
    @Test fun scanResultsExcludeDirectoriesAndUnknownSizes() {
        val results = listOf(
            CleanupFile("movie.mp4", "content://one", 200_000_000L, false, 1L),
            CleanupFile("folder", "content://folder", 0L, true, 1L),
            CleanupFile("unknown.bin", "content://unknown", null, false, 1L),
            CleanupFile("empty.tmp", "content://empty", 0L, false, 1L)
        )
        assertEquals(listOf("movie.mp4"), cleanupCandidates(results).map { it.name })
    }

    @Test fun scanResultsSortLargestFirstAndCalculateSelectedBytes() {
        val results = listOf(
            CleanupFile("small.txt", "content://small", 10L, false, 1L),
            CleanupFile("large.zip", "content://large", 900L, false, 1L),
            CleanupFile("medium.apk", "content://medium", 100L, false, 1L)
        )
        val candidates = cleanupCandidates(results)
        assertEquals(listOf("large.zip", "medium.apk", "small.txt"), candidates.map { it.name })
        assertEquals(910L, selectedCleanupBytes(candidates, setOf("content://large", "content://small")))
    }

    @Test fun cleanupSelectionMustMatchKnownCandidateUris() {
        val candidates = listOf(
            CleanupFile("safe.txt", "content://safe", 20L, false, 1L)
        )
        assertTrue(isSafeCleanupSelection(candidates, setOf("content://safe")))
        assertFalse(isSafeCleanupSelection(candidates, setOf("content://safe", "content://unknown")))
        assertFalse(isSafeCleanupSelection(candidates, emptySet()))
    }

    @Test fun cleanupCandidatesKeepFilesWhenProviderHasNoTimestamp() {
        val results = listOf(
            CleanupFile("provider-file.dat", "content://provider", 64L, false, 0L)
        )
        assertEquals(listOf("provider-file.dat"), cleanupCandidates(results, nowMs = 1_000L).map { it.name })
    }

    @Test fun cleanupCandidatesDoNotIncludeFutureDatedFiles() {
        val results = listOf(
            CleanupFile("future.tmp", "content://future", 20L, false, 2_000L),
            CleanupFile("old.tmp", "content://old", 20L, false, 500L)
        )
        assertEquals(listOf("old.tmp"), cleanupCandidates(results, nowMs = 1_000L).map { it.name })
    }
}
