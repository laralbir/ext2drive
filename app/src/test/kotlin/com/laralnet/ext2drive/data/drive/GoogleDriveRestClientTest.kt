package com.laralnet.ext2drive.data.drive

import com.laralnet.ext2drive.domain.DriveHttpException
import com.laralnet.ext2drive.domain.model.OpenFileResult
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class GoogleDriveRestClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: GoogleDriveRestClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = GoogleDriveRestClient(
            httpClient = OkHttpClient(),
            tokenProvider = { "test_access_token" },
            apiBaseUrl = server.url("/drive/v3").toString().trimEnd('/'),
            uploadBaseUrl = server.url("/upload/drive/v3").toString().trimEnd('/'),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `lists folders with Bearer token and parses folder list`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[{"id":"f1","name":"Ext2Drive Backups","parents":["root"]}]}"""),
        )

        val folders = client.listFolders("root")
        val recorded = server.takeRequest()

        assertEquals("Bearer test_access_token", recorded.getHeader("Authorization"))
        assertEquals(1, folders.size)
        assertEquals("Ext2Drive Backups", folders.first().name)
    }

    @Test
    fun `performs two-step resumable upload and reports transferred bytes`() = runTest {
        val sessionUrl = server.url("/upload/session/123").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Location", sessionUrl),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"id":"file_99","name":"DSC_0001.NEF","size":"1024","md5Checksum":"abc123","modifiedTime":"2026-11-29T20:00:00Z"}"""),
        )

        var lastProgress = 0L
        val payload = ByteArray(1024) { 7 }
        val meta = client.uploadFile(
            folderId = "folder_nikon",
            fileName = "DSC_0001.NEF",
            mimeType = "image/x-nikon-nef",
            sizeBytes = payload.size.toLong(),
            existingFileIdToOverwrite = null,
            openStream = { OpenFileResult(ByteArrayInputStream(payload), payload.size.toLong()) },
            onBytesTransferred = { lastProgress = it },
        )

        val initReq = server.takeRequest()
        val uploadReq = server.takeRequest()

        assertEquals("POST", initReq.method)
        assertTrue(initReq.path!!.contains("uploadType=resumable"))
        assertEquals("PUT", uploadReq.method)
        assertEquals(1024L, lastProgress)
        assertEquals("file_99", meta.id)
        assertEquals("abc123", meta.md5Checksum)
    }

    @Test
    fun `uses PATCH when overwriting existing file and maps 401 to DriveHttpException`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"Invalid Credentials"}}"""),
        )

        var thrown: Throwable? = null
        try {
            client.uploadFile(
                folderId = "folder_gopro",
                fileName = "GX010042.MP4",
                mimeType = "video/mp4",
                sizeBytes = 512L,
                existingFileIdToOverwrite = "existing_drive_id",
                openStream = { OpenFileResult(ByteArrayInputStream(ByteArray(512)), 512L) },
                onBytesTransferred = {},
            )
        } catch (t: Throwable) {
            thrown = t
        }

        val req = server.takeRequest()
        assertEquals("PATCH", req.method)
        assertTrue(req.path!!.contains("existing_drive_id"))
        assertTrue(thrown is DriveHttpException)
        assertEquals(401, (thrown as DriveHttpException).statusCode)
    }
}
