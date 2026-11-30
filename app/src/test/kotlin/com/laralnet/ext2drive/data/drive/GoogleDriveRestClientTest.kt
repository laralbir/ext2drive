package com.laralnet.ext2drive.data.drive

import com.laralnet.ext2drive.domain.DriveHttpException
import com.laralnet.ext2drive.domain.model.OpenFileResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    @Test
    fun `ensureFolderPath creates missing root folder with explicit folder mimeType`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[]}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"folder_new_1","name":"Ext2Drive Backups","parents":["root"]}"""),
        )

        val folder = client.ensureFolderPath("root", "Ext2Drive Backups")

        val findReq = server.takeRequest()
        val createReq = server.takeRequest()
        val createBody = createReq.body.readUtf8()

        assertEquals("GET", findReq.method)
        assertEquals("POST", createReq.method)
        assertTrue("Expected folder mimeType in JSON payload, got: $createBody", createBody.contains("\"mimeType\":\"application/vnd.google-apps.folder\""))
        assertTrue(createBody.contains("\"name\":\"Ext2Drive Backups\""))
        assertTrue(createBody.contains("\"parents\":[\"root\"]"))
        assertEquals("folder_new_1", folder.id)
        assertEquals("Ext2Drive Backups", folder.name)
    }

    @Test
    fun `ensureFolderPath creates nested path segments with folder mimeType`() = runTest {
        // First segment check -> missing, create -> f_base
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"f_base","name":"Backups","parents":["root"]}"""))
        // Second segment check -> missing, create -> f_cam
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"f_cam","name":"nikon_z50ii","parents":["f_base"]}"""))

        val folder = client.ensureFolderPath("root", "Backups/nikon_z50ii")

        server.takeRequest() // find Backups
        val createBaseBody = server.takeRequest().body.readUtf8()
        server.takeRequest() // find nikon_z50ii
        val createCamBody = server.takeRequest().body.readUtf8()

        assertTrue(createBaseBody.contains("\"mimeType\":\"application/vnd.google-apps.folder\""))
        assertTrue(createCamBody.contains("\"mimeType\":\"application/vnd.google-apps.folder\""))
        assertTrue(createCamBody.contains("\"parents\":[\"f_base\"]"))
        assertEquals("f_cam", folder.id)
        assertEquals("nikon_z50ii", folder.name)
    }

    @Test
    fun `retries once with refreshed token when server returns 401`() = runTest {
        var currentToken = "expired_token"
        val refreshingClient = GoogleDriveRestClient(
            httpClient = OkHttpClient(),
            tokenProvider = { currentToken },
            refreshTokenProvider = {
                currentToken = "fresh_token_123"
                currentToken
            },
            apiBaseUrl = server.url("/drive/v3").toString().trimEnd('/'),
            uploadBaseUrl = server.url("/upload/drive/v3").toString().trimEnd('/'),
        )

        server.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error":{"code":401,"message":"Invalid Credentials"}}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[{"id":"f1","name":"Mi Carpeta","parents":["root"]}]}"""),
        )

        val folders = refreshingClient.listFolders("root")
        val firstReq = server.takeRequest()
        val retryReq = server.takeRequest()

        assertEquals("Bearer expired_token", firstReq.getHeader("Authorization"))
        assertEquals("Bearer fresh_token_123", retryReq.getHeader("Authorization"))
        assertEquals(1, folders.size)
        assertEquals("Mi Carpeta", folders.first().name)
    }

    @Test
    fun `cancelling coroutine aborts in-flight upload immediately`() = kotlinx.coroutines.runBlocking {
        val sessionUrl = server.url("/upload/session/abort_test").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Location", sessionUrl),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"id":"never","name":"slow.nef","size":"1024"}"""),
        )

        val streamStarted = CountDownLatch(1)
        val slowStream = object : InputStream() {
            @Volatile
            private var closed = false
            override fun read(): Int = if (closed) -1 else 1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (closed) return -1
                streamStarted.countDown()
                Thread.sleep(15)
                if (closed) return -1
                val chunk = minOf(len, 1024)
                b.fill(1, off, off + chunk)
                return chunk
            }
            override fun close() {
                closed = true
            }
        }

        var caughtCancellation = false
        val startMillis = System.currentTimeMillis()
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                client.uploadFile(
                    folderId = "folder_1",
                    fileName = "slow.nef",
                    mimeType = "application/octet-stream",
                    sizeBytes = 10_000_000L,
                    existingFileIdToOverwrite = null,
                    openStream = { OpenFileResult(slowStream, 10_000_000L) },
                    onBytesTransferred = {},
                )
            } catch (_: CancellationException) {
                caughtCancellation = true
            }
        }

        assertTrue("Stream did not start", streamStarted.await(3, TimeUnit.SECONDS))
        job.cancel()
        job.join()
        val elapsedMillis = System.currentTimeMillis() - startMillis

        assertTrue("Expected CancellationException on aborted upload", caughtCancellation)
        assertTrue("Abort should complete rapidly (<1500ms), took ${elapsedMillis}ms", elapsedMillis < 1500L)
    }

    @Test
    fun `listFolders follows nextPageToken and includes supportsAllDrives flags`() = runTest {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"nextPageToken":"page_2_tok","files":[{"id":"f1","name":"Fotos","parents":["root"]}]}"""),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"files":[{"id":"f2","name":"Viajes","parents":["root"]}]}"""),
        )

        val folders = client.listFolders("root")
        val req1 = server.takeRequest()
        val req2 = server.takeRequest()

        assertEquals("GET", req1.method)
        assertTrue(req1.path!!.contains("supportsAllDrives=true"))
        assertTrue(req1.path!!.contains("includeItemsFromAllDrives=true"))
        assertTrue(req2.path!!.contains("pageToken=page_2_tok"))
        assertEquals(listOf("Fotos", "Viajes"), folders.map { it.name })
    }

    @Test
    fun `ensureFolderPath creates subfolder inside arbitrary existing parent folder`() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"f_child","name":"Viajes","parents":["folder_parent_42"]}"""))

        val created = client.ensureFolderPath("folder_parent_42", "Viajes")
        val findReq = server.takeRequest()
        val createReq = server.takeRequest()
        val createBody = createReq.body.readUtf8()

        assertTrue(findReq.path!!.contains("folder_parent_42"))
        assertTrue(createReq.path!!.contains("supportsAllDrives=true"))
        assertTrue(createBody.contains("\"mimeType\":\"application/vnd.google-apps.folder\""))
        assertTrue(createBody.contains("\"parents\":[\"folder_parent_42\"]"))
        assertEquals("f_child", created.id)
        assertEquals("folder_parent_42", created.parentId)
    }
}
