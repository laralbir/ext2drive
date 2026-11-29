package com.laralnet.ext2drive.data.drive

import com.laralnet.ext2drive.domain.DriveHttpException
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.OpenFileResult
import com.laralnet.ext2drive.domain.port.DriveClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.IOException
import java.time.Instant

@Serializable
private data class DriveFileListResponse(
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
    val mimeType: String = "application/vnd.google-apps.folder",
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
    private val apiBaseUrl: String = "https://www.googleapis.com/drive/v3",
    private val uploadBaseUrl: String = "https://www.googleapis.com/upload/drive/v3",
) : DriveClient {

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    override suspend fun listFolders(parentFolderId: String): List<DriveFolder> = withContext(Dispatchers.IO) {
        val token = requireToken()
        val query = "'${escapeQuery(parentFolderId)}' in parents and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name,parents)")
            .addQueryParameter("orderBy", "name")
            .addQueryParameter("pageSize", "100")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val body = executeForBody(req)
        val parsed = json.decodeFromString<DriveFileListResponse>(body)
        parsed.files.map { dto ->
            DriveFolder(
                id = dto.id,
                name = dto.name,
                parentId = dto.parents.firstOrNull(),
            )
        }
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
            val token = requireToken()
            val query = "'${escapeQuery(folderId)}' in parents and mimeType != 'application/vnd.google-apps.folder' and trashed = false"
            val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("fields", "files(id,name,parents,size,md5Checksum,modifiedTime)")
                .addQueryParameter("pageSize", "1000")
                .build()

            val req = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            val body = executeForBody(req)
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
        val token = requireToken()
        val isOverwrite = !existingFileIdToOverwrite.isNullOrBlank()
        val initUrl = if (isOverwrite) {
            "$uploadBaseUrl/files/$existingFileIdToOverwrite?uploadType=resumable&fields=id,name,parents,size,md5Checksum,modifiedTime"
        } else {
            "$uploadBaseUrl/files?uploadType=resumable&fields=id,name,parents,size,md5Checksum,modifiedTime"
        }

        val metadataPayload = if (isOverwrite) {
            json.encodeToString(UploadMetadataRequest(name = fileName))
        } else {
            json.encodeToString(UploadMetadataRequest(name = fileName, parents = listOf(folderId)))
        }

        val initRequestBuilder = Request.Builder()
            .url(initUrl)
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", mimeType)
            .header("X-Upload-Content-Length", sizeBytes.toString())

        val initBody = metadataPayload.toRequestBody(jsonMediaType)
        val initRequest = if (isOverwrite) {
            initRequestBuilder.patch(initBody).build()
        } else {
            initRequestBuilder.post(initBody).build()
        }

        val uploadSessionUrl = httpClient.newCall(initRequest).execute().use { response ->
            if (!response.isSuccessful) {
                throw DriveHttpException(response.code, response.body?.string().orEmpty())
            }
            response.header("Location")
                ?: throw IOException("Missing Location header in Drive resumable upload session")
        }

        val opened = openStream()
        val streamingBody = object : RequestBody() {
            override fun contentType() = mimeType.toMediaType()
            override fun contentLength() = opened.sizeBytes

            override fun writeTo(sink: BufferedSink) {
                opened.stream.use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var totalSent = 0L
                    while (true) {
                        val read = input.read(buffer)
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
            .header("Authorization", "Bearer $token")
            .put(streamingBody)
            .build()

        val resultBody = executeForBody(putRequest)
        val dto = json.decodeFromString<DriveFileDto>(resultBody)
        dto.toDomain(folderId)
    }

    private suspend fun findFolderByName(parentId: String, name: String): DriveFolder? {
        val token = requireToken()
        val query = "'${escapeQuery(parentId)}' in parents and name = '${escapeQuery(name)}' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = "$apiBaseUrl/files".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("fields", "files(id,name,parents)")
            .addQueryParameter("pageSize", "1")
            .build()

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val body = executeForBody(req)
        val parsed = json.decodeFromString<DriveFileListResponse>(body)
        return parsed.files.firstOrNull()?.let { DriveFolder(it.id, it.name, parentId) }
    }

    private suspend fun createFolder(parentId: String, name: String): DriveFolder {
        val token = requireToken()
        val payload = json.encodeToString(CreateFolderRequest(name = name, parents = listOf(parentId)))
        val req = Request.Builder()
            .url("$apiBaseUrl/files?fields=id,name,parents")
            .header("Authorization", "Bearer $token")
            .post(payload.toRequestBody(jsonMediaType))
            .build()

        val body = executeForBody(req)
        val dto = json.decodeFromString<DriveFileDto>(body)
        return DriveFolder(dto.id, dto.name, parentId)
    }

    private fun executeForBody(request: Request): String {
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw DriveHttpException(response.code, rawBody)
            }
            return rawBody
        }
    }

    private suspend fun requireToken(): String {
        return tokenProvider() ?: throw DriveHttpException(401, "Missing Google Drive OAuth token")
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
}
