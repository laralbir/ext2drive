package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupError
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class DriveHttpException(
    val statusCode: Int,
    val responseBody: String,
) : IOException("HTTP $statusCode: $responseBody")

/**
 * Classifies low-level I/O, SAF, USB, and Google Drive HTTP failures into structured,
 * user-friendly [BackupError] states with recovery guidance.
 */
class BackupErrorHandler {
    fun classify(throwable: Throwable, isStorageConnected: Boolean): BackupError {
        if (!isStorageConnected) {
            return BackupError.StorageDisconnected(
                technicalDetail = throwable.message ?: "External storage disconnected",
            )
        }

        return when (throwable) {
            is DriveHttpException -> classifyHttpError(throwable)
            is SecurityException -> BackupError.PermissionDenied(
                technicalDetail = throwable.message ?: "SecurityException",
            )
            is SocketTimeoutException,
            is UnknownHostException,
            is InterruptedIOException -> BackupError.NetworkTimeout(
                technicalDetail = "${throwable::class.simpleName}: ${throwable.message}",
            )
            is IOException -> {
                val msg = throwable.message.orEmpty().lowercase()
                if (msg.contains("usb") || msg.contains("unmount") || msg.contains("ebadf") || msg.contains("enodev")) {
                    BackupError.StorageDisconnected(throwable.message ?: "IOException on external storage")
                } else {
                    BackupError.NetworkTimeout(throwable.message ?: "I/O failure during transfer")
                }
            }
            else -> BackupError.UnknownFailure(
                technicalDetail = "${throwable::class.simpleName}: ${throwable.message}",
            )
        }
    }

    private fun classifyHttpError(e: DriveHttpException): BackupError {
        val bodyLower = e.responseBody.lowercase()
        return when (e.statusCode) {
            401 -> BackupError.AuthExpired(e.message ?: "HTTP 401")
            507 -> BackupError.DriveQuotaExceeded(e.message ?: "HTTP 507")
            403 -> if (bodyLower.contains("quota") || bodyLower.contains("storage")) {
                BackupError.DriveQuotaExceeded(e.message ?: "HTTP 403 quota")
            } else {
                BackupError.PermissionDenied(e.message ?: "HTTP 403")
            }
            429, in 500..599 -> BackupError.NetworkTimeout(e.message ?: "HTTP ${e.statusCode}")
            else -> BackupError.UnknownFailure(e.message ?: "HTTP ${e.statusCode}")
        }
    }
}
