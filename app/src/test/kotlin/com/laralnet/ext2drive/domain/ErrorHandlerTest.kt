package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

class ErrorHandlerTest {

    private val handler = BackupErrorHandler()

    @Test
    fun `maps volume disconnection IOException to non-retryable StorageDisconnected`() {
        val error = handler.classify(IOException("Volume unmounted / EBADF"), isStorageConnected = false)
        assertTrue(error is BackupError.StorageDisconnected)
        assertFalse(error.isRetryable)
    }

    @Test
    fun `maps SocketTimeoutException to retryable NetworkTimeout`() {
        val error = handler.classify(SocketTimeoutException("Read timed out"), isStorageConnected = true)
        assertTrue(error is BackupError.NetworkTimeout)
        assertTrue(error.isRetryable)
    }

    @Test
    fun `maps HTTP status codes accurately`() {
        assertTrue(handler.classify(DriveHttpException(401, "Unauthorized"), true) is BackupError.AuthExpired)
        assertTrue(handler.classify(DriveHttpException(403, "storageQuotaExceeded"), true) is BackupError.DriveQuotaExceeded)
        assertTrue(handler.classify(DriveHttpException(507, "Insufficient Storage"), true) is BackupError.DriveQuotaExceeded)
        assertTrue(handler.classify(DriveHttpException(429, "Rate limit"), true).isRetryable)
        assertTrue(handler.classify(SecurityException("Permission denial"), true) is BackupError.PermissionDenied)
    }
}
