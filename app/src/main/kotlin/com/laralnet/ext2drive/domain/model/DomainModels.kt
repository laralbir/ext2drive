package com.laralnet.ext2drive.domain.model

import java.io.InputStream

enum class FileCategory {
    PHOTO,
    VIDEO,
    RAW_PHOTO,
    DOCUMENT,
    OTHER,
}

enum class NetworkPolicy(val label: String, val description: String) {
    WIFI_ONLY("Solo Wi-Fi", "Evita consumir datos móviles al subir archivos pesados"),
    WIFI_AND_CELLULAR("Wi-Fi y datos móviles", "Permite hacer copias incluso sin Wi-Fi"),
}

enum class BackupMode(val label: String, val description: String) {
    MANUAL("Manual", "Tú decides cuándo pulsar Iniciar Backup"),
    AUTOMATIC("Automático", "Inicia el respaldo automáticamente al conectar la tarjeta"),
}

data class ExternalStorageDevice(
    val id: String,
    val label: String,
    val uriString: String,
    val totalBytes: Long,
    val freeBytes: Long,
    val isConnected: Boolean = true,
    val isSimulated: Boolean = false,
) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0L)
}

data class ScanProgress(
    val deviceLabel: String,
    val percentage: Int = 0,
    val filesFound: Int = 0,
    val foldersScanned: Int = 0,
    val totalFoldersDiscovered: Int = 1,
    val totalBytesFound: Long = 0L,
    val currentPath: String = "",
) {
    val fraction: Float get() = (percentage / 100f).coerceIn(0f, 1f)
}

data class DetectedRemovableVolume(
    val id: String,
    val label: String,
    val uuid: String? = null,
    val isAlreadyAuthorized: Boolean = false,
    val matchedAuthorizedDeviceId: String? = null,
)

data class StorageFileItem(
    val id: String,
    val name: String,
    val relativePath: String,
    val parentPath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val mimeType: String = "application/octet-stream",
    val category: FileCategory = FileCategory.OTHER,
    val md5Checksum: String? = null,
)

data class CameraRule(
    val id: String,
    val name: String,
    val targetFolder: String,
    val folderPatterns: List<String>,
    val fileExtensions: List<String>,
    val filenamePrefixes: List<String> = emptyList(),
    val priority: Int = 100,
    val isCustom: Boolean = false,
    val isEnabled: Boolean = true,
)

sealed interface CameraDetectionResult {
    data class Detected(
        val originKey: String,
        val displayName: String,
        val ruleId: String,
        val matchedReason: String,
    ) : CameraDetectionResult

    data object Unknown : CameraDetectionResult
}

data class DriveAccount(
    val email: String,
    val displayName: String,
    val isDemo: Boolean = false,
)

data class DriveFolder(
    val id: String,
    val name: String,
    val parentId: String? = null,
)

data class DriveFileMetadata(
    val id: String,
    val name: String,
    val folderId: String,
    val sizeBytes: Long,
    val md5Checksum: String? = null,
    val modifiedTimeMillis: Long = 0L,
)

data class UploadedFileRecord(
    val id: String,
    val localRelativePath: String,
    val cameraOrigin: String,
    val driveFileId: String,
    val driveFolderId: String,
    val fileSizeBytes: Long,
    val lastModifiedMillis: Long,
    val md5Checksum: String?,
    val uploadedAtMillis: Long,
)

enum class ConflictAction {
    OVERWRITE,
    SKIP,
    RENAME,
}

enum class ConflictSessionPolicy {
    ASK,
    OVERWRITE_ALL,
    SKIP_ALL,
    RENAME_ALL,
    OVERWRITE_IF_NEWER,
    OVERWRITE_IF_SIZE_DIFFERS,
}

data class ConflictResolution(
    val action: ConflictAction,
    val sessionPolicy: ConflictSessionPolicy = ConflictSessionPolicy.ASK,
)

data class ConflictItem(
    val localFile: StorageFileItem,
    val existingRemote: DriveFileMetadata?,
    val localRecord: UploadedFileRecord?,
    val reason: String,
)

enum class PlannedAction {
    UPLOAD,
    SKIP_ALREADY_UPLOADED,
    CONFLICT,
}

data class PlannedFileTask(
    val file: StorageFileItem,
    val action: PlannedAction,
    val existingRemote: DriveFileMetadata? = null,
    val localRecord: UploadedFileRecord? = null,
    val conflictReason: String? = null,
)

data class BackupPlan(
    val tasks: List<PlannedFileTask>,
    val totalFilesScanned: Int,
    val toUploadCount: Int,
    val skippedAlreadyUploadedCount: Int,
    val conflictCount: Int,
    val totalUploadBytes: Long,
)

data class BackupSelection(
    val backupAll: Boolean = true,
    val selectedRelativePaths: Set<String> = emptySet(),
)

object UploadConcurrency {
    const val MIN = 1
    const val MAX = 6
    const val DEFAULT = 3
    val OPTIONS: List<Int> = listOf(1, 2, 3, 4, 6)
    fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)
}

data class BackupConfig(
    val rootDriveFolderId: String,
    val rootDriveFolderName: String,
    val networkPolicy: NetworkPolicy = NetworkPolicy.WIFI_ONLY,
    val backupMode: BackupMode = BackupMode.MANUAL,
    val selection: BackupSelection = BackupSelection(),
    val overrideOriginFolder: String? = null,
    val maxConcurrentUploads: Int = UploadConcurrency.DEFAULT,
)

enum class FileQueueStatus {
    PENDING,
    UPLOADING,
    COMPLETED,
    SKIPPED,
    FAILED,
}

data class FileTransferProgress(
    val relativePath: String,
    val fileName: String,
    val totalBytes: Long,
    val transferredBytes: Long,
    val status: FileQueueStatus,
    val note: String? = null,
) {
    val fraction: Float
        get() = if (totalBytes <= 0L) {
            if (status == FileQueueStatus.COMPLETED) 1f else 0f
        } else {
            (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }
}

data class BackupProgress(
    val totalFiles: Int = 0,
    val completedFiles: Int = 0,
    val skippedFiles: Int = 0,
    val failedFiles: Int = 0,
    val totalBytes: Long = 0L,
    val uploadedBytes: Long = 0L,
    val speedBytesPerSecond: Long = 0L,
    val estimatedRemainingSeconds: Long? = null,
    val currentFileName: String? = null,
    val currentFileRelativePath: String? = null,
    val currentOriginFolder: String? = null,
    val activeUploadsCount: Int = 0,
    val maxConcurrentUploads: Int = UploadConcurrency.DEFAULT,
    val queue: List<FileTransferProgress> = emptyList(),
) {
    val percentage: Int
        get() = if (totalBytes <= 0L) {
            if (totalFiles > 0 && completedFiles + skippedFiles >= totalFiles) 100 else 0
        } else {
            ((uploadedBytes.toDouble() / totalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        }

    val fraction: Float
        get() = if (totalBytes <= 0L) {
            if (totalFiles > 0 && completedFiles + skippedFiles >= totalFiles) 1f else 0f
        } else {
            (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }

    val filesToUpload: Int get() = (totalFiles - skippedFiles).coerceAtLeast(0)
    val remainingFilesToUpload: Int get() = (filesToUpload - completedFiles - failedFiles).coerceAtLeast(0)
}

sealed interface BackupError {
    val title: String
    val userMessage: String
    val technicalDetail: String
    val isRetryable: Boolean
    val suggestedAction: String

    data class StorageDisconnected(
        override val technicalDetail: String = "External volume detached or unreadable",
    ) : BackupError {
        override val title: String = "Almacenamiento desconectado"
        override val userMessage: String = "Se ha desconectado la tarjeta SD o unidad USB durante la copia."
        override val isRetryable: Boolean = false
        override val suggestedAction: String = "Vuelve a conectar la tarjeta con firmeza e inicia el backup de nuevo; los archivos ya subidos se omitirán automáticamente."
    }

    data class NetworkPolicyBlocked(
        override val technicalDetail: String = "Current connection is metered/cellular while WIFI_ONLY is active",
    ) : BackupError {
        override val title: String = "Esperando conexión Wi-Fi"
        override val userMessage: String = "Tu configuración solo permite copias con Wi-Fi y ahora mismo estás usando datos o sin red."
        override val isRetryable: Boolean = true
        override val suggestedAction: String = "Conéctate a una red Wi-Fi o permite datos móviles en Ajustes."
    }

    data class AuthExpired(
        override val technicalDetail: String = "OAuth token expired or missing (401)",
    ) : BackupError {
        override val title: String = "Sesión de Google caducada"
        override val userMessage: String = "Tu autorización con Google Drive ha caducado o no está activa."
        override val isRetryable: Boolean = false
        override val suggestedAction: String = "Ve a Ajustes y vuelve a seleccionar tu cuenta de Google Drive."
    }

    data class DriveQuotaExceeded(
        override val technicalDetail: String = "Google Drive storage quota exceeded (507/403)",
    ) : BackupError {
        override val title: String = "Espacio lleno en Google Drive"
        override val userMessage: String = "No queda suficiente espacio libre en tu cuenta de Google Drive para este archivo."
        override val isRetryable: Boolean = false
        override val suggestedAction: String = "Libera espacio en Google Drive o selecciona menos archivos."
    }

    data class NetworkTimeout(
        override val technicalDetail: String,
    ) : BackupError {
        override val title: String = "Conexión lenta o inestable"
        override val userMessage: String = "No se pudo completar la subida tras varios reintentos por caída o lentitud de red."
        override val isRetryable: Boolean = true
        override val suggestedAction: String = "Comprueba tu cobertura e inténtalo de nuevo."
    }

    data class PermissionDenied(
        override val technicalDetail: String,
    ) : BackupError {
        override val title: String = "Permiso insuficiente"
        override val userMessage: String = "Android o Google Drive no permiten acceder a este elemento."
        override val isRetryable: Boolean = false
        override val suggestedAction: String = "Vuelve a conceder acceso a la tarjeta desde Inicio."
    }

    data class UnknownFailure(
        override val technicalDetail: String,
    ) : BackupError {
        override val title: String = "Error inesperado"
        override val userMessage: String = "Ocurrió un problema inesperado al procesar el respaldo."
        override val isRetryable: Boolean = true
        override val suggestedAction: String = "Consulta el registro de eventos para más detalles."
    }
}

sealed interface BackupState {
    data object Idle : BackupState
    data class Scanning(
        val deviceLabel: String,
        val scanProgress: ScanProgress? = null,
    ) : BackupState
    data class AwaitingUnknownOrigin(
        val deviceLabel: String,
        val samplePaths: List<String>,
    ) : BackupState

    data class Uploading(val progress: BackupProgress) : BackupState
    data class AwaitingConflictResolution(
        val conflict: ConflictItem,
        val progress: BackupProgress,
    ) : BackupState

    data class Completed(val progress: BackupProgress, val originFolder: String) : BackupState
    data class Aborted(val progress: BackupProgress) : BackupState
    data class Failed(val error: BackupError, val progress: BackupProgress) : BackupState
}

enum class LogLevel {
    INFO,
    WARNING,
    ERROR,
}

data class EventLogEntry(
    val id: String,
    val timestampMillis: Long,
    val level: LogLevel,
    val category: String,
    val title: String,
    val message: String,
    val technicalDetail: String? = null,
)

data class ThirdPartyLibrary(
    val name: String,
    val groupArtifact: String,
    val version: String,
    val license: String,
    val description: String,
    val url: String,
)

data class OpenFileResult(
    val stream: InputStream,
    val sizeBytes: Long,
)
