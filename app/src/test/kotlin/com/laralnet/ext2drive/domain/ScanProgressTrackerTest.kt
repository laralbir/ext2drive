package com.laralnet.ext2drive.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanProgressTrackerTest {

    @Test
    fun `initial state starts at zero percent and zero counters`() {
        val tracker = ScanProgressTracker("NIKON Z50II")
        val initial = tracker.snapshot()

        assertEquals("NIKON Z50II", initial.deviceLabel)
        assertEquals(0, initial.percentage)
        assertEquals(0, initial.filesFound)
        assertEquals(0, initial.foldersScanned)
        assertEquals(1, initial.totalFoldersDiscovered)
        assertEquals(0L, initial.totalBytesFound)
    }

    @Test
    fun `progress increases monotonically across nested directories and caps at 99 until finish`() {
        val tracker = ScanProgressTracker("SD 64GB")
        val percentages = mutableListOf(tracker.snapshot().percentage)

        // Root lists 2 subdirectories (DCIM, MISC) and 1 file
        percentages += tracker.onDirectoryListed("", childDirectoryCount = 2, childFileCount = 1).percentage
        percentages += tracker.onFileDiscovered("readme.txt", 500L).percentage
        percentages += tracker.onDirectoryCompleted("").percentage

        // DCIM lists 1 subdir (100NCZ50) and 0 files
        percentages += tracker.onDirectoryListed("DCIM", childDirectoryCount = 1, childFileCount = 0).percentage
        percentages += tracker.onDirectoryCompleted("DCIM").percentage

        // 100NCZ50 lists 0 subdirs and 2 RAW files
        percentages += tracker.onDirectoryListed("DCIM/100NCZ50", childDirectoryCount = 0, childFileCount = 2).percentage
        percentages += tracker.onFileDiscovered("DCIM/100NCZ50/DSC_0001.NEF", 24_000_000L).percentage
        percentages += tracker.onFileDiscovered("DCIM/100NCZ50/DSC_0002.NEF", 26_000_000L).percentage
        val beforeLastDirDone = tracker.onDirectoryCompleted("DCIM/100NCZ50")
        percentages += beforeLastDirDone.percentage

        // MISC lists 0 subdirs and 1 file
        percentages += tracker.onDirectoryListed("MISC", childDirectoryCount = 0, childFileCount = 1).percentage
        percentages += tracker.onFileDiscovered("MISC/version.txt", 128L).percentage
        val afterMiscDone = tracker.onDirectoryCompleted("MISC")
        percentages += afterMiscDone.percentage

        for (i in 1 until percentages.size) {
            assertTrue(
                "Progress must be monotonic: ${percentages[i - 1]} -> ${percentages[i]}",
                percentages[i] >= percentages[i - 1],
            )
        }
        assertTrue("Pre-finish percentage should stay <= 99, was ${afterMiscDone.percentage}", afterMiscDone.percentage <= 99)

        val finished = tracker.finish()
        assertEquals(100, finished.percentage)
        assertEquals(4, finished.filesFound)
        assertEquals(50_000_628L, finished.totalBytesFound)
        assertEquals(finished.totalFoldersDiscovered, finished.foldersScanned)
    }

    @Test
    fun `empty root directory completes cleanly at 100 percent`() {
        val tracker = ScanProgressTracker("USB VACÍO")
        tracker.onDirectoryListed("", childDirectoryCount = 0, childFileCount = 0)
        tracker.onDirectoryCompleted("")
        val done = tracker.finish()

        assertEquals(100, done.percentage)
        assertEquals(0, done.filesFound)
        assertEquals(0L, done.totalBytesFound)
        assertEquals(1, done.foldersScanned)
    }
}
