package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupConfig
import com.laralnet.ext2drive.domain.model.BackupError
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.ConflictAction
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.ConflictSessionPolicy
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.NetworkPolicy
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import com.laralnet.ext2drive.domain.port.CameraRuleStore
import com.laralnet.ext2drive.domain.port.DriveClient
import com.laralnet.ext2drive.domain.port.EventLogStore
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import com.laralnet.ext2drive.domain.port.NetworkStatusProvider
import com.laralnet.ext2drive.domain.port.UploadedFileStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class BackupEngineTest {

    private class FakeStorageRepo(
        var device: ExternalStorageDevice,
        var items: List<StorageFileItem>,
        var connected: Boolean = true,
        var failOnFile: String? = null,
    ) : ExternalStorageRepository {
        override val connectionEvents = MutableStateFlow(true)
        override suspend fun getConnectedDevices() = if (connected) listOf(device) else emptyList()
        override suspend fun scanFiles(
            device: ExternalStorageDevice,
            onProgress: (ScanProgress) -> Unit,
        ): List<StorageFileItem> {
            onProgress(ScanProgress(deviceLabel = device.label, percentage = 100, filesFound = items.count { !it.isDirectory }))
            return items
        }
        override suspend fun isDeviceStillConnected(device: ExternalStorageDevice) = connected
        override suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult {
            if (!connected || failOnFile == item.name) {
                connected = false
                throw IOException("USB storage detached")
            }
            val bytes = ByteArray(item.sizeBytes.toInt().coerceAtLeast(1)) { 1 }
            return OpenFileResult(ByteArrayInputStream(bytes), item.sizeBytes)
        }
    }

    private class FakeDriveClient(
        val existingFiles: MutableMap<String, MutableList<DriveFileMetadata>> = mutableMapOf(),
    ) : DriveClient {
        private val lock = Any()
        private val inFlightCount = AtomicInteger(0)
        private val maxInFlight = AtomicInteger(0)

        val uploadedNames = mutableListOf<String>()
        val overwrittenIds = mutableListOf<String>()
        var uploadDelayMs: Long = 0L

        val maxObservedConcurrency: Int get() = maxInFlight.get()

        override suspend fun listFolders(parentFolderId: String) = emptyList<DriveFolder>()
        override suspend fun ensureFolderPath(rootFolderId: String, subPath: String) =
            DriveFolder(id = "folder_$subPath", name = subPath, parentId = rootFolderId)

        override suspend fun listFilesInFolder(folderId: String): List<DriveFileMetadata> =
            synchronized(lock) { existingFiles[folderId].orEmpty().toList() }

        override suspend fun uploadFile(
            folderId: String,
            fileName: String,
            mimeType: String,
            sizeBytes: Long,
            existingFileIdToOverwrite: String?,
            openStream: suspend () -> OpenFileResult,
            onBytesTransferred: (bytesSent: Long) -> Unit,
        ): DriveFileMetadata {
            val current = inFlightCount.incrementAndGet()
            maxInFlight.updateAndGet { prev -> maxOf(prev, current) }
            try {
                openStream().stream.use { stream ->
                    stream.read()
                }
                if (uploadDelayMs > 0L) delay(uploadDelayMs)
                onBytesTransferred(sizeBytes)
                val meta = DriveFileMetadata(
                    id = existingFileIdToOverwrite ?: "id_$fileName",
                    name = fileName,
                    folderId = folderId,
                    sizeBytes = sizeBytes,
                    md5Checksum = "md5_$fileName",
                    modifiedTimeMillis = 50_000L,
                )
                synchronized(lock) {
                    uploadedNames.add(fileName)
                    if (existingFileIdToOverwrite != null) overwrittenIds.add(existingFileIdToOverwrite)
                    existingFiles.getOrPut(folderId) { mutableListOf() }.apply {
                        removeAll { it.id == meta.id }
                        add(meta)
                    }
                }
                return meta
            } finally {
                inFlightCount.decrementAndGet()
            }
        }
    }

    private class FakeUploadedStore : UploadedFileStore {
        private val lock = Any()
        private val map = mutableMapOf<String, UploadedFileRecord>()
        override suspend fun findRecord(localRelativePath: String, cameraOrigin: String) =
            synchronized(lock) { map["$cameraOrigin::$localRelativePath"] }
        override suspend fun saveRecord(record: UploadedFileRecord) {
            synchronized(lock) { map["${record.cameraOrigin}::${record.localRelativePath}"] = record }
        }
        override suspend fun clearAll() = synchronized(lock) { map.clear() }
    }

    private class FakeRuleStore(private var rules: List<CameraRule> = DefaultCameraRules.all) : CameraRuleStore {
        override suspend fun getRules() = rules
        override suspend fun upsertRule(rule: CameraRule) { rules = rules + rule }
        override suspend fun deleteRule(ruleId: String) { rules = rules.filterNot { it.id == ruleId } }
        override suspend fun resetDefaults() { rules = DefaultCameraRules.all }
    }

    private class FakeLogStore : EventLogStore {
        val entries = MutableStateFlow<List<EventLogEntry>>(emptyList())
        override fun observeLogs(): Flow<List<EventLogEntry>> = entries
        override suspend fun append(entry: EventLogEntry) { entries.value = entries.value + entry }
        override suspend fun clearLogs() { entries.value = emptyList() }
    }

    private class FakeNetwork(var allowed: Boolean = true) : NetworkStatusProvider {
        override fun isNetworkAllowed(policy: NetworkPolicy) = allowed
        override fun currentNetworkSummary() = if (allowed) "Wi-Fi" else "Datos móviles"
    }

    private val sampleDevice = ExternalStorageDevice("sd1", "Nikon SD", "content://sd1", 64_000L, 32_000L)
    private val defaultConfig = BackupConfig("root_1", "Backups", NetworkPolicy.WIFI_ONLY)

    @Test
    fun `blocks backup when network policy disallows cellular`() = runTest {
        val engine = createEngine(
            storage = FakeStorageRepo(sampleDevice, emptyList()),
            drive = FakeDriveClient(),
            network = FakeNetwork(allowed = false),
        )
        engine.startBackup(sampleDevice, defaultConfig)
        val state = engine.state.value
        assertTrue(state is BackupState.Failed)
        assertTrue((state as BackupState.Failed).error is BackupError.NetworkPolicyBlocked)
    }

    @Test
    fun `prompts for unknown camera origin and continues once user supplies folder`() = runTest {
        val items = listOf(
            StorageFileItem("1", "foto.jpg", "Misc/foto.jpg", "Misc", false, 1024L, 1000L),
        )
        val drive = FakeDriveClient()
        val engine = createEngine(
            storage = FakeStorageRepo(sampleDevice, items),
            drive = drive,
        )

        val job = launch { engine.startBackup(sampleDevice, defaultConfig) }
        val awaiting = engine.state.first { it is BackupState.AwaitingUnknownOrigin }
        assertTrue(awaiting is BackupState.AwaitingUnknownOrigin)

        engine.submitUnknownOriginFolder("mis_fotos", saveAsRule = false)
        job.join()

        val finalState = engine.state.value
        assertTrue(finalState is BackupState.Completed)
        assertEquals("mis_fotos", (finalState as BackupState.Completed).originFolder)
        assertEquals(listOf("foto.jpg"), drive.uploadedNames)
    }

    @Test
    fun `handles FileZilla conflict policy OVERWRITE_ALL across multiple modified files`() = runTest {
        val items = listOf(
            StorageFileItem("d", "100GOPRO", "DCIM/100GOPRO", "DCIM", true, 0L, 1000L),
            StorageFileItem("1", "GX010001.MP4", "DCIM/100GOPRO/GX010001.MP4", "DCIM/100GOPRO", false, 2000L, 9000L),
            StorageFileItem("2", "GX010002.MP4", "DCIM/100GOPRO/GX010002.MP4", "DCIM/100GOPRO", false, 3000L, 9000L),
        )
        val drive = FakeDriveClient(
            existingFiles = mutableMapOf(
                "folder_gopro" to mutableListOf(
                    DriveFileMetadata("remote_1", "GX010001.MP4", "folder_gopro", 1000L, null, 1000L),
                    DriveFileMetadata("remote_2", "GX010002.MP4", "folder_gopro", 1000L, null, 1000L),
                ),
            ),
        )
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        val job = launch { engine.startBackup(sampleDevice, defaultConfig) }
        engine.state.first { it is BackupState.AwaitingConflictResolution }
        engine.submitConflictResolution(
            ConflictResolution(ConflictAction.OVERWRITE, ConflictSessionPolicy.OVERWRITE_ALL),
        )
        job.join()

        assertTrue(engine.state.value is BackupState.Completed)
        assertEquals(2, drive.overwrittenIds.size)
        assertEquals(setOf("remote_1", "remote_2"), drive.overwrittenIds.toSet())
    }

    @Test
    fun `aborts cleanly when user triggers abort`() = runTest {
        val items = listOf(
            StorageFileItem("d", "100NCZ50", "DCIM/100NCZ50", "DCIM", true, 0L, 1000L),
            StorageFileItem("1", "DSC_0001.NEF", "DCIM/100NCZ50/DSC_0001.NEF", "DCIM/100NCZ50", false, 5000L, 1000L),
            StorageFileItem("2", "DSC_0002.NEF", "DCIM/100NCZ50/DSC_0002.NEF", "DCIM/100NCZ50", false, 5000L, 1000L),
        )
        val drive = FakeDriveClient().apply { uploadDelayMs = 200L }
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        val job = launch { engine.startBackup(sampleDevice, defaultConfig) }
        engine.state.first { it is BackupState.Uploading }
        engine.abortBackup()
        job.join()

        assertTrue(engine.state.value is BackupState.Aborted)
    }

    @Test
    fun `detects external storage disconnection mid-transfer and emits StorageDisconnected`() = runTest {
        val items = listOf(
            StorageFileItem("d", "100NCZ50", "DCIM/100NCZ50", "DCIM", true, 0L, 1000L),
            StorageFileItem("1", "DSC_0001.NEF", "DCIM/100NCZ50/DSC_0001.NEF", "DCIM/100NCZ50", false, 4096L, 1000L),
        )
        val storage = FakeStorageRepo(sampleDevice, items, failOnFile = "DSC_0001.NEF")
        val logStore = FakeLogStore()
        val engine = createEngine(storage, FakeDriveClient(), logStore = logStore)

        engine.startBackup(sampleDevice, defaultConfig)

        val state = engine.state.value
        assertTrue(state is BackupState.Failed)
        assertTrue((state as BackupState.Failed).error is BackupError.StorageDisconnected)
        assertTrue(logStore.entries.value.isNotEmpty())
    }

    @Test
    fun `uploads multiple files concurrently up to configured maxConcurrentUploads`() = runTest {
        val items = buildList {
            add(StorageFileItem("d", "100NCZ50", "DCIM/100NCZ50", "DCIM", true, 0L, 1000L))
            for (i in 1..6) {
                add(
                    StorageFileItem(
                        "$i",
                        "DSC_000$i.NEF",
                        "DCIM/100NCZ50/DSC_000$i.NEF",
                        "DCIM/100NCZ50",
                        false,
                        2048L,
                        1000L + i,
                    ),
                )
            }
        }
        val drive = FakeDriveClient().apply { uploadDelayMs = 80L }
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        engine.startBackup(
            sampleDevice,
            defaultConfig.copy(maxConcurrentUploads = 3),
        )

        val finalState = engine.state.value
        assertTrue(finalState is BackupState.Completed)
        val completed = finalState as BackupState.Completed
        assertEquals(6, completed.progress.completedFiles)
        assertEquals(6, drive.uploadedNames.size)
        assertEquals(completed.progress.totalBytes, completed.progress.uploadedBytes)
        assertTrue(
            "Expected parallel uploads between 2 and 3, observed ${drive.maxObservedConcurrency}",
            drive.maxObservedConcurrency in 2..3,
        )
    }

    @Test
    fun `respects sequential mode when maxConcurrentUploads is 1`() = runTest {
        val items = listOf(
            StorageFileItem("d", "100NCZ50", "DCIM/100NCZ50", "DCIM", true, 0L, 1000L),
            StorageFileItem("1", "DSC_0001.NEF", "DCIM/100NCZ50/DSC_0001.NEF", "DCIM/100NCZ50", false, 1024L, 1000L),
            StorageFileItem("2", "DSC_0002.NEF", "DCIM/100NCZ50/DSC_0002.NEF", "DCIM/100NCZ50", false, 1024L, 1001L),
            StorageFileItem("3", "DSC_0003.NEF", "DCIM/100NCZ50/DSC_0003.NEF", "DCIM/100NCZ50", false, 1024L, 1002L),
        )
        val drive = FakeDriveClient().apply { uploadDelayMs = 40L }
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        engine.startBackup(
            sampleDevice,
            defaultConfig.copy(maxConcurrentUploads = 1),
        )

        assertTrue(engine.state.value is BackupState.Completed)
        assertEquals(1, drive.maxObservedConcurrency)
        assertEquals(listOf("DSC_0001.NEF", "DSC_0002.NEF", "DSC_0003.NEF"), drive.uploadedNames)
    }

    @Test
    fun `aggregates live progress across parallel uploads and aborts all workers cleanly`() = runTest {
        val items = buildList {
            add(StorageFileItem("d", "100NCZ50", "DCIM/100NCZ50", "DCIM", true, 0L, 1000L))
            for (i in 1..6) {
                add(
                    StorageFileItem(
                        "$i",
                        "DSC_000$i.NEF",
                        "DCIM/100NCZ50/DSC_000$i.NEF",
                        "DCIM/100NCZ50",
                        false,
                        4096L,
                        1000L + i,
                    ),
                )
            }
        }
        val drive = FakeDriveClient().apply { uploadDelayMs = 150L }
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        val job = launch {
            engine.startBackup(sampleDevice, defaultConfig.copy(maxConcurrentUploads = 3))
        }
        val uploadingState = engine.state.first {
            it is BackupState.Uploading && it.progress.activeUploadsCount >= 2
        } as BackupState.Uploading
        assertEquals(3, uploadingState.progress.maxConcurrentUploads)

        engine.abortBackup()
        job.join()

        assertTrue(engine.state.value is BackupState.Aborted)
        assertTrue(drive.uploadedNames.size < 6)
    }

    @Test
    fun `skipping conflicted files updates filesToUpload and totalBytes`() = runTest {
        val items = listOf(
            StorageFileItem("d", "100GOPRO", "DCIM/100GOPRO", "DCIM", true, 0L, 1000L),
            StorageFileItem("1", "GX010001.MP4", "DCIM/100GOPRO/GX010001.MP4", "DCIM/100GOPRO", false, 2000L, 9000L),
            StorageFileItem("2", "GX010002.MP4", "DCIM/100GOPRO/GX010002.MP4", "DCIM/100GOPRO", false, 3000L, 9000L),
            StorageFileItem("3", "GX010003.MP4", "DCIM/100GOPRO/GX010003.MP4", "DCIM/100GOPRO", false, 1500L, 9000L),
        )
        val drive = FakeDriveClient(
            existingFiles = mutableMapOf(
                "folder_gopro" to mutableListOf(
                    DriveFileMetadata("remote_1", "GX010001.MP4", "folder_gopro", 1000L, null, 1000L),
                    DriveFileMetadata("remote_2", "GX010002.MP4", "folder_gopro", 1000L, null, 1000L),
                ),
            ),
        )
        val engine = createEngine(FakeStorageRepo(sampleDevice, items), drive)

        val job = launch {
            engine.startBackup(
                sampleDevice,
                defaultConfig.copy(maxConcurrentUploads = 1),
            )
        }
        engine.state.first { it is BackupState.AwaitingConflictResolution }
        engine.submitConflictResolution(
            ConflictResolution(ConflictAction.SKIP, ConflictSessionPolicy.SKIP_ALL),
        )
        job.join()

        val finalState = engine.state.value
        assertTrue(finalState is BackupState.Completed)
        val p = (finalState as BackupState.Completed).progress
        assertEquals(3, p.totalFiles)
        assertEquals(2, p.skippedFiles)
        assertEquals(1, p.completedFiles)
        assertEquals(1, p.filesToUpload)
        assertEquals(0, p.remainingFilesToUpload)
        assertEquals(1500L, p.totalBytes)
        assertEquals(1500L, p.uploadedBytes)
        assertEquals(100, p.percentage)
        assertEquals(listOf("GX010003.MP4"), drive.uploadedNames)
    }

    private fun createEngine(
        storage: ExternalStorageRepository,
        drive: DriveClient,
        network: NetworkStatusProvider = FakeNetwork(true),
        logStore: EventLogStore = FakeLogStore(),
    ): BackupEngine {
        val uploaded = FakeUploadedStore()
        return BackupEngine(
            storageRepository = storage,
            driveClient = drive,
            uploadedFileStore = uploaded,
            cameraRuleStore = FakeRuleStore(),
            eventLogStore = logStore,
            networkStatusProvider = network,
            cameraDetector = CameraDetector(),
            conflictResolver = ConflictResolver(),
            backupPlanner = BackupPlanner(uploaded),
            errorHandler = BackupErrorHandler(),
            telemetryCalculator = TransferTelemetryCalculator(),
        )
    }
}
