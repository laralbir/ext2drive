package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.CameraDetectionResult
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.StorageFileItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraDetectorTest {

    private val detector = CameraDetector()

    @Test
    fun `detects Nikon Z50II from folder and NEF files`() {
        val files = listOf(
            dir("DCIM"),
            dir("DCIM/100NCZ50"),
            file("DCIM/100NCZ50/DSC_0001.NEF"),
            file("DCIM/100NCZ50/DSC_0001.JPG"),
        )
        val result = detector.detect(files, DefaultCameraRules.all)
        assertTrue(result is CameraDetectionResult.Detected)
        assertEquals("nikon", (result as CameraDetectionResult.Detected).originKey)
    }

    @Test
    fun `detects GoPro HERO 9 Black from 100GOPRO and GX mp4 files`() {
        val files = listOf(
            dir("DCIM"),
            dir("DCIM/100GOPRO"),
            file("DCIM/100GOPRO/GX010042.MP4"),
            file("DCIM/100GOPRO/GX010042.LRV"),
            file("MISC/version.txt"),
        )
        val result = detector.detect(files, DefaultCameraRules.all)
        assertTrue(result is CameraDetectionResult.Detected)
        assertEquals("gopro", (result as CameraDetectionResult.Detected).originKey)
    }

    @Test
    fun `detects Insta360 X4 from Camera01 and insv files`() {
        val files = listOf(
            dir("DCIM"),
            dir("DCIM/Camera01"),
            file("DCIM/Camera01/VID_20261129_00_001.insv"),
            file("DCIM/Camera01/IMG_20261129_00_002.insp"),
            file("DCIM/fileinfo_list.list"),
        )
        val result = detector.detect(files, DefaultCameraRules.all)
        assertTrue(result is CameraDetectionResult.Detected)
        assertEquals("insta360", (result as CameraDetectionResult.Detected).originKey)
    }

    @Test
    fun `returns Unknown when no rule matches generic USB files`() {
        val files = listOf(
            dir("Documentos"),
            file("Documentos/presupuesto.pdf"),
            file("notas.txt"),
        )
        val result = detector.detect(files, DefaultCameraRules.all)
        assertEquals(CameraDetectionResult.Unknown, result)
    }

    @Test
    fun `custom rule with higher priority overrides default or matches custom folder`() {
        val customRule = CameraRule(
            id = "custom_leica",
            name = "Leica Q3",
            targetFolder = "leica_q3",
            folderPatterns = listOf("100LEICA"),
            fileExtensions = listOf(".dng"),
            filenamePrefixes = listOf("L100"),
            priority = 1,
            isCustom = true,
            isEnabled = true,
        )
        val files = listOf(
            dir("DCIM/100LEICA"),
            file("DCIM/100LEICA/L1000123.DNG"),
        )
        val result = detector.detect(files, listOf(customRule) + DefaultCameraRules.all)
        assertTrue(result is CameraDetectionResult.Detected)
        assertEquals("leica_q3", (result as CameraDetectionResult.Detected).originKey)
    }

    @Test
    fun `disabled rule is ignored during detection`() {
        val disabledNikon = DefaultCameraRules.all.map {
            if (it.targetFolder == "nikon") it.copy(isEnabled = false) else it
        }
        val files = listOf(
            dir("DCIM/100NCZ50"),
            file("DCIM/100NCZ50/DSC_0001.NEF"),
        )
        val result = detector.detect(files, disabledNikon)
        assertEquals(CameraDetectionResult.Unknown, result)
    }

    private fun dir(path: String) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = path.substringBeforeLast('/', ""),
        isDirectory = true,
        sizeBytes = 0L,
        lastModifiedMillis = 1_000L,
    )

    private fun file(path: String) = StorageFileItem(
        id = path,
        name = path.substringAfterLast('/'),
        relativePath = path,
        parentPath = path.substringBeforeLast('/', ""),
        isDirectory = false,
        sizeBytes = 1024L,
        lastModifiedMillis = 1_000L,
        category = FileCategory.PHOTO,
    )
}
