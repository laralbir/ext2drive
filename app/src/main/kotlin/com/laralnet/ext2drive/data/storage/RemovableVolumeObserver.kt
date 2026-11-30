package com.laralnet.ext2drive.data.storage

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface RemovableVolumeEvent {
    data class VolumeMounted(val label: String?) : RemovableVolumeEvent
    data class VolumeUnmounted(val label: String?) : RemovableVolumeEvent
    data object UsbDeviceAttached : RemovableVolumeEvent
    data object UsbDeviceDetached : RemovableVolumeEvent
}

/**
 * Observes removable USB OTG drives and SD card readers dynamically while the process is active.
 * Static manifest receivers alone do not reliably receive implicit storage broadcasts on Android 8+.
 */
class RemovableVolumeObserver(
    private val context: Context,
    private val onDisconnectCallback: () -> Unit = {},
) {
    private val _events = MutableSharedFlow<RemovableVolumeEvent>(extraBufferCapacity = 24)
    val events: SharedFlow<RemovableVolumeEvent> = _events.asSharedFlow()

    @Volatile
    private var started = false

    private var storageCallbackRegistered: Any? = null

    private val mediaAndUsbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_MEDIA_MOUNTED -> {
                    _events.tryEmit(RemovableVolumeEvent.VolumeMounted(null))
                }
                Intent.ACTION_MEDIA_UNMOUNTED,
                Intent.ACTION_MEDIA_EJECT,
                Intent.ACTION_MEDIA_REMOVED,
                Intent.ACTION_MEDIA_BAD_REMOVAL -> {
                    onDisconnectCallback()
                    _events.tryEmit(RemovableVolumeEvent.VolumeUnmounted(null))
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    _events.tryEmit(RemovableVolumeEvent.UsbDeviceAttached)
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    onDisconnectCallback()
                    _events.tryEmit(RemovableVolumeEvent.UsbDeviceDetached)
                }
            }
        }
    }

    fun start() {
        if (started) return
        started = true

        val mediaFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addAction(Intent.ACTION_MEDIA_REMOVED)
            addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(
            context,
            mediaAndUsbReceiver,
            mediaFilter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        val usbFilter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(
            context,
            mediaAndUsbReceiver,
            usbFilter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            registerStorageVolumeCallbackApi30()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun registerStorageVolumeCallbackApi30() {
        val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        val callback = object : StorageManager.StorageVolumeCallback() {
            override fun onStateChanged(volume: StorageVolume) {
                if (!volume.isRemovable) return
                val label = volume.getDescription(context)
                when (volume.state) {
                    Environment.MEDIA_MOUNTED -> {
                        _events.tryEmit(RemovableVolumeEvent.VolumeMounted(label))
                    }
                    Environment.MEDIA_UNMOUNTED,
                    Environment.MEDIA_EJECTING,
                    Environment.MEDIA_REMOVED,
                    Environment.MEDIA_BAD_REMOVAL -> {
                        onDisconnectCallback()
                        _events.tryEmit(RemovableVolumeEvent.VolumeUnmounted(label))
                    }
                }
            }
        }
        storageCallbackRegistered = callback
        runCatching {
            storageManager.registerStorageVolumeCallback(ContextCompat.getMainExecutor(context), callback)
        }
    }
}
