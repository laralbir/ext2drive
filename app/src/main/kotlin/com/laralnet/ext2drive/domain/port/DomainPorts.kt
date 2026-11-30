package com.laralnet.ext2drive.domain.port

import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.NetworkPolicy
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import kotlinx.coroutines.flow.Flow

interface ExternalStorageRepository {
    val connectionEvents: Flow<Boolean>
    suspend fun getConnectedDevices(): List<ExternalStorageDevice>
    suspend fun scanFiles(
        device: ExternalStorageDevice,
        onProgress: (ScanProgress) -> Unit = {},
    ): List<StorageFileItem>
    suspend fun isDeviceStillConnected(device: ExternalStorageDevice): Boolean
    suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult
}

interface DriveClient {
    suspend fun listFolders(parentFolderId: String = "root"): List<DriveFolder>
    suspend fun ensureFolderPath(rootFolderId: String, subPath: String): DriveFolder
    suspend fun listFilesInFolder(folderId: String): List<DriveFileMetadata>
    suspend fun uploadFile(
        folderId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        existingFileIdToOverwrite: String?,
        openStream: suspend () -> OpenFileResult,
        onBytesTransferred: (bytesSent: Long) -> Unit,
    ): DriveFileMetadata
}

interface UploadedFileStore {
    suspend fun findRecord(localRelativePath: String, cameraOrigin: String): UploadedFileRecord?
    suspend fun saveRecord(record: UploadedFileRecord)
    suspend fun clearAll()
}

interface CameraRuleStore {
    suspend fun getRules(): List<CameraRule>
    suspend fun upsertRule(rule: CameraRule)
    suspend fun deleteRule(ruleId: String)
    suspend fun resetDefaults()
}

interface EventLogStore {
    fun observeLogs(): Flow<List<EventLogEntry>>
    suspend fun append(entry: EventLogEntry)
    suspend fun clearLogs()
}

interface NetworkStatusProvider {
    fun isNetworkAllowed(policy: NetworkPolicy): Boolean
    fun currentNetworkSummary(): String
}
