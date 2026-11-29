package com.laralnet.ext2drive.update

import com.laralnet.ext2drive.data.update.GitHubReleaseUpdateClient
import com.laralnet.ext2drive.data.update.UpdateCheckOutcome
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class GitHubReleaseUpdateClientTest {

    private lateinit var server: MockWebServer
    private lateinit var tempDir: File
    private lateinit var client: GitHubReleaseUpdateClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = createTempDirectory("ext2drive-update-test").toFile()
        client = GitHubReleaseUpdateClient(
            httpClient = OkHttpClient(),
            releasesBaseUrl = server.url("/repos/laralbir/ext2drive/releases").toString().trimEnd('/'),
            updatesDir = tempDir,
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun `returns UpdateAvailable when GitHub latest release has newer version and signed apk asset`() = runTest {
        val apkUrl = server.url("/downloads/ext2drive-v1.1.0-signed.apk").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "tag_name": "v1.1.0",
                      "name": "Ext2Drive v1.1.0",
                      "body": "- Soporte mejorado para Sony Alpha",
                      "draft": false,
                      "prerelease": false,
                      "html_url": "https://github.com/laralbir/ext2drive/releases/tag/v1.1.0",
                      "published_at": "2026-12-01T10:00:00Z",
                      "assets": [
                        {
                          "name": "ext2drive-v1.1.0-signed.apk",
                          "size": 1024,
                          "browser_download_url": "$apkUrl"
                        }
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val outcome = client.checkLatestRelease(currentVersion = "1.0.0")
        assertTrue(outcome is UpdateCheckOutcome.UpdateAvailable)
        val info = (outcome as UpdateCheckOutcome.UpdateAvailable).release
        assertEquals("1.1.0", info.versionName)
        assertEquals("ext2drive-v1.1.0-signed.apk", info.apkFileName)
        assertEquals(apkUrl, info.apkDownloadUrl)
    }

    @Test
    fun `returns UpToDate when GitHub returns 404 no releases yet or same version`() = runTest {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"message":"Not Found"}"""))
        val notFoundOutcome = client.checkLatestRelease("1.0.0")
        assertTrue(notFoundOutcome is UpdateCheckOutcome.UpToDate)

        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "tag_name": "v1.0.0",
                  "name": "Ext2Drive v1.0.0",
                  "body": "Initial release",
                  "draft": false,
                  "prerelease": false,
                  "html_url": "https://github.com/laralbir/ext2drive/releases/tag/v1.0.0",
                  "published_at": "2026-11-29T22:00:00Z",
                  "assets": [
                    {"name": "ext2drive-v1.0.0-signed.apk", "size": 500, "browser_download_url": "https://example.com/a.apk"}
                  ]
                }
                """.trimIndent(),
            ),
        )
        val sameOutcome = client.checkLatestRelease("1.0.0")
        assertTrue(sameOutcome is UpdateCheckOutcome.UpToDate)
    }

    @Test
    fun `downloads APK atomically and reports byte progress`() = runTest {
        val bytes = ByteArray(2048) { 0x50 }
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(okio.Buffer().write(bytes)),
        )

        val release = com.laralnet.ext2drive.domain.model.ReleaseUpdateInfo(
            tagName = "v1.1.0",
            versionName = "1.1.0",
            title = "Ext2Drive v1.1.0",
            releaseNotes = "Mejoras",
            apkDownloadUrl = server.url("/downloads/ext2drive-v1.1.0-signed.apk").toString(),
            apkFileName = "ext2drive-v1.1.0-signed.apk",
            apkSizeBytes = bytes.size.toLong(),
            htmlUrl = "https://github.com/laralbir/ext2drive/releases/tag/v1.1.0",
            publishedAt = "2026-12-01T10:00:00Z",
        )

        var lastDownloaded = 0L
        val downloadedFile = client.downloadApk(release) { sent, _ ->
            lastDownloaded = sent
        }

        assertTrue(downloadedFile.exists())
        assertEquals(2048L, downloadedFile.length())
        assertEquals(2048L, lastDownloaded)
    }
}
