package com.laralnet.ext2drive.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.documentfile.provider.DocumentFile
import com.laralnet.ext2drive.data.preferences.SettingsRepository
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Real Android SAF (Storage Access Framework) + removable volume repository for USB OTG
 * card readers and external SD cards.
 */
class SafExternalStorageRepository(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
) : ExternalStorageRepository {

    private val _connectionEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 16)
    override val connectionEvents: Flow<Boolean> = _connectionEvents.asSharedFlow()

    fun notifyExternalMediaChanged(connected: Boolean) {
        _connectionEvents.tryEmit(connected)
    }

    suspend fun registerTreeUri(uri: Uri): ExternalStorageDevice? = withContext(Dispatchers.IO) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        settingsRepository.addSafTreeUri(uri.toString())
        buildDeviceFromUri(uri)
    }

    override suspend fun getConnectedDevices(): List<ExternalStorageDevice> = withContext(Dispatchers.IO) {
        val uris = settingsRepository.settings.first().savedSafTreeUris
        uris.mapNotNull { raw ->
            runCatching { buildDeviceFromUri(Uri.parse(raw)) }.getOrNull()
        }
    }

    fun getRemovableVolumeDescriptions(): List<String> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        return sm.storageVolumes
            .filter { it.isRemovable }
            .map { volume -> volume.getDescription(context) ?: "Unidad USB/SD" }
    }

    override suspend fun scanFiles(device: ExternalStorageDevice): List<StorageFileItem> =
        withContext(Dispatchers.IO) {
            val rootUri = Uri.parse(device.uriString)
            val rootDoc = DocumentFile.fromTreeUri(context, rootUri)
                ?: throw IOException("No se pudo acceder a la unidad externa")
            if (!rootDoc.exists() || !rootDoc.canRead()) {
                throw IOException("Unidad externa desconectada o sin permisos")
            }
            val collected = mutableListOf<StorageFileItem>()
            traverse(rootDoc, parentRelativePath = "", out = collected)
            collected
        }

    override suspend fun isDeviceStillConnected(device: ExternalStorageDevice): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val doc = DocumentFile.fromTreeUri(context, Uri.parse(device.uriString))
                doc != null && doc.exists() && doc.canRead()
            }.getOrDefault(false)
        }

    override suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult =
        withContext(Dispatchers.IO) {
            if (!isDeviceStillConnected(device)) {
                throw IOException("Almacenamiento externo desconectado")
            }
            val uri = Uri.parse(item.id)
            val stream = context.contentResolver.openInputStream(uri)
                ?: throw IOException("No se pudo leer ${item.name}; posible desconexión")
            OpenFileResult(stream = stream, sizeBytes = item.sizeBytes)
        }

    private fun buildDeviceFromUri(uri: Uri): ExternalStorageDevice? {
        val doc = DocumentFile.fromTreeUri(context, uri) ?: return null
        if (!doc.exists() || !doc.canRead()) return null
        val (total, free) = queryStats(uri)
        return ExternalStorageDevice(
            id = uri.toString(),
            label = doc.name ?: "Almacenamiento Externo",
            uriString = uri.toString(),
            totalBytes = total,
            freeBytes = free,
            isConnected = true,
            isSimulated = false,
        )
    }

    private fun queryStats(uri: Uri): Pair<Long, Long> {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val stat = StatFs(pfd.fileDescriptor.toString())
                stat.totalBytes to stat.availableBytes
            }
        }.getOrNull() ?: (64L * 1024 * 1024 * 1024 to 32L * 1024 * 1024 * 1024)
    }

    private fun traverse(
        dir: DocumentFile,
        parentRelativePath: String,
        out: MutableList<StorageFileItem>,
    ) {
        val children = dir.listFiles()
        for (child in children) {
            val name = child.name ?: continue
            val relPath = if (parentRelativePath.isEmpty()) name else "$parentRelativePath/$name"
            if (child.isDirectory) {
                out.add(
                    StorageFileItem(
                        id = child.uri.toString(),
                        name = name,
                        relativePath = relPath,
                        parentPath = parentRelativePath,
                        isDirectory = true,
                        sizeBytes = 0L,
                        lastModifiedMillis = child.lastModified(),
                    ),
                )
                traverse(child, relPath, out)
            } else {
                out.add(
                    StorageFileItem(
                        id = child.uri.toString(),
                        name = name,
                        relativePath = relPath,
                        parentPath = parentRelativePath,
                        isDirectory = false,
                        sizeBytes = child.length(),
                        lastModifiedMillis = child.lastModified(),
                        mimeType = child.type ?: "application/octet-stream",
                        category = classifyCategory(name, child.type),
                    ),
                )
            }
        }
    }

    private fun classifyCategory(name: String, mime: String?): FileCategory {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".nef") || lower.endsWith(".nrw") || lower.endsWith(".arw") ||
                lower.endsWith(".cr2") || lower.endsWith(".cr3") || lower.endsWith(".raf") ||
                lower.endsWith(".dng") -> FileCategory.RAW_PHOTO
            mime?.startsWith("image/") == true || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".insp") -> FileCategory.PHOTO
            mime?.startsWith("video/") == true || lower.endsWith(".mp4") || lower.endsWith(".mov") ||
                lower.endsWith(".insv") || lower.endsWith(".lrv") -> FileCategory.VIDEO
            lower.endsWith(".txt") || lower.endsWith(".pdf") || lower.endsWith(".list") -> FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }
}

/**
 * Combines real SAF/USB external volumes with optional Demo Mode simulated SD cards.
 */
class CompositeExternalStorageRepository(
    val safRepository: SafExternalStorageRepository,
    val simulatedRepository: SimulatedStorageRepository,
    private val settingsRepository: SettingsRepository,
    private val demoModeAllowed: Boolean = false,
) : ExternalStorageRepository {

    override val connectionEvents: Flow<Boolean> =
        if (demoModeAllowed) {
            merge(safRepository.connectionEvents, simulatedRepository.connectionEvents)
        } else {
            safRepository.connectionEvents
        }

    override suspend fun getConnectedDevices(): List<ExternalStorageDevice> {
        val real = safRepository.getConnectedDevices()
        if (!demoModeAllowed) return real
        val demoEnabled = settingsRepository.settings.first().demoModeEnabled
        val sim = if (demoEnabled) simulatedRepository.getConnectedDevices() else emptyList()
        return real + sim
    }

    override suspend fun scanFiles(device: ExternalStorageDevice): List<StorageFileItem> =
        if (device.isSimulated) simulatedRepository.scanFiles(device) else safRepository.scanFiles(device)

    override suspend fun isDeviceStillConnected(device: ExternalStorageDevice): Boolean =
        if (device.isSimulated) simulatedRepository.isDeviceStillConnected(device) else safRepository.isDeviceStillConnected(device)

    override suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult =
        if (device.isSimulated) simulatedRepository.openFileStream(device, item) else safRepository.openFileStream(device, item)
}
