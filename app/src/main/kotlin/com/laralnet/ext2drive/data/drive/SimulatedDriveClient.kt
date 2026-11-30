package com.laralnet.ext2drive.data.drive

import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.port.DriveClient
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * In-memory simulated Google Drive backend used in Demo Mode so users and QA can verify
 * folder navigation, deduplication, FileZilla conflicts, and live progress telemetry offline.
 */
class SimulatedDriveClient : DriveClient {

    private val stateLock = Any()

    private val folders = mutableListOf(
        DriveFolder("demo_root_backups", "Ext2Drive Backups", "root"),
        DriveFolder("demo_sub_nikon", "nikon", "demo_root_backups"),
        DriveFolder("demo_sub_gopro", "gopro", "demo_root_backups"),
        DriveFolder("demo_root_viajes", "Viajes 2026", "root"),
        DriveFolder("demo_sub_asturias", "Asturias", "demo_root_viajes"),
        DriveFolder("demo_sub_islandia", "Islandia", "demo_root_viajes"),
        DriveFolder("demo_root_proyectos", "Producción Audiovisual", "root"),
    )

    private val filesByFolder = mutableMapOf<String, MutableList<DriveFileMetadata>>()

    fun seedConflictSample(originFolder: String, fileName: String, oldSizeBytes: Long, oldTimeMillis: Long) {
        synchronized(stateLock) {
            val folderId = "demo_${originFolder.lowercase()}"
            if (folders.none { it.id == folderId }) {
                folders.add(DriveFolder(folderId, originFolder, "demo_root_backups"))
            }
            val list = filesByFolder.getOrPut(folderId) { mutableListOf() }
            list.removeAll { it.name == fileName }
            list.add(
                DriveFileMetadata(
                    id = "sim_${UUID.randomUUID()}",
                    name = fileName,
                    folderId = folderId,
                    sizeBytes = oldSizeBytes,
                    md5Checksum = null,
                    modifiedTimeMillis = oldTimeMillis,
                ),
            )
        }
    }

    fun clearSimulatedFiles() {
        synchronized(stateLock) {
            filesByFolder.clear()
        }
    }

    override suspend fun listFolders(parentFolderId: String): List<DriveFolder> =
        synchronized(stateLock) { folders.filter { it.parentId == parentFolderId } }

    override suspend fun ensureFolderPath(rootFolderId: String, subPath: String): DriveFolder {
        synchronized(stateLock) {
            val segments = subPath.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            var parent = rootFolderId
            var current = folders.firstOrNull { it.id == rootFolderId }
                ?: DriveFolder(rootFolderId, "Ext2Drive Backups", "root").also { folders.add(it) }

            for (segment in segments) {
                val existing = folders.firstOrNull { it.parentId == parent && it.name.equals(segment, ignoreCase = true) }
                current = existing ?: DriveFolder(
                    id = "demo_${segment.lowercase()}",
                    name = segment,
                    parentId = parent,
                ).also { folders.add(it) }
                parent = current.id
            }
            return current
        }
    }

    override suspend fun listFilesInFolder(folderId: String): List<DriveFileMetadata> =
        synchronized(stateLock) { filesByFolder[folderId].orEmpty().toList() }

    override suspend fun uploadFile(
        folderId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        existingFileIdToOverwrite: String?,
        openStream: suspend () -> OpenFileResult,
        onBytesTransferred: (bytesSent: Long) -> Unit,
    ): DriveFileMetadata {
        val opened = openStream()
        opened.stream.use { input ->
            val buf = ByteArray(16 * 1024)
            while (input.read(buf) != -1) {
                // Consume stream to exercise real/simulated storage read & disconnection checks
            }
        }

        // Simulate realistic chunked progress (~25 MB/s equivalent visual cadence)
        val steps = 8
        for (step in 1..steps) {
            delay(85L)
            val sent = (sizeBytes * step) / steps
            onBytesTransferred(sent)
        }

        val id = existingFileIdToOverwrite ?: "sim_${UUID.randomUUID()}"
        val meta = DriveFileMetadata(
            id = id,
            name = fileName,
            folderId = folderId,
            sizeBytes = sizeBytes,
            md5Checksum = "sim_md5_${fileName.hashCode()}_$sizeBytes",
            modifiedTimeMillis = System.currentTimeMillis(),
        )
        synchronized(stateLock) {
            val list = filesByFolder.getOrPut(folderId) { mutableListOf() }
            list.removeAll { it.id == id }
            list.add(meta)
        }
        return meta
    }
}
