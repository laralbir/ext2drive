package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.ConflictAction
import com.laralnet.ext2drive.domain.model.ConflictItem
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.ConflictSessionPolicy
import com.laralnet.ext2drive.domain.model.DriveFileMetadata
import com.laralnet.ext2drive.domain.model.StorageFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConflictResolverTest {

    @Test
    fun `returns null when policy is ASK so UI prompts user`() {
        val resolver = ConflictResolver()
        val conflict = sampleConflict(localSize = 200L, remoteSize = 100L)
        assertNull(resolver.resolveAutomatically(conflict))
    }

    @Test
    fun `OVERWRITE_ALL automatically overwrites subsequent conflicts`() {
        val resolver = ConflictResolver()
        resolver.applyUserDecision(
            ConflictResolution(
                action = ConflictAction.OVERWRITE,
                sessionPolicy = ConflictSessionPolicy.OVERWRITE_ALL,
            ),
        )
        assertEquals(
            ConflictAction.OVERWRITE,
            resolver.resolveAutomatically(sampleConflict(200L, 100L)),
        )
    }

    @Test
    fun `SKIP_ALL automatically skips subsequent conflicts`() {
        val resolver = ConflictResolver()
        resolver.applyUserDecision(
            ConflictResolution(
                action = ConflictAction.SKIP,
                sessionPolicy = ConflictSessionPolicy.SKIP_ALL,
            ),
        )
        assertEquals(
            ConflictAction.SKIP,
            resolver.resolveAutomatically(sampleConflict(200L, 100L)),
        )
    }

    @Test
    fun `OVERWRITE_IF_NEWER overwrites only when local timestamp is strictly newer`() {
        val resolver = ConflictResolver()
        resolver.applyUserDecision(
            ConflictResolution(
                action = ConflictAction.OVERWRITE,
                sessionPolicy = ConflictSessionPolicy.OVERWRITE_IF_NEWER,
            ),
        )
        assertEquals(
            ConflictAction.OVERWRITE,
            resolver.resolveAutomatically(sampleConflict(localTime = 5_000L, remoteTime = 3_000L)),
        )
        assertEquals(
            ConflictAction.SKIP,
            resolver.resolveAutomatically(sampleConflict(localTime = 2_000L, remoteTime = 3_000L)),
        )
    }

    @Test
    fun `OVERWRITE_IF_SIZE_DIFFERS overwrites when size changed and skips when same size`() {
        val resolver = ConflictResolver()
        resolver.applyUserDecision(
            ConflictResolution(
                action = ConflictAction.OVERWRITE,
                sessionPolicy = ConflictSessionPolicy.OVERWRITE_IF_SIZE_DIFFERS,
            ),
        )
        assertEquals(
            ConflictAction.OVERWRITE,
            resolver.resolveAutomatically(sampleConflict(localSize = 150L, remoteSize = 100L)),
        )
        assertEquals(
            ConflictAction.SKIP,
            resolver.resolveAutomatically(sampleConflict(localSize = 100L, remoteSize = 100L)),
        )
    }

    @Test
    fun `buildUniqueRename generates non-colliding filename with counter`() {
        val resolver = ConflictResolver()
        val existing = setOf("DSC_0001.NEF", "DSC_0001 (2).NEF")
        assertEquals("DSC_0001 (3).NEF", resolver.buildUniqueRename("DSC_0001.NEF", existing))
        assertEquals("README (2)", resolver.buildUniqueRename("README", setOf("README")))
    }

    @Test
    fun `reset clears session policy back to ASK`() {
        val resolver = ConflictResolver()
        resolver.applyUserDecision(
            ConflictResolution(ConflictAction.SKIP, ConflictSessionPolicy.SKIP_ALL),
        )
        resolver.reset()
        assertNull(resolver.resolveAutomatically(sampleConflict()))
    }

    private fun sampleConflict(
        localSize: Long = 100L,
        remoteSize: Long = 100L,
        localTime: Long = 2_000L,
        remoteTime: Long = 1_000L,
    ) = ConflictItem(
        localFile = StorageFileItem(
            id = "1",
            name = "DSC_0001.NEF",
            relativePath = "DCIM/100NCZ50/DSC_0001.NEF",
            parentPath = "DCIM/100NCZ50",
            isDirectory = false,
            sizeBytes = localSize,
            lastModifiedMillis = localTime,
        ),
        existingRemote = DriveFileMetadata(
            id = "drive_1",
            name = "DSC_0001.NEF",
            folderId = "folder_nikon",
            sizeBytes = remoteSize,
            modifiedTimeMillis = remoteTime,
        ),
        localRecord = null,
        reason = "Modified",
    )
}
