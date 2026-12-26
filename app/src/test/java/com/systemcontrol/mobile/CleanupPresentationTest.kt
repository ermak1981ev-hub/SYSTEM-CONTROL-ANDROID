package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupPresentationTest {
    @Test fun filesAreGroupedIntoFriendlyCategories() {
        assertEquals(CleanupCategory.PHOTOS, cleanupCategory("holiday.JPG"))
        assertEquals(CleanupCategory.VIDEOS, cleanupCategory("clip.mp4"))
        assertEquals(CleanupCategory.MUSIC, cleanupCategory("song.mp3"))
        assertEquals(CleanupCategory.DOCUMENTS, cleanupCategory("report.pdf"))
        assertEquals(CleanupCategory.INSTALLERS, cleanupCategory("app.apk"))
        assertEquals(CleanupCategory.ARCHIVES, cleanupCategory("backup.zip"))
        assertEquals(CleanupCategory.OTHER, cleanupCategory("unknown.xyz"))
    }

    @Test fun automaticSuggestionsOnlyIncludeOldTemporaryFiles() {
        val now = 20L * 24 * 60 * 60 * 1000
        val oldTemp = CleanupFile("old.tmp", "content://old", 100L, false, now - 10L * 24 * 60 * 60 * 1000)
        val recentTemp = CleanupFile("recent.tmp", "content://recent", 100L, false, now - 2L * 24 * 60 * 60 * 1000)
        val oldPhoto = CleanupFile("photo.jpg", "content://photo", 100L, false, now - 30L * 24 * 60 * 60 * 1000)
        val unknownDate = CleanupFile("unknown.temp", "content://unknown", 100L, false, 0L)

        assertEquals(setOf("content://old"), recommendedCleanupUris(listOf(oldTemp, recentTemp, oldPhoto, unknownDate), now))
    }

    @Test fun personalFilesAreNeverMarkedForAutomaticCleanup() {
        val now = 30L * 24 * 60 * 60 * 1000
        val personal = listOf("photo.jpg", "video.mp4", "song.mp3", "document.pdf", "archive.zip", "installer.apk")
            .mapIndexed { index, name ->
                CleanupFile(name, "content://$index", 100L, false, now - 20L * 24 * 60 * 60 * 1000)
            }
        assertTrue(recommendedCleanupUris(personal, now).isEmpty())
        assertFalse(cleanupCategory("photo.jpg") == CleanupCategory.OTHER)
    }
}
