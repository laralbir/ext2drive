package com.laralnet.ext2drive.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.laralnet.ext2drive.MainActivity
import com.laralnet.ext2drive.R
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.BackupError
import com.laralnet.ext2drive.domain.model.BackupProgress
import com.laralnet.ext2drive.domain.model.ScanProgress

class BackupNotificationManager(private val context: Context) {

    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS,
                context.getString(R.string.notif_channel_progress_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_progress_desc)
                setShowBadge(false)
            }
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS,
                context.getString(R.string.notif_channel_alerts_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notif_channel_alerts_desc)
            }
            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(alertChannel)
        }
    }

    fun buildInitialNotification(deviceLabel: String): Notification {
        ensureChannels()
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Ext2Drive · Preparando respaldo")
            .setContentText("Analizando $deviceLabel...")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.notif_action_abort),
                abortPendingIntent(),
            )
            .build()
    }

    fun updateScanProgress(scanProgress: ScanProgress) {
        ensureChannels()
        val foundText = "${scanProgress.filesFound} archivos (${ByteFormatter.formatBytes(scanProgress.totalBytesFound)})"
        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Analizando ${scanProgress.deviceLabel} · ${scanProgress.percentage}%")
            .setContentText(foundText)
            .setSubText(scanProgress.currentPath.ifBlank { "Escaneando carpetas..." })
            .setProgress(100, scanProgress.percentage, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.notif_action_abort),
                abortPendingIntent(),
            )
            .build()
        manager.notify(NOTIFICATION_ID_PROGRESS, notification)
    }

    fun updateProgress(progress: BackupProgress) {
        ensureChannels()
        val transferred = ByteFormatter.formatBytes(progress.uploadedBytes)
        val total = ByteFormatter.formatBytes(progress.totalBytes)
        val speed = ByteFormatter.formatSpeed(progress.speedBytesPerSecond)
        val eta = ByteFormatter.formatDuration(progress.estimatedRemainingSeconds)
        val fileLabel = if (progress.activeUploadsCount > 1) {
            "${progress.activeUploadsCount} archivos en paralelo"
        } else {
            progress.currentFileName ?: "Sincronizando..."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Backup ${progress.percentage}% · $transferred / $total")
            .setContentText("$fileLabel · $speed · ETA $eta")
            .setSubText(progress.currentOriginFolder ?: "Google Drive")
            .setProgress(100, progress.percentage, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.notif_action_abort),
                abortPendingIntent(),
            )
            .build()

        manager.notify(NOTIFICATION_ID_PROGRESS, notification)
    }

    fun notifyCompleted(progress: BackupProgress, originFolder: String) {
        ensureChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("Backup completado ($originFolder)")
            .setContentText("${progress.completedFiles} subidos · ${progress.skippedFiles} omitidos · ${ByteFormatter.formatBytes(progress.uploadedBytes)}")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        manager.notify(NOTIFICATION_ID_ALERT, notification)
    }

    fun notifyError(error: BackupError) {
        ensureChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(error.title)
            .setContentText(error.userMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText("${error.userMessage}\n${error.suggestedAction}"))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        manager.notify(NOTIFICATION_ID_ALERT, notification)
    }

    fun notifyActionRequired(title: String, message: String) {
        ensureChannels()
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        manager.notify(NOTIFICATION_ID_ALERT, notification)
    }

    fun cancelProgressNotification() {
        manager.cancel(NOTIFICATION_ID_PROGRESS)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            100,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun abortPendingIntent(): PendingIntent {
        val intent = Intent(context, BackupForegroundService::class.java).apply {
            action = BackupForegroundService.ACTION_ABORT_BACKUP
        }
        return PendingIntent.getService(
            context,
            101,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_PROGRESS = "ext2drive_progress"
        const val CHANNEL_ALERTS = "ext2drive_alerts"
        const val NOTIFICATION_ID_PROGRESS = 2001
        const val NOTIFICATION_ID_ALERT = 2002
    }
}
