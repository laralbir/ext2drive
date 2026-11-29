package com.laralnet.ext2drive.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import com.laralnet.ext2drive.Ext2DriveApplication
import com.laralnet.ext2drive.domain.model.BackupMode
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.LogLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Listens for USB OTG and removable media attach/detach events to immediately abort active
 * transfers on physical removal or trigger automatic backups when configured.
 */
class ExternalStorageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? Ext2DriveApplication ?: return
        val container = app.container
        val action = intent.action ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    Intent.ACTION_MEDIA_UNMOUNTED,
                    Intent.ACTION_MEDIA_EJECT,
                    Intent.ACTION_MEDIA_BAD_REMOVAL,
                    UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                        container.safStorageRepository.notifyExternalMediaChanged(connected = false)
                        container.eventLogStore.append(
                            EventLogEntry(
                                id = UUID.randomUUID().toString(),
                                timestampMillis = System.currentTimeMillis(),
                                level = LogLevel.WARNING,
                                category = "Hardware USB/SD",
                                title = "Unidad externa desconectada",
                                message = "Se detectó extracción o desconexión de almacenamiento externo ($action).",
                            ),
                        )
                    }
                    Intent.ACTION_MEDIA_MOUNTED,
                    UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                        container.safStorageRepository.notifyExternalMediaChanged(connected = true)
                        val settings = container.settingsRepository.settings.first()
                        val devices = container.storageRepository.getConnectedDevices()
                        val engineIdle = container.backupEngine.state.value is BackupState.Idle
                        if (settings.backupMode == BackupMode.AUTOMATIC && devices.isNotEmpty() && engineIdle) {
                            BackupForegroundService.startBackup(
                                context,
                                BackupLaunchPayload(deviceId = devices.first().id, backupAll = true),
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
