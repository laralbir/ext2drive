package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.ConflictAction
import com.laralnet.ext2drive.domain.model.ConflictItem
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.ConflictSessionPolicy

/**
 * Stateful per-backup-session conflict resolver modeled after FileZilla's overwrite queue.
 */
class ConflictResolver {
    var currentPolicy: ConflictSessionPolicy = ConflictSessionPolicy.ASK
        private set

    fun reset() {
        currentPolicy = ConflictSessionPolicy.ASK
    }

    fun applyUserDecision(resolution: ConflictResolution): ConflictAction {
        if (resolution.sessionPolicy != ConflictSessionPolicy.ASK) {
            currentPolicy = resolution.sessionPolicy
        }
        return resolution.action
    }

    fun resolveAutomatically(conflict: ConflictItem): ConflictAction? {
        return when (currentPolicy) {
            ConflictSessionPolicy.ASK -> null
            ConflictSessionPolicy.OVERWRITE_ALL -> ConflictAction.OVERWRITE
            ConflictSessionPolicy.SKIP_ALL -> ConflictAction.SKIP
            ConflictSessionPolicy.RENAME_ALL -> ConflictAction.RENAME
            ConflictSessionPolicy.OVERWRITE_IF_NEWER -> {
                val remoteTime = conflict.existingRemote?.modifiedTimeMillis
                    ?: conflict.localRecord?.lastModifiedMillis
                    ?: 0L
                if (conflict.localFile.lastModifiedMillis > remoteTime) {
                    ConflictAction.OVERWRITE
                } else {
                    ConflictAction.SKIP
                }
            }
            ConflictSessionPolicy.OVERWRITE_IF_SIZE_DIFFERS -> {
                val remoteSize = conflict.existingRemote?.sizeBytes
                    ?: conflict.localRecord?.fileSizeBytes
                    ?: -1L
                if (conflict.localFile.sizeBytes != remoteSize) {
                    ConflictAction.OVERWRITE
                } else {
                    ConflictAction.SKIP
                }
            }
        }
    }

    fun buildUniqueRename(originalName: String, existingNames: Set<String>): String {
        val dotIndex = originalName.lastIndexOf('.')
        val base = if (dotIndex > 0) originalName.substring(0, dotIndex) else originalName
        val ext = if (dotIndex > 0) originalName.substring(dotIndex) else ""

        var counter = 2
        while (true) {
            val candidate = "$base ($counter)$ext"
            if (candidate !in existingNames) return candidate
            counter++
        }
    }
}
