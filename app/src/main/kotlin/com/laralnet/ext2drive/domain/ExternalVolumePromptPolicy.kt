package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.DetectedRemovableVolume

/**
 * Decides when to prompt the user to select a newly connected external storage volume,
 * avoiding duplicate prompts until the volume is physically disconnected and reconnected.
 */
class ExternalVolumePromptPolicy {

    private val suppressedVolumeIds = mutableSetOf<String>()

    fun evaluate(
        mountedVolumes: List<DetectedRemovableVolume>,
        activeDeviceId: String?,
        isBackupRunning: Boolean,
    ): DetectedRemovableVolume? {
        val mountedIds = mountedVolumes.map { it.id }.toSet()
        suppressedVolumeIds.retainAll(mountedIds)

        if (isBackupRunning || mountedVolumes.isEmpty()) {
            return null
        }

        return mountedVolumes.firstOrNull { volume ->
            val alreadyActive = volume.matchedAuthorizedDeviceId != null &&
                volume.matchedAuthorizedDeviceId == activeDeviceId
            !alreadyActive && volume.id !in suppressedVolumeIds
        }
    }

    fun dismiss(volumeId: String) {
        suppressedVolumeIds.add(volumeId)
    }

    fun markSelected(volumeId: String) {
        suppressedVolumeIds.add(volumeId)
    }
}
