package com.laralnet.ext2drive.data.drive

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.laralnet.ext2drive.data.preferences.SettingsRepository
import com.laralnet.ext2drive.domain.model.DriveAccount
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.port.DriveClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

sealed interface AuthRequestOutcome {
    data class Authorized(val account: DriveAccount, val accessToken: String) : AuthRequestOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : AuthRequestOutcome
    data class Failed(val message: String) : AuthRequestOutcome
}

/**
 * Manages Google Sign-In / Drive authorization via Google Play Services Identity AuthorizationClient
 * using the least-privilege `drive.file` scope, plus seamless fallback to Demo Mode.
 */
class GoogleAuthManager(private val context: Context) {

    @Volatile
    private var cachedAccessToken: String? = null

    fun getCurrentToken(): String? = cachedAccessToken

    suspend fun requestDriveAuthorization(): AuthRequestOutcome = suspendCancellableCoroutine { cont ->
        val authRequest = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
            .build()

        Identity.getAuthorizationClient(context)
            .authorize(authRequest)
            .addOnSuccessListener { result ->
                if (result.hasResolution() && result.pendingIntent != null) {
                    cont.resume(AuthRequestOutcome.NeedsResolution(result.pendingIntent!!))
                } else {
                    val token = result.accessToken
                    if (!token.isNullOrBlank()) {
                        cachedAccessToken = token
                        val email = result.toGoogleSignInAccount()?.email ?: "google.user@gmail.com"
                        val name = result.toGoogleSignInAccount()?.displayName ?: email
                        cont.resume(
                            AuthRequestOutcome.Authorized(
                                account = DriveAccount(email = email, displayName = name, isDemo = false),
                                accessToken = token,
                            ),
                        )
                    } else {
                        cont.resume(AuthRequestOutcome.Failed("No se recibió token de acceso de Google."))
                    }
                }
            }
            .addOnFailureListener { e ->
                cont.resume(
                    AuthRequestOutcome.Failed(
                        e.localizedMessage
                            ?: "No se pudo autorizar Google Drive. Verifica la configuración OAuth para ext2drive.laralnet.com.",
                    ),
                )
            }
    }

    fun handleAuthorizationResult(data: Intent?): AuthRequestOutcome {
        return try {
            val result: AuthorizationResult = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                cachedAccessToken = token
                val googleAcc = result.toGoogleSignInAccount()
                val email = googleAcc?.email ?: "google.user@gmail.com"
                val name = googleAcc?.displayName ?: email
                AuthRequestOutcome.Authorized(
                    account = DriveAccount(email = email, displayName = name, isDemo = false),
                    accessToken = token,
                )
            } else {
                AuthRequestOutcome.Failed("Autorización cancelada o sin token válido.")
            }
        } catch (t: Throwable) {
            AuthRequestOutcome.Failed(t.localizedMessage ?: "Error al procesar la respuesta de Google.")
        }
    }

    fun signOut() {
        cachedAccessToken = null
    }

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}

/**
 * Delegates all Drive calls either to [SimulatedDriveClient] (when Demo Mode is enabled)
 * or to [GoogleDriveRestClient] (when using a real Google Drive account).
 */
class DelegatingDriveClient(
    private val settingsRepository: SettingsRepository,
    val realClient: GoogleDriveRestClient,
    val simulatedClient: SimulatedDriveClient,
    private val demoModeAllowed: Boolean = false,
) : DriveClient {

    private suspend fun activeClient(): DriveClient {
        if (!demoModeAllowed) return realClient
        val current = settingsRepository.settings.first()
        return if (current.demoModeEnabled || current.driveAccount?.isDemo == true) {
            simulatedClient
        } else {
            realClient
        }
    }

    override suspend fun listFolders(parentFolderId: String): List<DriveFolder> =
        activeClient().listFolders(parentFolderId)

    override suspend fun ensureFolderPath(rootFolderId: String, subPath: String): DriveFolder =
        activeClient().ensureFolderPath(rootFolderId, subPath)

    override suspend fun listFilesInFolder(folderId: String): List<DriveFileMetadata> =
        activeClient().listFilesInFolder(folderId)

    override suspend fun uploadFile(
        folderId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        existingFileIdToOverwrite: String?,
        openStream: suspend () -> OpenFileResult,
        onBytesTransferred: (bytesSent: Long) -> Unit,
    ): DriveFileMetadata = activeClient().uploadFile(
        folderId = folderId,
        fileName = fileName,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        existingFileIdToOverwrite = existingFileIdToOverwrite,
        openStream = openStream,
        onBytesTransferred = onBytesTransferred,
    )
}
