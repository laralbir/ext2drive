package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.ScanProgress

/**
 * Tracks monotonic folder-traversal progress while analyzing external storage (SAF or simulated).
 * Keeps percentage in 0..99 during traversal and emits 100 on [finish].
 */
class ScanProgressTracker(
    private val deviceLabel: String,
) {
    private var totalFoldersDiscovered: Int = 1
    private var foldersCompleted: Int = 0
    private var filesFound: Int = 0
    private var totalBytesFound: Long = 0L
    private var currentPath: String = ""
    private var currentDirExpectedFiles: Int = 0
    private var currentDirProcessedFiles: Int = 0
    private var lastPercentage: Int = 0

    fun snapshot(): ScanProgress = ScanProgress(
        deviceLabel = deviceLabel,
        percentage = lastPercentage,
        filesFound = filesFound,
        foldersScanned = foldersCompleted.coerceAtMost(totalFoldersDiscovered),
        totalFoldersDiscovered = totalFoldersDiscovered.coerceAtLeast(1),
        totalBytesFound = totalBytesFound,
        currentPath = currentPath,
    )

    fun onDirectoryListed(
        path: String,
        childDirectoryCount: Int,
        childFileCount: Int,
    ): ScanProgress {
        currentPath = path
        totalFoldersDiscovered += childDirectoryCount.coerceAtLeast(0)
        currentDirExpectedFiles = childFileCount.coerceAtLeast(0)
        currentDirProcessedFiles = 0
        return emitMonotonic()
    }

    fun onFileDiscovered(relativePath: String, sizeBytes: Long): ScanProgress {
        currentPath = relativePath
        filesFound += 1
        totalBytesFound += sizeBytes.coerceAtLeast(0L)
        currentDirProcessedFiles += 1
        return emitMonotonic()
    }

    fun onDirectoryCompleted(path: String): ScanProgress {
        currentPath = path
        foldersCompleted = (foldersCompleted + 1).coerceAtMost(totalFoldersDiscovered)
        currentDirExpectedFiles = 0
        currentDirProcessedFiles = 0
        return emitMonotonic()
    }

    fun finish(): ScanProgress {
        foldersCompleted = totalFoldersDiscovered
        lastPercentage = 100
        return ScanProgress(
            deviceLabel = deviceLabel,
            percentage = 100,
            filesFound = filesFound,
            foldersScanned = totalFoldersDiscovered,
            totalFoldersDiscovered = totalFoldersDiscovered,
            totalBytesFound = totalBytesFound,
            currentPath = currentPath,
        )
    }

    private fun emitMonotonic(): ScanProgress {
        val totalFolders = totalFoldersDiscovered.coerceAtLeast(1)
        val intraFraction = if (currentDirExpectedFiles > 0) {
            (currentDirProcessedFiles.toDouble() / currentDirExpectedFiles.toDouble()).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val overall = ((foldersCompleted + intraFraction) / totalFolders.toDouble()).coerceIn(0.0, 1.0)
        val computed = (overall * 99.0).toInt().coerceIn(0, 99)
        if (computed > lastPercentage) {
            lastPercentage = computed
        }
        return snapshot()
    }
}
