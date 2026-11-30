package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupConfig
import com.laralnet.ext2drive.domain.model.BackupError
import com.laralnet.ext2drive.domain.model.BackupProgress
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.CameraDetectionResult
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.ConflictAction
import com.laralnet.ext2drive.domain.model.ConflictItem
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.FileQueueStatus
import com.laralnet.ext2drive.domain.model.FileTransferProgress
import com.laralnet.ext2drive.domain.model.LogLevel
import com.laralnet.ext2drive.domain.model.PlannedAction
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import com.laralnet.ext2drive.domain.port.CameraRuleStore
import com.laralnet.ext2drive.domain.port.DriveClient
import com.laralnet.ext2drive.domain.port.EventLogStore
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import com.laralnet.ext2drive.domain.port.NetworkStatusProvider
import com.laralnet.ext2drive.domain.port.UploadedFileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class UnknownOriginDecision(
    val folderName: String,
    val saveAsRule: Boolean,
)

/**
 * Coordinates the full backup lifecycle: network policy check, camera origin detection,
 * deduplication, interactive FileZilla-style conflict prompts, resumable upload with retries,
 * live telemetry, safe cancellation, and USB/SD disconnection recovery.
 */
class BackupEngine(
    private val storageRepository: ExternalStorageRepository,
    private val driveClient: DriveClient,
    private val uploadedFileStore: UploadedFileStore,
    private val cameraRuleStore: CameraRuleStore,
    private val eventLogStore: EventLogStore,
    private val networkStatusProvider: NetworkStatusProvider,
    private val cameraDetector: CameraDetector,
    private val conflictResolver: ConflictResolver,
    private val backupPlanner: BackupPlanner,
    private val errorHandler: BackupErrorHandler,
    private val telemetryCalculator: TransferTelemetryCalculator,
    private val retryBaseDelayMillis: Long = 400L,
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    private val abortRequested = AtomicBoolean(false)
    private var pendingOriginDeferred: CompletableDeferred<UnknownOriginDecision?>? = null
    private var pendingConflictDeferred: CompletableDeferred<ConflictResolution?>? = null

    fun submitUnknownOriginFolder(folderName: String, saveAsRule: Boolean) {
        val cleaned = folderName.trim().replace("/", "_")
        pendingOriginDeferred?.complete(
            if (cleaned.isBlank()) null else UnknownOriginDecision(cleaned, saveAsRule),
        )
    }

    fun submitConflictResolution(resolution: ConflictResolution) {
        pendingConflictDeferred?.complete(resolution)
    }

    fun abortBackup() {
        abortRequested.set(true)
        pendingOriginDeferred?.complete(null)
        pendingConflictDeferred?.complete(null)
    }

    fun resetToIdle() {
        if (_state.value !is BackupState.Uploading && _state.value !is BackupState.Scanning) {
            _state.value = BackupState.Idle
        }
    }

    suspend fun startBackup(device: ExternalStorageDevice, config: BackupConfig) {
        abortRequested.set(false)
        conflictResolver.reset()
        var currentProgress = BackupProgress()

        try {
            if (!networkStatusProvider.isNetworkAllowed(config.networkPolicy)) {
                val err = BackupError.NetworkPolicyBlocked()
                logError("Red", err)
                _state.value = BackupState.Failed(err, currentProgress)
                return
            }

            if (!storageRepository.isDeviceStillConnected(device)) {
                val err = BackupError.StorageDisconnected("Device unavailable before scan")
                logError("Almacenamiento", err)
                _state.value = BackupState.Failed(err, currentProgress)
                return
            }

            _state.value = BackupState.Scanning(device.label, ScanProgress(deviceLabel = device.label, percentage = 0))
            logInfo("Backup", "Escaneando ${device.label}", "Política de red: ${config.networkPolicy.label}")

            val allItems = storageRepository.scanFiles(device) { scanProgress ->
                _state.value = BackupState.Scanning(device.label, scanProgress)
            }
            val rules = cameraRuleStore.getRules()
            val originFolder = resolveOriginFolder(device, allItems, rules, config)
                ?: run {
                    _state.value = BackupState.Aborted(currentProgress)
                    logInfo("Backup", "Backup cancelado", "El usuario canceló la selección de carpeta origen")
                    return
                }

            if (abortRequested.get()) {
                _state.value = BackupState.Aborted(currentProgress)
                return
            }

            val targetDriveFolder = driveClient.ensureFolderPath(config.rootDriveFolderId, originFolder)
            val remoteFiles = driveClient.listFilesInFolder(targetDriveFolder.id).toMutableList()
            val plan = backupPlanner.createPlan(
                allItems = allItems,
                selection = config.selection,
                cameraOrigin = originFolder,
                remoteFiles = remoteFiles,
            )

            val queueItems = plan.tasks.map { task ->
                FileTransferProgress(
                    relativePath = task.file.relativePath,
                    fileName = task.file.name,
                    totalBytes = task.file.sizeBytes,
                    transferredBytes = if (task.action == PlannedAction.SKIP_ALREADY_UPLOADED) task.file.sizeBytes else 0L,
                    status = if (task.action == PlannedAction.SKIP_ALREADY_UPLOADED) {
                        FileQueueStatus.SKIPPED
                    } else {
                        FileQueueStatus.PENDING
                    },
                    note = if (task.action == PlannedAction.SKIP_ALREADY_UPLOADED) "Ya subido" else null,
                )
            }.toMutableList()

            currentProgress = BackupProgress(
                totalFiles = plan.totalFilesScanned,
                completedFiles = 0,
                skippedFiles = plan.skippedAlreadyUploadedCount,
                failedFiles = 0,
                totalBytes = plan.totalUploadBytes,
                uploadedBytes = 0L,
                currentOriginFolder = originFolder,
                queue = queueItems.toList(),
            )

            if (plan.toUploadCount + plan.conflictCount == 0) {
                logInfo("Backup", "Todo al día en $originFolder", "${plan.skippedAlreadyUploadedCount} archivos omitidos por estar ya respaldados")
                _state.value = BackupState.Completed(currentProgress, originFolder)
                return
            }

            telemetryCalculator.reset(plan.totalUploadBytes)
            _state.value = BackupState.Uploading(currentProgress)

            var committedBytes = 0L
            var completedCount = 0
            var skippedCount = plan.skippedAlreadyUploadedCount

            coroutineScope {
                val disconnectMonitor = launch {
                    storageRepository.connectionEvents.collect { connected ->
                        if (!connected) {
                            abortRequested.set(true)
                        }
                    }
                }

                try {
                    for ((index, task) in plan.tasks.withIndex()) {
                        if (abortRequested.get()) break
                        if (task.action == PlannedAction.SKIP_ALREADY_UPLOADED) continue

                        if (!storageRepository.isDeviceStillConnected(device)) {
                            throw java.io.IOException("USB storage detached during queue")
                        }

                        var targetFileName = task.file.name
                        var overwriteId: String? = null

                        if (task.action == PlannedAction.CONFLICT) {
                            val conflict = ConflictItem(
                                localFile = task.file,
                                existingRemote = task.existingRemote,
                                localRecord = task.localRecord,
                                reason = task.conflictReason ?: "Archivo modificado",
                            )
                            val decision = resolveConflict(conflict, currentProgress)
                                ?: break

                            when (decision) {
                                ConflictAction.SKIP -> {
                                    skippedCount++
                                    queueItems[index] = queueItems[index].copy(
                                        status = FileQueueStatus.SKIPPED,
                                        note = "Omitido por conflicto",
                                    )
                                    val newTotalBytes = (currentProgress.totalBytes - task.file.sizeBytes).coerceAtLeast(committedBytes)
                                    currentProgress = currentProgress.copy(
                                        skippedFiles = skippedCount,
                                        totalBytes = newTotalBytes,
                                        queue = queueItems.toList(),
                                    )
                                    _state.value = BackupState.Uploading(currentProgress)
                                    continue
                                }
                                ConflictAction.OVERWRITE -> {
                                    overwriteId = task.existingRemote?.id
                                }
                                ConflictAction.RENAME -> {
                                    val existingNames = remoteFiles.map { it.name }.toSet()
                                    targetFileName = conflictResolver.buildUniqueRename(task.file.name, existingNames)
                                }
                            }
                        }

                        queueItems[index] = queueItems[index].copy(
                            status = FileQueueStatus.UPLOADING,
                            note = if (overwriteId != null) "Sobreescribiendo" else if (targetFileName != task.file.name) "Renombrado: $targetFileName" else null,
                        )
                        currentProgress = currentProgress.copy(
                            currentFileName = targetFileName,
                            currentFileRelativePath = task.file.relativePath,
                            queue = queueItems.toList(),
                        )
                        _state.value = BackupState.Uploading(currentProgress)

                        val uploadedMeta = uploadWithRetries(
                            device = device,
                            item = task.file,
                            targetFolderId = targetDriveFolder.id,
                            targetFileName = targetFileName,
                            overwriteId = overwriteId,
                        ) { bytesSentForFile ->
                            val totalNow = (committedBytes + bytesSentForFile).coerceAtMost(currentProgress.totalBytes)
                            val telemetry = telemetryCalculator.update(totalNow)
                            queueItems[index] = queueItems[index].copy(
                                transferredBytes = bytesSentForFile,
                                status = FileQueueStatus.UPLOADING,
                            )
                            currentProgress = currentProgress.copy(
                                uploadedBytes = totalNow,
                                speedBytesPerSecond = telemetry.speedBytesPerSecond,
                                estimatedRemainingSeconds = telemetry.estimatedRemainingSeconds,
                                queue = queueItems.toList(),
                            )
                            _state.value = BackupState.Uploading(currentProgress)
                        }

                        committedBytes += task.file.sizeBytes
                        completedCount++
                        remoteFiles.removeAll { it.id == uploadedMeta.id }
                        remoteFiles.add(uploadedMeta)

                        uploadedFileStore.saveRecord(
                            UploadedFileRecord(
                                id = UUID.randomUUID().toString(),
                                localRelativePath = task.file.relativePath,
                                cameraOrigin = originFolder,
                                driveFileId = uploadedMeta.id,
                                driveFolderId = targetDriveFolder.id,
                                fileSizeBytes = task.file.sizeBytes,
                                lastModifiedMillis = task.file.lastModifiedMillis,
                                md5Checksum = uploadedMeta.md5Checksum ?: task.file.md5Checksum,
                                uploadedAtMillis = System.currentTimeMillis(),
                            ),
                        )

                        val telemetry = telemetryCalculator.update(committedBytes)
                        queueItems[index] = queueItems[index].copy(
                            transferredBytes = task.file.sizeBytes,
                            status = FileQueueStatus.COMPLETED,
                            note = "Completado",
                        )
                        currentProgress = currentProgress.copy(
                            completedFiles = completedCount,
                            uploadedBytes = committedBytes,
                            speedBytesPerSecond = telemetry.speedBytesPerSecond,
                            estimatedRemainingSeconds = telemetry.estimatedRemainingSeconds,
                            queue = queueItems.toList(),
                        )
                        _state.value = BackupState.Uploading(currentProgress)
                    }
                } finally {
                    disconnectMonitor.cancel()
                }
            }

            if (!storageRepository.isDeviceStillConnected(device) && abortRequested.get()) {
                val err = BackupError.StorageDisconnected("Dispositivo desconectado durante la copia")
                logError("Almacenamiento", err)
                _state.value = BackupState.Failed(err, currentProgress)
                return
            }

            if (abortRequested.get()) {
                logInfo("Backup", "Backup abortado", "$completedCount archivos completados antes de detener")
                _state.value = BackupState.Aborted(currentProgress)
            } else {
                logInfo(
                    "Backup",
                    "Backup completado en $originFolder",
                    "Subidos: $completedCount · Omitidos: $skippedCount · Volumen: ${ByteFormatter.formatBytes(committedBytes)}",
                )
                _state.value = BackupState.Completed(currentProgress, originFolder)
            }
        } catch (cancel: CancellationException) {
            _state.value = BackupState.Aborted(currentProgress)
            throw cancel
        } catch (t: Throwable) {
            val stillConnected = runCatching { storageRepository.isDeviceStillConnected(device) }.getOrDefault(false)
            val error = errorHandler.classify(t, stillConnected)
            logError("Transferencia", error)
            _state.value = BackupState.Failed(error, currentProgress)
        }
    }

    private suspend fun resolveOriginFolder(
        device: ExternalStorageDevice,
        items: List<StorageFileItem>,
        rules: List<CameraRule>,
        config: BackupConfig,
    ): String? {
        if (!config.overrideOriginFolder.isNullOrBlank()) {
            return config.overrideOriginFolder
        }
        return when (val detection = cameraDetector.detect(items, rules)) {
            is CameraDetectionResult.Detected -> {
                logInfo("Cámara", "Origen detectado: ${detection.originKey}", detection.matchedReason)
                detection.originKey
            }
            CameraDetectionResult.Unknown -> {
                val deferred = CompletableDeferred<UnknownOriginDecision?>()
                pendingOriginDeferred = deferred
                val samplePaths = items.take(8).map { it.relativePath }
                _state.value = BackupState.AwaitingUnknownOrigin(device.label, samplePaths)
                val decision = deferred.await()
                pendingOriginDeferred = null
                if (decision != null && decision.saveAsRule) {
                    val sampleFolder = items.firstOrNull { it.isDirectory }?.name
                    val sampleExt = items.firstOrNull { !it.isDirectory && it.name.contains('.') }
                        ?.name?.substringAfterLast('.', "")?.let { ".$it" }
                    cameraRuleStore.upsertRule(
                        CameraRule(
                            id = "custom_${System.currentTimeMillis()}",
                            name = decision.folderName.replaceFirstChar { it.uppercase() },
                            targetFolder = decision.folderName,
                            folderPatterns = listOfNotNull(sampleFolder),
                            fileExtensions = listOfNotNull(sampleExt),
                            priority = 5,
                            isCustom = true,
                            isEnabled = true,
                        ),
                    )
                }
                decision?.folderName
            }
        }
    }

    private suspend fun resolveConflict(
        conflict: ConflictItem,
        progress: BackupProgress,
    ): ConflictAction? {
        conflictResolver.resolveAutomatically(conflict)?.let { return it }

        val deferred = CompletableDeferred<ConflictResolution?>()
        pendingConflictDeferred = deferred
        _state.value = BackupState.AwaitingConflictResolution(conflict, progress)
        val decision = deferred.await()
        pendingConflictDeferred = null
        return decision?.let { conflictResolver.applyUserDecision(it) }
    }

    private suspend fun uploadWithRetries(
        device: ExternalStorageDevice,
        item: StorageFileItem,
        targetFolderId: String,
        targetFileName: String,
        overwriteId: String?,
        onProgress: (Long) -> Unit,
    ) = run {
        var attempt = 0
        val maxAttempts = 3
        while (true) {
            if (abortRequested.get()) throw CancellationException("Aborted by user")
            try {
                return@run driveClient.uploadFile(
                    folderId = targetFolderId,
                    fileName = targetFileName,
                    mimeType = item.mimeType,
                    sizeBytes = item.sizeBytes,
                    existingFileIdToOverwrite = overwriteId,
                    openStream = { storageRepository.openFileStream(device, item) },
                    onBytesTransferred = onProgress,
                )
            } catch (t: Throwable) {
                if (abortRequested.get()) throw CancellationException("Aborted by user")
                val stillConnected = runCatching { storageRepository.isDeviceStillConnected(device) }.getOrDefault(false)
                val classified = errorHandler.classify(t, stillConnected)
                attempt++
                if (!classified.isRetryable || attempt >= maxAttempts) {
                    throw t
                }
                logWarning("Reintento", "Reintentando ${item.name} ($attempt/$maxAttempts)", classified.technicalDetail)
                delay(retryBaseDelayMillis * attempt)
            }
        }
        error("Unreachable")
    }

    private suspend fun logInfo(category: String, title: String, message: String) {
        eventLogStore.append(
            EventLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.INFO,
                category = category,
                title = title,
                message = message,
            ),
        )
    }

    private suspend fun logWarning(category: String, title: String, detail: String) {
        eventLogStore.append(
            EventLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.WARNING,
                category = category,
                title = title,
                message = "Reintentando transferencia tras fallo temporal",
                technicalDetail = detail,
            ),
        )
    }

    private suspend fun logError(category: String, error: BackupError) {
        eventLogStore.append(
            EventLogEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                level = LogLevel.ERROR,
                category = category,
                title = error.title,
                message = "${error.userMessage} ${error.suggestedAction}",
                technicalDetail = error.technicalDetail,
            ),
        )
    }
}
