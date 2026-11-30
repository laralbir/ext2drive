package com.laralnet.ext2drive.data.storage

import com.laralnet.ext2drive.domain.ScanProgressTracker
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.model.ScanProgress
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.port.ExternalStorageRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.ByteArrayInputStream
import java.io.IOException

enum class DemoCardProfile(val title: String, val subtitle: String) {
    NIKON_Z50II("Nikon Z50II (SD 64 GB)", "RAW .NEF + JPEG en DCIM/100NCZ50"),
    GOPRO_HERO9("GoPro HERO 9 Black (128 GB)", "Vídeos 4K GX*.MP4 en DCIM/100GOPRO"),
    INSTA360_X4("Insta360 X4 (256 GB)", "Vídeos 360° .insv y fotos .insp en Camera01"),
    UNKNOWN_USB("Pendrive Viaje (32 GB)", "Carpetas sin firma de cámara conocida"),
}

/**
 * Simulated external storage repository enabling realistic demos and QA testing on emulators
 * or devices without an OTG card reader attached.
 */
class SimulatedStorageRepository(
    private val scanStepDelayMillis: Long = 0L,
) : ExternalStorageRepository {

    private val _connectionEvents = MutableSharedFlow<Boolean>(extraBufferCapacity = 8)
    override val connectionEvents: Flow<Boolean> = _connectionEvents.asSharedFlow()

    private var activeProfile: DemoCardProfile? = DemoCardProfile.NIKON_Z50II
    private var connected: Boolean = true
    private var modifiedBoostBytes: Long = 0L

    fun selectProfile(profile: DemoCardProfile) {
        activeProfile = profile
        connected = true
        modifiedBoostBytes = 0L
        _connectionEvents.tryEmit(true)
    }

    fun simulateDisconnect() {
        connected = false
        _connectionEvents.tryEmit(false)
    }

    fun reconnectCurrentProfile() {
        if (activeProfile == null) activeProfile = DemoCardProfile.NIKON_Z50II
        connected = true
        _connectionEvents.tryEmit(true)
    }

    fun simulateFileModified() {
        modifiedBoostBytes += 1_250_000L
    }

    fun currentProfile(): DemoCardProfile? = if (connected) activeProfile else null

    override suspend fun getConnectedDevices(): List<ExternalStorageDevice> {
        val profile = activeProfile ?: return emptyList()
        if (!connected) return emptyList()
        return listOf(buildDevice(profile))
    }

    override suspend fun scanFiles(
        device: ExternalStorageDevice,
        onProgress: (ScanProgress) -> Unit,
    ): List<StorageFileItem> {
        if (!connected) return emptyList()
        val profile = activeProfile ?: return emptyList()
        val items = buildItems(profile, modifiedBoostBytes)
        val tracker = ScanProgressTracker(device.label)
        onProgress(tracker.snapshot())

        val parentGroups = items.groupBy { it.parentPath }
        val dirs = listOf("") + items.filter { it.isDirectory }.map { it.relativePath }
        for (dirPath in dirs) {
            val children = parentGroups[dirPath].orEmpty()
            val childDirs = children.count { it.isDirectory }
            val childFiles = children.count { !it.isDirectory }
            onProgress(tracker.onDirectoryListed(dirPath, childDirs, childFiles))
            for (child in children) {
                if (!child.isDirectory) {
                    if (scanStepDelayMillis > 0L) delay(scanStepDelayMillis)
                    onProgress(tracker.onFileDiscovered(child.relativePath, child.sizeBytes))
                }
            }
            onProgress(tracker.onDirectoryCompleted(dirPath))
        }
        onProgress(tracker.finish())
        return items
    }

    override suspend fun isDeviceStillConnected(device: ExternalStorageDevice): Boolean {
        return connected && activeProfile != null
    }

    override suspend fun openFileStream(device: ExternalStorageDevice, item: StorageFileItem): OpenFileResult {
        if (!connected) {
            throw IOException("USB storage detached (simulated)")
        }
        val payloadSize = item.sizeBytes.coerceAtMost(256 * 1024L).toInt().coerceAtLeast(64)
        return OpenFileResult(
            stream = ByteArrayInputStream(ByteArray(payloadSize) { 0x2A }),
            sizeBytes = item.sizeBytes,
        )
    }

    private fun buildDevice(profile: DemoCardProfile): ExternalStorageDevice = when (profile) {
        DemoCardProfile.NIKON_Z50II -> ExternalStorageDevice(
            id = "sim_nikon_z50ii",
            label = "NIKON Z50II SD",
            uriString = "demo://nikon-z50ii",
            totalBytes = 64L * 1024 * 1024 * 1024,
            freeBytes = 42L * 1024 * 1024 * 1024,
            isConnected = true,
            isSimulated = true,
        )
        DemoCardProfile.GOPRO_HERO9 -> ExternalStorageDevice(
            id = "sim_gopro_hero9",
            label = "GOPRO HERO9 SD",
            uriString = "demo://gopro-hero9",
            totalBytes = 128L * 1024 * 1024 * 1024,
            freeBytes = 84L * 1024 * 1024 * 1024,
            isConnected = true,
            isSimulated = true,
        )
        DemoCardProfile.INSTA360_X4 -> ExternalStorageDevice(
            id = "sim_insta360_x4",
            label = "INSTA360 X4 SD",
            uriString = "demo://insta360-x4",
            totalBytes = 256L * 1024 * 1024 * 1024,
            freeBytes = 148L * 1024 * 1024 * 1024,
            isConnected = true,
            isSimulated = true,
        )
        DemoCardProfile.UNKNOWN_USB -> ExternalStorageDevice(
            id = "sim_unknown_usb",
            label = "USB VIAJE 32G",
            uriString = "demo://unknown-usb",
            totalBytes = 32L * 1024 * 1024 * 1024,
            freeBytes = 24L * 1024 * 1024 * 1024,
            isConnected = true,
            isSimulated = true,
        )
    }

    private fun buildItems(profile: DemoCardProfile, boostBytes: Long): List<StorageFileItem> {
        val baseTime = 1_764_440_000_000L + if (boostBytes > 0L) 60_000L else 0L
        return when (profile) {
            DemoCardProfile.NIKON_Z50II -> listOf(
                dir("DCIM", ""),
                dir("DCIM/100NCZ50", "DCIM"),
                file("DCIM/100NCZ50/DSC_0142.NEF", "DCIM/100NCZ50", 24_800_000L + boostBytes, baseTime, "image/x-nikon-nef", FileCategory.RAW_PHOTO),
                file("DCIM/100NCZ50/DSC_0142.JPG", "DCIM/100NCZ50", 8_450_000L, baseTime, "image/jpeg", FileCategory.PHOTO),
                file("DCIM/100NCZ50/DSC_0143.NEF", "DCIM/100NCZ50", 26_120_000L, baseTime + 5_000L, "image/x-nikon-nef", FileCategory.RAW_PHOTO),
                file("DCIM/100NCZ50/DSC_0144.NEF", "DCIM/100NCZ50", 25_340_000L, baseTime + 9_000L, "image/x-nikon-nef", FileCategory.RAW_PHOTO),
                file("DCIM/100NCZ50/DSC_0145.JPG", "DCIM/100NCZ50", 7_920_000L, baseTime + 12_000L, "image/jpeg", FileCategory.PHOTO),
            )
            DemoCardProfile.GOPRO_HERO9 -> listOf(
                dir("DCIM", ""),
                dir("DCIM/100GOPRO", "DCIM"),
                file("DCIM/100GOPRO/GX010088.MP4", "DCIM/100GOPRO", 68_400_000L + boostBytes, baseTime, "video/mp4", FileCategory.VIDEO),
                file("DCIM/100GOPRO/GX010088.LRV", "DCIM/100GOPRO", 4_200_000L, baseTime, "video/mp4", FileCategory.VIDEO),
                file("DCIM/100GOPRO/GX010089.MP4", "DCIM/100GOPRO", 54_100_000L, baseTime + 15_000L, "video/mp4", FileCategory.VIDEO),
                dir("MISC", ""),
                file("MISC/version.txt", "MISC", 420L, baseTime, "text/plain", FileCategory.DOCUMENT),
            )
            DemoCardProfile.INSTA360_X4 -> listOf(
                dir("DCIM", ""),
                dir("DCIM/Camera01", "DCIM"),
                file("DCIM/Camera01/VID_20261129_174012_00_014.insv", "DCIM/Camera01", 82_500_000L + boostBytes, baseTime, "application/octet-stream", FileCategory.VIDEO),
                file("DCIM/Camera01/IMG_20261129_174500_00_015.insp", "DCIM/Camera01", 18_200_000L, baseTime + 4_000L, "image/jpeg", FileCategory.PHOTO),
                file("DCIM/Camera01/LRV_20261129_174012_11_014.lrv", "DCIM/Camera01", 5_800_000L, baseTime + 8_000L, "video/mp4", FileCategory.VIDEO),
                file("DCIM/fileinfo_list.list", "DCIM", 1_024L, baseTime, "application/octet-stream", FileCategory.DOCUMENT),
            )
            DemoCardProfile.UNKNOWN_USB -> listOf(
                dir("Material_Ruta", ""),
                file("Material_Ruta/mapa_ruta.pdf", "Material_Ruta", 4_600_000L + boostBytes, baseTime, "application/pdf", FileCategory.DOCUMENT),
                file("Material_Ruta/clip_dron_recorte.mov", "Material_Ruta", 31_200_000L, baseTime + 5_000L, "video/quicktime", FileCategory.VIDEO),
                file("notas_viaje.txt", "", 2_400L, baseTime, "text/plain", FileCategory.DOCUMENT),
            )
        }
    }

    private fun dir(path: String, parent: String) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = parent,
        isDirectory = true,
        sizeBytes = 0L,
        lastModifiedMillis = 1_764_440_000_000L,
    )

    private fun file(
        path: String,
        parent: String,
        size: Long,
        modified: Long,
        mime: String,
        category: FileCategory,
    ) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = parent,
        isDirectory = false,
        sizeBytes = size,
        lastModifiedMillis = modified,
        mimeType = mime,
        category = category,
    )
}
