package com.laralnet.ext2drive.data.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.laralnet.ext2drive.data.preferences.SettingsRepository
import com.laralnet.ext2drive.domain.ScanProgressTracker
import com.laralnet.ext2drive.domain.model.DetectedRemovableVolume
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.coroutineContext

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

    fun getMountedRemovableVolumes(savedDevices: List<ExternalStorageDevice>): List<DetectedRemovableVolume> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        return sm.storageVolumes
            .filter { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
            .map { volume ->
                val label = volume.getDescription(context)?.takeIf { it.isNotBlank() } ?: "Almacenamiento USB/SD"
                val uuid = volume.uuid?.takeIf { it.isNotBlank() }
                val id = uuid ?: "vol_${label.lowercase()}"
                val matched = savedDevices.firstOrNull { dev ->
                    if (uuid != null) {
                        Uri.decode(dev.uriString).contains("$uuid:", ignoreCase = true)
                    } else {
                        dev.label.equals(label, ignoreCase = true)
                    }
                }
                DetectedRemovableVolume(
                    id = id,
                    label = label,
                    uuid = uuid,
                    isAlreadyAuthorized = matched != null,
                    matchedAuthorizedDeviceId = matched?.id,
                )
            }
    }

    fun createOpenDocumentTreeIntentForVolume(volumeId: String): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        val matchingVolume: StorageVolume = sm.storageVolumes
            .filter { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
            .firstOrNull { vol ->
                val label = vol.getDescription(context)?.takeIf { it.isNotBlank() } ?: "Almacenamiento USB/SD"
                val volId = vol.uuid?.takeIf { it.isNotBlank() } ?: "vol_${label.lowercase()}"
                volId == volumeId
            } ?: return null

        return runCatching { matchingVolume.createOpenDocumentTreeIntent() }.getOrNull()
    }

    override suspend fun scanFiles(
        device: ExternalStorageDevice,
        onProgress: (ScanProgress) -> Unit,
    ): List<StorageFileItem> = withContext(Dispatchers.IO) {
        val rootUri = Uri.parse(device.uriString)
        val rootDoc = DocumentFile.fromTreeUri(context, rootUri)
            ?: throw IOException("No se pudo acceder a la unidad externa")
        if (!rootDoc.exists() || !rootDoc.canRead()) {
            throw IOException("Unidad externa desconectada o sin permisos")
        }

        val collected = mutableListOf<StorageFileItem>()
        val tracker = ScanProgressTracker(device.label)
        var lastEmittedPct = -1
        var lastEmitAtMillis = 0L

        fun maybeEmit(progress: ScanProgress, force: Boolean = false) {
            val now = System.currentTimeMillis()
            if (force || progress.percentage != lastEmittedPct || now - lastEmitAtMillis >= 40L) {
                lastEmittedPct = progress.percentage
                lastEmitAtMillis = now
                onProgress(progress)
            }
        }

        maybeEmit(tracker.snapshot(), force = true)

        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(rootUri) }.getOrNull()
        if (rootDocId != null) {
            scanViaDocumentsContractBfs(
                rootUri = rootUri,
                rootDocId = rootDocId,
                fallbackRootDoc = rootDoc,
                tracker = tracker,
                out = collected,
                emitProgress = ::maybeEmit,
            )
        } else {
            scanViaDocumentFileBfs(
                rootDoc = rootDoc,
                tracker = tracker,
                out = collected,
                emitProgress = ::maybeEmit,
            )
        }

        maybeEmit(tracker.finish(), force = true)
        collected
    }

    private suspend fun scanViaDocumentsContractBfs(
        rootUri: Uri,
        rootDocId: String,
        fallbackRootDoc: DocumentFile,
        tracker: ScanProgressTracker,
        out: MutableList<StorageFileItem>,
        emitProgress: (ScanProgress, Boolean) -> Unit,
    ) {
        val resolver = context.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        data class DirNode(val docId: String, val relativePath: String)
        data class ChildEntry(
            val docId: String,
            val name: String,
            val mimeType: String,
            val isDirectory: Boolean,
            val sizeBytes: Long,
            val lastModifiedMillis: Long,
            val uri: Uri,
        )

        val queue = ArrayDeque<DirNode>()
        queue.addLast(DirNode(docId = rootDocId, relativePath = ""))

        while (queue.isNotEmpty()) {
            coroutineContext.ensureActive()
            val current = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(rootUri, current.docId)
            val entries = mutableListOf<ChildEntry>()

            val cursorQueried = runCatching {
                resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        coroutineContext.ensureActive()
                        val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                        if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                        val mime = (if (mimeIdx >= 0) cursor.getString(mimeIdx) else null) ?: "application/octet-stream"
                        val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                        val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                        val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                        val childDocUri = DocumentsContract.buildDocumentUriUsingTree(rootUri, docId)
                        entries.add(
                            ChildEntry(
                                docId = docId,
                                name = name,
                                mimeType = mime,
                                isDirectory = isDir,
                                sizeBytes = size,
                                lastModifiedMillis = mod,
                                uri = childDocUri,
                            ),
                        )
                    }
                    true
                } ?: false
            }.getOrDefault(false)

            if (!cursorQueried && current.relativePath.isEmpty() && out.isEmpty()) {
                // Provider did not support fast child query; fall back cleanly to DocumentFile BFS
                scanViaDocumentFileBfs(fallbackRootDoc, tracker, out, emitProgress)
                return
            }

            val dirCount = entries.count { it.isDirectory }
            val fileCount = entries.size - dirCount
            emitProgress(tracker.onDirectoryListed(current.relativePath, dirCount, fileCount), false)

            for (entry in entries) {
                coroutineContext.ensureActive()
                val relPath = if (current.relativePath.isEmpty()) entry.name else "${current.relativePath}/${entry.name}"
                if (entry.isDirectory) {
                    out.add(
                        StorageFileItem(
                            id = entry.uri.toString(),
                            name = entry.name,
                            relativePath = relPath,
                            parentPath = current.relativePath,
                            isDirectory = true,
                            sizeBytes = 0L,
                            lastModifiedMillis = entry.lastModifiedMillis,
                        ),
                    )
                    queue.addLast(DirNode(docId = entry.docId, relativePath = relPath))
                } else {
                    out.add(
                        StorageFileItem(
                            id = entry.uri.toString(),
                            name = entry.name,
                            relativePath = relPath,
                            parentPath = current.relativePath,
                            isDirectory = false,
                            sizeBytes = entry.sizeBytes,
                            lastModifiedMillis = entry.lastModifiedMillis,
                            mimeType = entry.mimeType,
                            category = classifyCategory(entry.name, entry.mimeType),
                        ),
                    )
                    emitProgress(tracker.onFileDiscovered(relPath, entry.sizeBytes), false)
                }
            }
            emitProgress(tracker.onDirectoryCompleted(current.relativePath), false)
        }
    }

    private suspend fun scanViaDocumentFileBfs(
        rootDoc: DocumentFile,
        tracker: ScanProgressTracker,
        out: MutableList<StorageFileItem>,
        emitProgress: (ScanProgress, Boolean) -> Unit,
    ) {
        data class DirItem(val doc: DocumentFile, val relativePath: String)

        val queue = ArrayDeque<DirItem>()
        queue.addLast(DirItem(rootDoc, ""))

        while (queue.isNotEmpty()) {
            coroutineContext.ensureActive()
            val current = queue.removeFirst()
            val children = current.doc.listFiles()
            val dirCount = children.count { it.isDirectory }
            val fileCount = children.size - dirCount
            emitProgress(tracker.onDirectoryListed(current.relativePath, dirCount, fileCount), false)

            for (child in children) {
                coroutineContext.ensureActive()
                val name = child.name ?: continue
                val relPath = if (current.relativePath.isEmpty()) name else "${current.relativePath}/$name"
                if (child.isDirectory) {
                    out.add(
                        StorageFileItem(
                            id = child.uri.toString(),
                            name = name,
                            relativePath = relPath,
                            parentPath = current.relativePath,
                            isDirectory = true,
                            sizeBytes = 0L,
                            lastModifiedMillis = child.lastModified(),
                        ),
                    )
                    queue.addLast(DirItem(child, relPath))
                } else {
                    val size = child.length()
                    out.add(
                        StorageFileItem(
                            id = child.uri.toString(),
                            name = name,
                            relativePath = relPath,
                            parentPath = current.relativePath,
                            isDirectory = false,
                            sizeBytes = size,
                            lastModifiedMillis = child.lastModified(),
                            mimeType = child.type ?: "application/octet-stream",
                            category = classifyCategory(name, child.type),
                        ),
                    )
                    emitProgress(tracker.onFileDiscovered(relPath, size), false)
                }
            }
            emitProgress(tracker.onDirectoryCompleted(current.relativePath), false)
        }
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

    override suspend fun scanFiles(
        device: ExternalStorageDevice,
        onProgress: (ScanProgress) -> Unit,
    ): List<StorageFileItem> =
        if (device.isSimulated) {
            simulatedRepository.scanFiles(device, onProgress)
        } else {
            safRepository.scanFiles(device, onProgress)
        }

    override suspend fun isDeviceStillConnected(device: ExternalStorageDevice): Boolean =
        if (device.isSimulated) simulatedRepository.isDeviceStillConnected(device) else safRepository.isDeviceStillConnected(device)

    override suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult =
        if (device.isSimulated) simulatedRepository.openFileStream(device, item) else safRepository.openFileStream(device, item)
}
