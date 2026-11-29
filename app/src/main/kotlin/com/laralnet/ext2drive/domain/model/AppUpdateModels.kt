package com.laralnet.ext2drive.domain.model

enum class UpdateCheckFrequency(
    val label: String,
    val description: String,
    val intervalMillis: Long,
) {
    MANUAL("Solo manual", "Solo busca actualizaciones cuando tú lo pulses", Long.MAX_VALUE),
    ON_APP_START("Al abrir la app", "Comprueba si hay nueva versión cada vez que abres Ext2Drive", 0L),
    DAILY("Diaria", "Comprueba automáticamente una vez al día", 24L * 60 * 60 * 1000),
    WEEKLY("Semanal", "Comprueba automáticamente una vez a la semana", 7L * 24 * 60 * 60 * 1000),
}

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val publishedAt: String,
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val currentVersion: String) : AppUpdateState
    data class UpdateAvailable(val release: ReleaseUpdateInfo) : AppUpdateState
    data class Downloading(
        val release: ReleaseUpdateInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : AppUpdateState {
        val fraction: Float
            get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    data class ReadyToInstall(
        val release: ReleaseUpdateInfo,
        val apkAbsolutePath: String,
    ) : AppUpdateState

    data class Error(val message: String) : AppUpdateState
}
