package com.laralnet.ext2drive.domain

import java.util.Locale

data class TelemetrySnapshot(
    val speedBytesPerSecond: Long,
    val estimatedRemainingSeconds: Long?,
)

class TransferTelemetryCalculator(
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private var totalBytes: Long = 0L
    private var startMillis: Long = 0L
    private var lastSampleMillis: Long = 0L
    private var lastSampleBytes: Long = 0L
    private var smoothedSpeedBps: Double = 0.0

    fun reset(totalBytes: Long) {
        this.totalBytes = totalBytes.coerceAtLeast(0L)
        val now = clockMillis()
        this.startMillis = now
        this.lastSampleMillis = now
        this.lastSampleBytes = 0L
        this.smoothedSpeedBps = 0.0
    }

    fun updateTotalBytes(newTotalBytes: Long) {
        this.totalBytes = newTotalBytes.coerceAtLeast(0L)
    }

    fun update(uploadedBytes: Long): TelemetrySnapshot {
        val now = clockMillis()
        val elapsedTotalMs = (now - startMillis).coerceAtLeast(1L)
        val deltaMs = (now - lastSampleMillis).coerceAtLeast(1L)
        val deltaBytes = (uploadedBytes - lastSampleBytes).coerceAtLeast(0L)

        val instantBps = if (deltaBytes > 0L) {
            (deltaBytes.toDouble() * 1000.0) / deltaMs.toDouble()
        } else {
            (uploadedBytes.toDouble() * 1000.0) / elapsedTotalMs.toDouble()
        }

        smoothedSpeedBps = if (smoothedSpeedBps <= 0.0) {
            instantBps
        } else {
            0.35 * instantBps + 0.65 * smoothedSpeedBps
        }

        lastSampleMillis = now
        lastSampleBytes = uploadedBytes

        val speedLong = smoothedSpeedBps.toLong().coerceAtLeast(0L)
        val remainingBytes = (totalBytes - uploadedBytes).coerceAtLeast(0L)
        val etaSeconds = if (speedLong > 0L && remainingBytes > 0L) {
            (remainingBytes / speedLong).coerceAtLeast(1L)
        } else if (remainingBytes == 0L && uploadedBytes > 0L) {
            0L
        } else {
            null
        }

        return TelemetrySnapshot(
            speedBytesPerSecond = speedLong,
            estimatedRemainingSeconds = etaSeconds,
        )
    }
}

object ByteFormatter {
    private const val KB = 1024.0
    private const val MB = KB * 1024.0
    private const val GB = MB * 1024.0

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L).toDouble()
        return when {
            safe >= GB -> String.format(Locale.US, "%.2f GB", safe / GB)
            safe >= MB -> String.format(Locale.US, "%.1f MB", safe / MB)
            safe >= KB -> String.format(Locale.US, "%.0f KB", safe / KB)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSecond)}/s"
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "--:--"
        val hours = seconds / 3600L
        val mins = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return when {
            hours > 0L -> String.format(Locale.US, "%dh %02dm", hours, mins)
            else -> String.format(Locale.US, "%02dm %02ds", mins, secs)
        }
    }
}
