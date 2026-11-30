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
import com.laralnet.ext2drive.domain.model.UploadConcurrency
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import com.laralnet.ext2drive.domain.port.CameraRuleStore
import com.laralnet.ext2drive.domain.port.DriveClient
import com.laralnet.ext2drive.domain.port.EventLogStore
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import com.laralnet.ext2drive.domain.port.NetworkStatusProvider
import com.laralnet.ext2drive.domain.port.UploadedFileStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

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
    private val userAborted = AtomicBoolean(false)
    private val conflictMutex = Mutex()
    @Volatile
    private var activeScanJob: Job? = null
    @Volatile
    private var activeWorkersJob: Job? = null
    @Volatile
    private var lastProgressSnapshot: BackupProgress = BackupProgress()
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
        userAborted.set(true)
        abortRequested.set(true)
        pendingOriginDeferred?.complete(null)
        pendingConflictDeferred?.complete(null)
        activeScanJob?.cancel()
        activeWorkersJob?.cancel()

        when (val current = _state.value) {
            is BackupState.Scanning -> _state.value = BackupState.Aborted(lastProgressSnapshot)
            is BackupState.Uploading -> _state.value = BackupState.Aborted(current.progress)
            is BackupState.AwaitingConflictResolution -> _state.value = BackupState.Aborted(current.progress)
            is BackupState.AwaitingUnknownOrigin -> _state.value = BackupState.Aborted(lastProgressSnapshot)
            else -> Unit
        }
    }

    fun resetToIdle() {
        if (_state.value !is BackupState.Uploading && _state.value !is BackupState.Scanning) {
            _state.value = BackupState.Idle
        }
    }

    suspend fun startBackup(device: ExternalStorageDevice, config: BackupConfig) {
        abortRequested.set(false)
        userAborted.set(false)
        var currentProgress = BackupProgress()
        lastProgressSnapshot = currentProgress
        conflictResolver.reset()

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

            val concurrency = UploadConcurrency.clamp(config.maxConcurrentUploads)
            _state.value = BackupState.Scanning(device.label, ScanProgress(deviceLabel = device.label, percentage = 0))
            logInfo(
                "Backup",
                "Escaneando ${device.label}",
                "Política de red: ${config.networkPolicy.label} · Subidas en paralelo: $concurrency",
            )

            val allItems = try {
                coroutineScope {
                    val scanDeferred = async {
                        storageRepository.scanFiles(device) { scanProgress ->
                            if (!abortRequested.get()) {
                                _state.value = BackupState.Scanning(device.label, scanProgress)
                            }
                        }
                    }
                    activeScanJob = scanDeferred
                    try {
                        scanDeferred.await()
                    } finally {
                        activeScanJob = null
                    }
                }
            } catch (cancel: CancellationException) {
                if (abortRequested.get() || userAborted.get()) {
                    _state.value = BackupState.Aborted(currentProgress)
                    return
                }
                throw cancel
            }
            if (abortRequested.get()) {
                _state.value = BackupState.Aborted(currentProgress)
                return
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
                activeUploadsCount = 0,
                maxConcurrentUploads = concurrency,
                queue = queueItems.toList(),
            )

            if (plan.toUploadCount + plan.conflictCount == 0) {
                logInfo("Backup", "Todo al día en $originFolder", "${plan.skippedAlreadyUploadedCount} archivos omitidos por estar ya respaldados")
                _state.value = BackupState.Completed(currentProgress, originFolder)
                return
            }

            telemetryCalculator.reset(plan.totalUploadBytes)
            _state.value = BackupState.Uploading(currentProgress)

            val progressLock = Any()
            val reservedRenameTargets = mutableSetOf<String>()
            val inFlightBytesByIndex = mutableMapOf<Int, Long>()
            val activeFilesByIndex = mutableMapOf<Int, String>()
            var committedBytes = 0L
            var completedCount = 0
            var skippedCount = plan.skippedAlreadyUploadedCount
            var totalUploadBytes = plan.totalUploadBytes
            var lastEmitMillis = 0L

            fun buildAndPublishUploadingStateLocked(force: Boolean = false) {
                val now = System.currentTimeMillis()
                val totalNow = (committedBytes + inFlightBytesByIndex.values.sum()).coerceAtMost(totalUploadBytes)
                val telemetry = telemetryCalculator.update(totalNow)
                val activeName = activeFilesByIndex.values.firstOrNull() ?: currentProgress.currentFileName
                val activeRelPath = activeFilesByIndex.keys.firstOrNull()?.let { queueItems[it].relativePath }
                    ?: currentProgress.currentFileRelativePath
                currentProgress = currentProgress.copy(
                    completedFiles = completedCount,
                    skippedFiles = skippedCount,
                    totalBytes = totalUploadBytes,
                    uploadedBytes = totalNow,
                    speedBytesPerSecond = telemetry.speedBytesPerSecond,
                    estimatedRemainingSeconds = telemetry.estimatedRemainingSeconds,
                    currentFileName = activeName,
                    currentFileRelativePath = activeRelPath,
                    activeUploadsCount = activeFilesByIndex.size,
                    maxConcurrentUploads = concurrency,
                    queue = queueItems.toList(),
                )
                lastProgressSnapshot = currentProgress
                if (force || now - lastEmitMillis >= 50L) {
                    lastEmitMillis = now
                    if (!abortRequested.get()) {
                        _state.value = BackupState.Uploading(currentProgress)
                    }
                }
            }

            val runnableIndices = plan.tasks.indices.filter {
                plan.tasks[it].action != PlannedAction.SKIP_ALREADY_UPLOADED
            }
            val nextTaskPointer = AtomicInteger(0)
            val firstFatalError = AtomicReference<Throwable?>(null)

            coroutineScope {
                val workersJob = launch {
                    val workerCount = minOf(concurrency, runnableIndices.size.coerceAtLeast(1))
                    repeat(workerCount) {
                        launch {
                            while (!abortRequested.get()) {
                                val pointer = nextTaskPointer.getAndIncrement()
                                if (pointer >= runnableIndices.size) break
                                val index = runnableIndices[pointer]
                                val task = plan.tasks[index]

                                try {
                                    if (!storageRepository.isDeviceStillConnected(device)) {
                                        throw java.io.IOException("USB storage detached during queue")
                                    }

                                    var targetFileName = task.file.name
                                    var overwriteId: String? = null
                                    var skipThisTask = false

                                    if (task.action == PlannedAction.CONFLICT) {
                                        conflictMutex.withLock {
                                            if (abortRequested.get()) {
                                                skipThisTask = true
                                            } else {
                                                val conflict = ConflictItem(
                                                    localFile = task.file,
                                                    existingRemote = task.existingRemote,
                                                    localRecord = task.localRecord,
                                                    reason = task.conflictReason ?: "Archivo modificado",
                                                )
                                                val snapshotForPrompt = synchronized(progressLock) { currentProgress }
                                                val decision = resolveConflict(conflict, snapshotForPrompt)
                                                if (decision == null) {
                                                    abortRequested.set(true)
                                                    skipThisTask = true
                                                } else {
                                                    when (decision) {
                                                        ConflictAction.SKIP -> {
                                                            skipThisTask = true
                                                            synchronized(progressLock) {
                                                                skippedCount++
                                                                queueItems[index] = queueItems[index].copy(
                                                                    status = FileQueueStatus.SKIPPED,
                                                                    note = "Omitido por conflicto",
                                                                )
                                                                totalUploadBytes = (totalUploadBytes - task.file.sizeBytes)
                                                                    .coerceAtLeast(committedBytes)
                                                                telemetryCalculator.updateTotalBytes(totalUploadBytes)
                                                                buildAndPublishUploadingStateLocked(force = true)
                                                            }
                                                        }
                                                        ConflictAction.OVERWRITE -> {
                                                            overwriteId = task.existingRemote?.id
                                                        }
                                                        ConflictAction.RENAME -> {
                                                            synchronized(progressLock) {
                                                                val existingNames = remoteFiles.map { it.name }.toSet() + reservedRenameTargets
                                                                targetFileName = conflictResolver.buildUniqueRename(task.file.name, existingNames)
                                                                reservedRenameTargets.add(targetFileName)
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (skipThisTask || abortRequested.get()) {
                                        if (abortRequested.get()) break else continue
                                    }

                                    synchronized(progressLock) {
                                        activeFilesByIndex[index] = targetFileName
                                        inFlightBytesByIndex[index] = 0L
                                        queueItems[index] = queueItems[index].copy(
                                            status = FileQueueStatus.UPLOADING,
                                            note = if (overwriteId != null) {
                                                "Sobreescribiendo"
                                            } else if (targetFileName != task.file.name) {
                                                "Renombrado: $targetFileName"
                                            } else {
                                                null
                                            },
                                        )
                                        buildAndPublishUploadingStateLocked(force = true)
                                    }

                                    val uploadedMeta = uploadWithRetries(
                                        device = device,
                                        item = task.file,
                                        targetFolderId = targetDriveFolder.id,
                                        targetFileName = targetFileName,
                                        overwriteId = overwriteId,
                                    ) { bytesSentForFile ->
                                        synchronized(progressLock) {
                                            inFlightBytesByIndex[index] = bytesSentForFile
                                            queueItems[index] = queueItems[index].copy(
                                                transferredBytes = bytesSentForFile,
                                                status = FileQueueStatus.UPLOADING,
                                            )
                                            buildAndPublishUploadingStateLocked(
                                                force = bytesSentForFile >= task.file.sizeBytes,
                                            )
                                        }
                                    }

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

                                    synchronized(progressLock) {
                                        inFlightBytesByIndex.remove(index)
                                        activeFilesByIndex.remove(index)
                                        reservedRenameTargets.remove(targetFileName)
                                        remoteFiles.removeAll { it.id == uploadedMeta.id }
                                        remoteFiles.add(uploadedMeta)

                                        committedBytes += task.file.sizeBytes
                                        completedCount++
                                        queueItems[index] = queueItems[index].copy(
                                            transferredBytes = task.file.sizeBytes,
                                            status = FileQueueStatus.COMPLETED,
                                            note = "Completado",
                                        )
                                        buildAndPublishUploadingStateLocked(force = true)
                                    }
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (t: Throwable) {
                                    synchronized(progressLock) {
                                        inFlightBytesByIndex.remove(index)
                                        activeFilesByIndex.remove(index)
                                        queueItems[index] = queueItems[index].copy(
                                            status = FileQueueStatus.FAILED,
                                            note = "Error",
                                        )
                                        buildAndPublishUploadingStateLocked(force = true)
                                    }
                                    firstFatalError.compareAndSet(null, t)
                                    abortRequested.set(true)
                                    activeWorkersJob?.cancel()
                                    throw CancellationException("Fatal upload failure", t)
                                }
                            }
                        }
                    }
                }
                activeWorkersJob = workersJob

                val disconnectMonitor = launch {
                    storageRepository.connectionEvents.collect { connected ->
                        if (!connected) {
                            abortRequested.set(true)
                            workersJob.cancel()
                        }
                    }
                }

                try {
                    workersJob.join()
                } finally {
                    activeWorkersJob = null
                    disconnectMonitor.cancel()
                }
            }

            firstFatalError.get()?.let { fatal ->
                if (!userAborted.get()) throw fatal
            }

            if (!userAborted.get() && !storageRepository.isDeviceStillConnected(device) && abortRequested.get()) {
                val err = BackupError.StorageDisconnected("Dispositivo desconectado durante la copia")
                logError("Almacenamiento", err)
                _state.value = BackupState.Failed(err, currentProgress)
                return
            }

            if (abortRequested.get() || userAborted.get()) {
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
