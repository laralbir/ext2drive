package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupPlan
import com.laralnet.ext2drive.domain.model.BackupSelection
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.PlannedAction
import com.laralnet.ext2drive.domain.model.PlannedFileTask
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.port.UploadedFileStore

/**
 * Filters selected files and reconciles them against local upload history and remote Drive metadata
 * to skip already-backed-up items and surface modified conflicts.
 */
class BackupPlanner(
    private val uploadedFileStore: UploadedFileStore,
) {
    suspend fun createPlan(
        allItems: List<StorageFileItem>,
        selection: BackupSelection,
        cameraOrigin: String,
        remoteFiles: List<DriveFileMetadata>,
    ): BackupPlan {
        val candidateFiles = filterFiles(allItems, selection)
        val remoteByName = remoteFiles.associateBy { it.name }

        val tasks = mutableListOf<PlannedFileTask>()
        var uploadCount = 0
        var skippedCount = 0
        var conflictCount = 0
        var totalUploadBytes = 0L

        for (file in candidateFiles) {
            val localRecord = uploadedFileStore.findRecord(file.relativePath, cameraOrigin)
            val remoteMatch = remoteByName[file.name]

            val task = when {
                remoteMatch == null && localRecord == null -> {
                    uploadCount++
                    totalUploadBytes += file.sizeBytes
                    PlannedFileTask(file = file, action = PlannedAction.UPLOAD)
                }

                remoteMatch != null && isUnchangedAgainstRemote(file, remoteMatch) -> {
                    skippedCount++
                    PlannedFileTask(
                        file = file,
                        action = PlannedAction.SKIP_ALREADY_UPLOADED,
                        existingRemote = remoteMatch,
                        localRecord = localRecord,
                    )
                }

                remoteMatch == null && localRecord != null && isUnchangedAgainstLocalRecord(file, localRecord) -> {
                    skippedCount++
                    PlannedFileTask(
                        file = file,
                        action = PlannedAction.SKIP_ALREADY_UPLOADED,
                        localRecord = localRecord,
                    )
                }

                else -> {
                    conflictCount++
                    totalUploadBytes += file.sizeBytes
                    val reason = buildConflictReason(file, remoteMatch, localRecord)
                    PlannedFileTask(
                        file = file,
                        action = PlannedAction.CONFLICT,
                        existingRemote = remoteMatch,
                        localRecord = localRecord,
                        conflictReason = reason,
                    )
                }
            }
            tasks.add(task)
        }

        return BackupPlan(
            tasks = tasks,
            totalFilesScanned = candidateFiles.size,
            toUploadCount = uploadCount,
            skippedAlreadyUploadedCount = skippedCount,
            conflictCount = conflictCount,
            totalUploadBytes = totalUploadBytes,
        )
    }

    private fun filterFiles(
        allItems: List<StorageFileItem>,
        selection: BackupSelection,
    ): List<StorageFileItem> {
        val filesOnly = allItems.filterNot { it.isDirectory }
        if (selection.backupAll || selection.selectedRelativePaths.isEmpty()) {
            return filesOnly
        }
        return filesOnly.filter { file ->
            selection.selectedRelativePaths.any { selectedPath ->
                file.relativePath == selectedPath || file.relativePath.startsWith("$selectedPath/")
            }
        }
    }

    private fun isUnchangedAgainstRemote(
        file: StorageFileItem,
        remote: DriveFileMetadata,
    ): Boolean {
        val sameSize = file.sizeBytes == remote.sizeBytes
        val sameHash = !file.md5Checksum.isNullOrBlank() &&
            !remote.md5Checksum.isNullOrBlank() &&
            file.md5Checksum == remote.md5Checksum
        if (sameHash) return true
        val timeDiff = kotlin.math.abs(file.lastModifiedMillis - remote.modifiedTimeMillis)
        return sameSize && (remote.modifiedTimeMillis == 0L || timeDiff <= 2_000L)
    }

    private fun isUnchangedAgainstLocalRecord(
        file: StorageFileItem,
        record: com.laralnet.ext2drive.domain.model.UploadedFileRecord,
    ): Boolean {
        return file.sizeBytes == record.fileSizeBytes &&
            kotlin.math.abs(file.lastModifiedMillis - record.lastModifiedMillis) <= 2_000L
    }

    private fun buildConflictReason(
        file: StorageFileItem,
        remote: DriveFileMetadata?,
        record: com.laralnet.ext2drive.domain.model.UploadedFileRecord?,
    ): String {
        val oldSize = remote?.sizeBytes ?: record?.fileSizeBytes
        val oldTime = remote?.modifiedTimeMillis ?: record?.lastModifiedMillis
        return buildList {
            if (oldSize != null && oldSize != file.sizeBytes) {
                add("tamaño cambió (${ByteFormatter.formatBytes(oldSize)} → ${ByteFormatter.formatBytes(file.sizeBytes)})")
            }
            if (oldTime != null && file.lastModifiedMillis > oldTime + 2_000L) {
                add("versión más reciente en la tarjeta")
            }
            if (isEmpty()) add("archivo ya existente con diferencias")
        }.joinToString(" · ")
    }
}
