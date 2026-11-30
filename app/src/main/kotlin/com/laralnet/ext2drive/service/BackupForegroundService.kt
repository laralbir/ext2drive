package com.laralnet.ext2drive.service

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.laralnet.ext2drive.Ext2DriveApplication
import com.laralnet.ext2drive.domain.model.BackupConfig
import com.laralnet.ext2drive.domain.model.BackupSelection
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.ExternalStorageDevice
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupLaunchPayload(
    val deviceId: String,
    val selectedRelativePaths: List<String> = emptyList(),
    val backupAll: Boolean = true,
    val overrideOriginFolder: String? = null,
)

class BackupForegroundService : LifecycleService() {

    private var activeJob: Job? = null
    private var stateCollectorJob: Job? = null

    override fun onBind(intent: Intent): IBinder? = super.onBind(intent)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val app = application as Ext2DriveApplication
        val container = app.container
        val notif = container.notificationManager

        when (intent?.action) {
            ACTION_ABORT_BACKUP -> {
                container.backupEngine.abortBackup()
                activeJob?.cancel()
                return START_NOT_STICKY
            }
            ACTION_START_BACKUP -> {
                val rawPayload = intent.getStringExtra(EXTRA_LAUNCH_PAYLOAD)
                val payload = rawPayload?.let {
                    runCatching { Json.decodeFromString<BackupLaunchPayload>(it) }.getOrNull()
                }
                startForegroundCompat(notif.buildInitialNotification("almacenamiento externo"))
                observeEngineForNotifications(container)

                activeJob?.cancel()
                activeJob = lifecycleScope.launch {
                    val devices = container.storageRepository.getConnectedDevices()
                    val device: ExternalStorageDevice? = if (payload != null) {
                        devices.firstOrNull { it.id == payload.deviceId } ?: devices.firstOrNull()
                    } else {
                        devices.firstOrNull()
                    }
                    if (device == null) {
                        notif.notifyActionRequired(
                            "Sin tarjeta conectada",
                            "Conecta una tarjeta SD o unidad USB antes de iniciar el backup.",
                        )
                        stopSelfSafely(notif)
                        return@launch
                    }

                    val settings = container.settingsRepository.settings.first()
                    val config = BackupConfig(
                        rootDriveFolderId = settings.rootDriveFolderId,
                        rootDriveFolderName = settings.rootDriveFolderName,
                        networkPolicy = settings.networkPolicy,
                        backupMode = settings.backupMode,
                        selection = BackupSelection(
                            backupAll = payload?.backupAll ?: true,
                            selectedRelativePaths = payload?.selectedRelativePaths?.toSet() ?: emptySet(),
                        ),
                        overrideOriginFolder = payload?.overrideOriginFolder,
                        maxConcurrentUploads = settings.maxConcurrentUploads,
                    )
                    container.backupEngine.startBackup(device, config)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun observeEngineForNotifications(container: com.laralnet.ext2drive.AppContainer) {
        val notif = container.notificationManager
        stateCollectorJob?.cancel()
        stateCollectorJob = lifecycleScope.launch {
            container.backupEngine.state.collect { state ->
                when (state) {
                    is BackupState.Scanning -> {
                        val sp = state.scanProgress
                        if (sp != null) {
                            notif.updateScanProgress(sp)
                        } else {
                            notif.buildInitialNotification(state.deviceLabel)
                        }
                    }
                    is BackupState.Uploading -> {
                        notif.updateProgress(state.progress)
                    }
                    is BackupState.AwaitingUnknownOrigin -> {
                        notif.notifyActionRequired(
                            "Origen no reconocido",
                            "Abre Ext2Drive para indicar en qué carpeta de Drive guardar ${state.deviceLabel}.",
                        )
                    }
                    is BackupState.AwaitingConflictResolution -> {
                        notif.notifyActionRequired(
                            "Archivo modificado detectado",
                            "Elige si sobreescribir u omitir ${state.conflict.localFile.name}.",
                        )
                    }
                    is BackupState.Completed -> {
                        notif.notifyCompleted(state.progress, state.originFolder)
                        stopSelfSafely(notif)
                    }
                    is BackupState.Aborted -> {
                        notif.notifyActionRequired("Backup abortado", "La operación se detuvo de forma segura.")
                        stopSelfSafely(notif)
                    }
                    is BackupState.Failed -> {
                        notif.notifyError(state.error)
                        stopSelfSafely(notif)
                    }
                    BackupState.Idle -> Unit
                }
            }
        }
    }

    private fun startForegroundCompat(notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                BackupNotificationManager.NOTIFICATION_ID_PROGRESS,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(BackupNotificationManager.NOTIFICATION_ID_PROGRESS, notification)
        }
    }

    private fun stopSelfSafely(notif: BackupNotificationManager) {
        notif.cancelProgressNotification()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        const val ACTION_START_BACKUP = "com.laralnet.ext2drive.action.START_BACKUP"
        const val ACTION_ABORT_BACKUP = "com.laralnet.ext2drive.action.ABORT_BACKUP"
        const val EXTRA_LAUNCH_PAYLOAD = "extra_launch_payload"

        fun startBackup(context: Context, payload: BackupLaunchPayload) {
            val intent = Intent(context, BackupForegroundService::class.java).apply {
                action = ACTION_START_BACKUP
                putExtra(EXTRA_LAUNCH_PAYLOAD, Json.encodeToString(payload))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun abortBackup(context: Context) {
            val intent = Intent(context, BackupForegroundService::class.java).apply {
                action = ACTION_ABORT_BACKUP
            }
            context.startService(intent)
        }
    }
}
