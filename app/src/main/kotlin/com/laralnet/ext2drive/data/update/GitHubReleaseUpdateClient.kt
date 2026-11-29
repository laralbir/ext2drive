package com.laralnet.ext2drive.data.update

import com.laralnet.ext2drive.domain.SemVerComparator
import com.laralnet.ext2drive.domain.model.ReleaseUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList(),
)

@Serializable
private data class GitHubAssetDto(
    val name: String,
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)

sealed interface UpdateCheckOutcome {
    data class UpToDate(val currentVersion: String) : UpdateCheckOutcome
    data class UpdateAvailable(val release: ReleaseUpdateInfo) : UpdateCheckOutcome
    data class Error(val message: String) : UpdateCheckOutcome
}

/**
 * Checks GitHub Releases (`laralbir/ext2drive`) for newer signed APK versions and streams
 * downloads atomically into the app cache directory.
 */
class GitHubReleaseUpdateClient(
    private val httpClient: OkHttpClient,
    private val releasesBaseUrl: String = "https://api.github.com/repos/laralbir/ext2drive/releases",
    private val updatesDir: File,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckOutcome = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("$releasesBaseUrl/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Ext2Drive-Android/$currentVersion")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckOutcome.UpToDate(
                        SemVerComparator.normalizeVersionName(currentVersion),
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckOutcome.Error(
                        "GitHub respondió HTTP ${response.code} al comprobar actualizaciones.",
                    )
                }
                val rawBody = response.body?.string().orEmpty()
                val dto = json.decodeFromString<GitHubReleaseDto>(rawBody)
                if (dto.draft || dto.prerelease) {
                    return@withContext UpdateCheckOutcome.UpToDate(
                        SemVerComparator.normalizeVersionName(currentVersion),
                    )
                }

                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@withContext UpdateCheckOutcome.UpToDate(
                        SemVerComparator.normalizeVersionName(currentVersion),
                    )

                if (!SemVerComparator.isNewerVersion(dto.tagName, currentVersion)) {
                    return@withContext UpdateCheckOutcome.UpToDate(
                        SemVerComparator.normalizeVersionName(currentVersion),
                    )
                }

                val versionName = SemVerComparator.normalizeVersionName(dto.tagName)
                UpdateCheckOutcome.UpdateAvailable(
                    ReleaseUpdateInfo(
                        tagName = dto.tagName,
                        versionName = versionName,
                        title = dto.name?.ifBlank { null } ?: "Ext2Drive $versionName",
                        releaseNotes = dto.body?.trim().orEmpty().ifBlank { "Nueva versión disponible en GitHub." },
                        apkDownloadUrl = apkAsset.browserDownloadUrl,
                        apkFileName = apkAsset.name,
                        apkSizeBytes = apkAsset.size,
                        htmlUrl = dto.htmlUrl,
                        publishedAt = dto.publishedAt,
                    ),
                )
            }
        } catch (t: Throwable) {
            UpdateCheckOutcome.Error(
                t.localizedMessage ?: "No se pudo conectar con GitHub para buscar actualizaciones.",
            )
        }
    }

    suspend fun downloadApk(
        release: ReleaseUpdateInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (!updatesDir.exists()) updatesDir.mkdirs()
        // Clean older cached APKs
        updatesDir.listFiles()?.forEach { old ->
            if (old.name != release.apkFileName) old.delete()
        }

        val finalFile = File(updatesDir, release.apkFileName)
        val tempFile = File(updatesDir, "${release.apkFileName}.part")
        if (tempFile.exists()) tempFile.delete()

        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "Ext2Drive-Android")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Error descargando APK desde GitHub (HTTP ${response.code})")
            }
            val body = response.body ?: throw IOException("Respuesta vacía al descargar APK")
            val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes

            body.byteStream().use { input ->
                tempFile.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        finalFile
    }
}
