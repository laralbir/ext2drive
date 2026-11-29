package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.BackupSelection
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.PlannedAction
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.domain.model.UploadedFileRecord
import com.laralnet.ext2drive.domain.port.UploadedFileStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPlannerTest {

    private class FakeUploadedStore(
        private val records: MutableMap<String, UploadedFileRecord> = mutableMapOf(),
    ) : UploadedFileStore {
        override suspend fun findRecord(localRelativePath: String, cameraOrigin: String): UploadedFileRecord? =
            records["$cameraOrigin::$localRelativePath"]

        override suspend fun saveRecord(record: UploadedFileRecord) {
            records["${record.cameraOrigin}::${record.localRelativePath}"] = record
        }

        override suspend fun clearAll() = records.clear()
    }

    @Test
    fun `skips files already uploaded with matching size and timestamp`() = runTest {
        val store = FakeUploadedStore()
        store.saveRecord(
            UploadedFileRecord(
                id = "1",
                localRelativePath = "DCIM/100NCZ50/DSC_0001.NEF",
                cameraOrigin = "nikon",
                driveFileId = "d1",
                driveFolderId = "f1",
                fileSizeBytes = 24_000_000L,
                lastModifiedMillis = 10_000L,
                md5Checksum = "abc",
                uploadedAtMillis = 11_000L,
            ),
        )
        val planner = BackupPlanner(store)
        val files = listOf(
            file("DCIM/100NCZ50/DSC_0001.NEF", 24_000_000L, 10_000L),
            file("DCIM/100NCZ50/DSC_0002.NEF", 25_000_000L, 12_000L),
        )

        val plan = planner.createPlan(
            allItems = files,
            selection = BackupSelection(backupAll = true),
            cameraOrigin = "nikon",
            remoteFiles = listOf(
                DriveFileMetadata("d1", "DSC_0001.NEF", "f1", 24_000_000L, "abc", 10_000L),
            ),
        )

        assertEquals(2, plan.totalFilesScanned)
        assertEquals(1, plan.skippedAlreadyUploadedCount)
        assertEquals(1, plan.toUploadCount)
        assertEquals(0, plan.conflictCount)
        assertEquals(25_000_000L, plan.totalUploadBytes)
    }

    @Test
    fun `detects conflict when file size changed compared to previous upload or remote`() = runTest {
        val store = FakeUploadedStore()
        store.saveRecord(
            UploadedFileRecord(
                id = "1",
                localRelativePath = "DCIM/100GOPRO/GX010042.MP4",
                cameraOrigin = "gopro",
                driveFileId = "d_gopro",
                driveFolderId = "f_gopro",
                fileSizeBytes = 120_000_000L,
                lastModifiedMillis = 10_000L,
                md5Checksum = null,
                uploadedAtMillis = 11_000L,
            ),
        )
        val planner = BackupPlanner(store)
        val files = listOf(
            file("DCIM/100GOPRO/GX010042.MP4", 145_000_000L, 20_000L),
        )

        val plan = planner.createPlan(
            allItems = files,
            selection = BackupSelection(backupAll = true),
            cameraOrigin = "gopro",
            remoteFiles = listOf(
                DriveFileMetadata("d_gopro", "GX010042.MP4", "f_gopro", 120_000_000L, null, 10_000L),
            ),
        )

        assertEquals(1, plan.conflictCount)
        assertEquals(PlannedAction.CONFLICT, plan.tasks.first().action)
        assertEquals(145_000_000L, plan.totalUploadBytes)
    }

    @Test
    fun `filters files when user selects specific folder or individual file`() = runTest {
        val planner = BackupPlanner(FakeUploadedStore())
        val items = listOf(
            dir("DCIM/100NCZ50"),
            file("DCIM/100NCZ50/DSC_0001.NEF", 1000L, 100L),
            file("DCIM/100NCZ50/DSC_0002.JPG", 500L, 100L),
            dir("DCIM/101NCZ50"),
            file("DCIM/101NCZ50/DSC_0099.NEF", 2000L, 100L),
        )

        val folderPlan = planner.createPlan(
            allItems = items,
            selection = BackupSelection(
                backupAll = false,
                selectedRelativePaths = setOf("DCIM/100NCZ50"),
            ),
            cameraOrigin = "nikon",
            remoteFiles = emptyList(),
        )
        assertEquals(2, folderPlan.totalFilesScanned)
        assertEquals(1500L, folderPlan.totalUploadBytes)

        val singleFilePlan = planner.createPlan(
            allItems = items,
            selection = BackupSelection(
                backupAll = false,
                selectedRelativePaths = setOf("DCIM/101NCZ50/DSC_0099.NEF"),
            ),
            cameraOrigin = "nikon",
            remoteFiles = emptyList(),
        )
        assertEquals(1, singleFilePlan.totalFilesScanned)
        assertEquals(2000L, singleFilePlan.totalUploadBytes)
    }

    private fun dir(path: String) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = path.substringBeforeLast('/', ""),
        isDirectory = true,
        sizeBytes = 0L,
        lastModifiedMillis = 100L,
    )

    private fun file(path: String, size: Long, modified: Long) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = path.substringBeforeLast('/', ""),
        isDirectory = false,
        sizeBytes = size,
        lastModifiedMillis = modified,
    )
}
