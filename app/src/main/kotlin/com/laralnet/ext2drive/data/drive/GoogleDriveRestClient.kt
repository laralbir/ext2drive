package com.laralnet.ext2drive.data.drive

import com.laralnet.ext2drive.domain.DriveHttpException
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.port.DriveClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.IOException
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
private data class DriveFileListResponse(
    val nextPageToken: String? = null,
    val files: List<DriveFileDto> = emptyList(),
)

@Serializable
private data class DriveFileDto(
    val id: String,
    val name: String,
    val parents: List<String> = emptyList(),
    val size: String? = null,
    val md5Checksum: String? = null,
    val modifiedTime: String? = null,
)

@Serializable
private data class CreateFolderRequest(
    val name: String,
    val mimeType: String,
    val parents: List<String>,
)

@Serializable
private data class UploadMetadataRequest(
    val name: String,
    val parents: List<String>? = null,
)

/**
 * Production Google Drive REST API v3 client using OkHttp resumable uploads so large RAW photos
 * and 4K/360° video files stream without loading into RAM.
 */
class GoogleDriveRestClient(
    private val httpClient: OkHttpClient,
    private val tokenProvider: suspend () -> String?,
    private val refreshTokenProvider: (suspend () -> String?)? = null,
    private val apiBaseUrl: String = "https://www.googleapis.com/drive/v3",
    private val uploadBaseUrl: String = "https://www.googleapis.com/upload/drive/v3",
) : DriveClient {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun listFolders(parentFolderId: String): List<DriveFolder> = withContext(Dispatchers.IO) {
        val query = "'${escapeQuery(parentFolderId)}' in parents and mimeType = '$FOLDER_MIME_TYPE' and trashed = false"
        val collected = mutableListOf<DriveFolder>()
        var pageToken: String? = null
        var pageCount = 0

        do {
            val urlBuilder = "$apiBaseUrl/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "nextPageToken,files(id,name,parents)")
                .addQueryParameter("orderBy", "name")
                .addQueryParameter("pageSize", "100")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("includeItemsFromAllDrives", "true")
            if (!pageToken.isNullOrBlank()) {
                urlBuilder.addQueryParameter("pageToken", pageToken)
            }
            val url = urlBuilder.build()

            val body = executeWithAuthRetry { token ->
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            }
            val parsed = json.decodeFromString<DriveFileListResponse>(body)
            collected.addAll(
                parsed.files.map { dto ->
                    DriveFolder(
                        id = dto.id,
                        name = dto.name,
                        parentId = dto.parents.firstOrNull() ?: parentFolderId,
                    )
                },
            )
            pageToken = parsed.nextPageToken
            pageCount++
        } while (!pageToken.isNullOrBlank() && pageCount < MAX_FOLDER_PAGES)

        collected
    }

    override suspend fun ensureFolderPath(rootFolderId: String, subPath: String): DriveFolder =
        withContext(Dispatchers.IO) {
            val segments = subPath.split('/').map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.isEmpty()) {
                return@withContext DriveFolder(id = rootFolderId, name = "Backups", parentId = null)
            }
            var currentParentId = rootFolderId
            var currentFolder = DriveFolder(id = rootFolderId, name = "Backups", parentId = null)
            for (segment in segments) {
                val existing = findFolderByName(currentParentId, segment)
                currentFolder = existing ?: createFolder(currentParentId, segment)
                currentParentId = currentFolder.id
            }
            currentFolder
        }

    override suspend fun listFilesInFolder(folderId: String): List<DriveFileMetadata> =
        withContext(Dispatchers.IO) {
            val query = "'${escapeQuery(folderId)}' in parents and mimeType != '$FOLDER_MIME_TYPE' and trashed = false"
            val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "files(id,name,parents,size,md5Checksum,modifiedTime)")
                .addQueryParameter("pageSize", "1000")
                .addQueryParameter("supportsAllDrives", "true")
                .addQueryParameter("includeItemsFromAllDrives", "true")
                .build()

            val body = executeWithAuthRetry { token ->
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            }
            val parsed = json.decodeFromString<DriveFileListResponse>(body)
            parsed.files.map { it.toDomain(folderId) }
        }

    override suspend fun uploadFile(
        folderId: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        existingFileIdToOverwrite: String?,
        openStream: suspend () -> OpenFileResult,
        onBytesTransferred: (bytesSent: Long) -> Unit,
    ): DriveFileMetadata = withContext(Dispatchers.IO) {
        val isOverwrite = !existingFileIdToOverwrite.isNullOrBlank()
        val initUrl = if (isOverwrite) {
            "$uploadBaseUrl/files/$existingFileIdToOverwrite?uploadType=resumable&supportsAllDrives=true&fields=id,name,parents,size,md5Checksum,modifiedTime"
        } else {
            "$uploadBaseUrl/files?uploadType=resumable&supportsAllDrives=true&fields=id,name,parents,size,md5Checksum,modifiedTime"
        }

        val metadataPayload = if (isOverwrite) {
            json.encodeToString(UploadMetadataRequest(name = fileName))
        } else {
            json.encodeToString(UploadMetadataRequest(name = fileName, parents = listOf(folderId)))
        }

        val (sessionToken, uploadSessionUrl) = initUploadSessionWithRetry { token ->
            val initBody = metadataPayload.toRequestBody(jsonMediaType)
            val initRequestBuilder = Request.Builder()
                .url(initUrl)
                .header("Authorization", "Bearer $token")
                .header("X-Upload-Content-Type", mimeType)
                .header("X-Upload-Content-Length", sizeBytes.toString())

            if (isOverwrite) {
                initRequestBuilder.patch(initBody).build()
            } else {
                initRequestBuilder.post(initBody).build()
            }
        }

        val cancelled = AtomicBoolean(false)
        val opened = openStream()
        val streamingBody = object : RequestBody() {
            override fun contentType() = mimeType.toMediaType()
            override fun contentLength() = opened.sizeBytes

            override fun writeTo(sink: BufferedSink) {
                opened.stream.use { input ->
                    val buffer = ByteArray(256 * 1024)
                    var totalSent = 0L
                    while (true) {
                        if (cancelled.get()) {
                            throw IOException("Upload cancelled by user")
                        }
                        val read = input.read(buffer)
                        if (cancelled.get()) {
                            throw IOException("Upload cancelled by user")
                        }
                        if (read == -1) break
                        sink.write(buffer, 0, read)
                        totalSent += read
                        onBytesTransferred(totalSent)
                    }
                    sink.flush()
                }
            }
        }

        val putRequest = Request.Builder()
            .url(uploadSessionUrl)
            .header("Authorization", "Bearer $sessionToken")
            .put(streamingBody)
            .build()

        val resultBody = executeForBody(
            request = putRequest,
            cancelledFlag = cancelled,
            onCancel = { runCatching { opened.stream.close() } },
        )
        val dto = json.decodeFromString<DriveFileDto>(resultBody)
        dto.toDomain(folderId)
    }

    private suspend fun findFolderByName(parentId: String, name: String): DriveFolder? {
        val query = "'${escapeQuery(parentId)}' in parents and name = '${escapeQuery(name)}' and mimeType = '$FOLDER_MIME_TYPE' and trashed = false"
        val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name,parents)")
            .addQueryParameter("pageSize", "1")
            .addQueryParameter("supportsAllDrives", "true")
            .addQueryParameter("includeItemsFromAllDrives", "true")
            .build()

        val body = executeWithAuthRetry { token ->
            Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        }
        val parsed = json.decodeFromString<DriveFileListResponse>(body)
        return parsed.files.firstOrNull()?.let { DriveFolder(it.id, it.name, parentId) }
    }

    private suspend fun createFolder(parentId: String, name: String): DriveFolder {
        val payload = json.encodeToString(
            CreateFolderRequest(
                name = name,
                mimeType = FOLDER_MIME_TYPE,
                parents = listOf(parentId),
            ),
        )
        val body = executeWithAuthRetry { token ->
            Request.Builder()
                .url("$apiBaseUrl/files?supportsAllDrives=true&fields=id,name,parents")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
        }
        val dto = json.decodeFromString<DriveFileDto>(body)
        return DriveFolder(dto.id, dto.name, parentId)
    }

    private suspend fun executeWithAuthRetry(buildRequest: (token: String) -> Request): String {
        val initialToken = tokenProvider() ?: refreshTokenProvider?.invoke()
            ?: throw DriveHttpException(401, "Missing Google Drive OAuth token")
        return try {
            executeForBody(buildRequest(initialToken))
        } catch (http: DriveHttpException) {
            if (http.statusCode == 401 && refreshTokenProvider != null) {
                val refreshed = refreshTokenProvider.invoke()
                if (!refreshed.isNullOrBlank()) {
                    return executeForBody(buildRequest(refreshed))
                }
            }
            throw http
        }
    }

    private suspend fun initUploadSessionWithRetry(
        buildRequest: (token: String) -> Request,
    ): Pair<String, String> {
        val initialToken = tokenProvider() ?: refreshTokenProvider?.invoke()
            ?: throw DriveHttpException(401, "Missing Google Drive OAuth token")

        suspend fun attempt(token: String): String {
            return executeCancellable(buildRequest(token)) { response ->
                if (!response.isSuccessful) {
                    throw DriveHttpException(response.code, response.body?.string().orEmpty())
                }
                response.header("Location")
                    ?: throw IOException("Missing Location header in Drive resumable upload session")
            }
        }

        return try {
            initialToken to attempt(initialToken)
        } catch (http: DriveHttpException) {
            if (http.statusCode == 401 && refreshTokenProvider != null) {
                val refreshed = refreshTokenProvider.invoke()
                if (!refreshed.isNullOrBlank()) {
                    return refreshed to attempt(refreshed)
                }
            }
            throw http
        }
    }

    private suspend fun executeForBody(
        request: Request,
        cancelledFlag: AtomicBoolean? = null,
        onCancel: (() -> Unit)? = null,
    ): String {
        return executeCancellable(request, cancelledFlag, onCancel) { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveHttpException(response.code, rawBody)
            }
            rawBody
        }
    }

    private suspend fun <T> executeCancellable(
        request: Request,
        cancelledFlag: AtomicBoolean? = null,
        onCancel: (() -> Unit)? = null,
        block: (Response) -> T,
    ): T = suspendCancellableCoroutine { cont ->
        val call = httpClient.newCall(request)
        cont.invokeOnCancellation {
            cancelledFlag?.set(true)
            onCancel?.invoke()
            call.cancel()
        }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isActive) return
                    if (call.isCanceled() || cancelledFlag?.get() == true) {
                        cont.resumeWithException(CancellationException("Google Drive HTTP call cancelled", e))
                    } else {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val value = response.use(block)
                        if (cont.isActive) cont.resume(value)
                    } catch (t: Throwable) {
                        if (!cont.isActive) return
                        if (call.isCanceled() || cancelledFlag?.get() == true) {
                            cont.resumeWithException(CancellationException("Google Drive HTTP call cancelled", t))
                        } else {
                            cont.resumeWithException(t)
                        }
                    }
                }
            },
        )
    }

    private fun escapeQuery(value: String): String = value.replace("'", "\\'")

    private fun DriveFileDto.toDomain(fallbackFolderId: String): DriveFileMetadata {
        val parsedModified = modifiedTime?.let {
            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
        } ?: 0L
        return DriveFileMetadata(
            id = id,
            name = name,
            folderId = parents.firstOrNull() ?: fallbackFolderId,
            sizeBytes = size?.toLongOrNull() ?: 0L,
            md5Checksum = md5Checksum,
            modifiedTimeMillis = parsedModified,
        )
    }

    companion object {
        const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val MAX_FOLDER_PAGES = 10
    }
}
