package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.CameraDetectionResult
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.domain.model.StorageFileItem

object DefaultCameraRules {
    val all: List<CameraRule> = listOf(
        CameraRule(
            id = "rule_nikon",
            name = "Nikon (Z50II / Mirrorless / DSLR)",
            targetFolder = "nikon",
            folderPatterns = listOf("100NCZ50", "101NCZ50", "100NIKON", "101NIKON", "NCZ_"),
            fileExtensions = listOf(".nef", ".nrw", ".ndf"),
            filenamePrefixes = listOf("DSC_", "NCZ_"),
            priority = 10,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_gopro",
            name = "GoPro (HERO 9 Black / Action)",
            targetFolder = "gopro",
            folderPatterns = listOf("100GOPRO", "101GOPRO", "GOPRO"),
            fileExtensions = listOf(".lrv", ".thm"),
            filenamePrefixes = listOf("GX", "GH", "GOPR", "GP"),
            priority = 20,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_insta360",
            name = "Insta360 (X4 / X3 / Ace)",
            targetFolder = "insta360",
            folderPatterns = listOf("Camera01", "Camera02", "Insta360"),
            fileExtensions = listOf(".insv", ".insp", ".list"),
            filenamePrefixes = listOf("VID_", "IMG_", "LRV_"),
            priority = 30,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_dji",
            name = "DJI (Osmo / Mavic / Mini)",
            targetFolder = "dji",
            folderPatterns = listOf("100MEDIA", "DJI_001", "PANORAMA"),
            fileExtensions = listOf(".srt"),
            filenamePrefixes = listOf("DJI_"),
            priority = 40,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_sony",
            name = "Sony Alpha / ZV",
            targetFolder = "sony",
            folderPatterns = listOf("100MSDCF", "M4ROOT", "PRIVATE/M4ROOT"),
            fileExtensions = listOf(".arw"),
            filenamePrefixes = listOf("DSC0", "C00"),
            priority = 50,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_canon",
            name = "Canon EOS",
            targetFolder = "canon",
            folderPatterns = listOf("100CANON", "101CANON", "CANONMSC"),
            fileExtensions = listOf(".cr2", ".cr3"),
            filenamePrefixes = listOf("MVI_"),
            priority = 60,
            isCustom = false,
            isEnabled = true,
        ),
        CameraRule(
            id = "rule_fujifilm",
            name = "Fujifilm X / GFX",
            targetFolder = "fujifilm",
            folderPatterns = listOf("100_FUJI", "101_FUJI"),
            fileExtensions = listOf(".raf"),
            filenamePrefixes = listOf("DSCF"),
            priority = 70,
            isCustom = false,
            isEnabled = true,
        ),
    )
}

/**
 * Inspects directory paths, extensions, and filename prefixes on an external volume
 * to determine the source camera and target Google Drive subfolder.
 */
class CameraDetector {
    fun detect(files: List<StorageFileItem>, rules: List<CameraRule>): CameraDetectionResult {
        if (files.isEmpty()) return CameraDetectionResult.Unknown

        val enabledRules = rules.filter { it.isEnabled }.sortedBy { it.priority }
        val lowerPaths = files.map { it.relativePath.lowercase() }
        val nonDirectories = files.filterNot { it.isDirectory }
        val lowerNames = nonDirectories.map { it.name.lowercase() }

        for (rule in enabledRules) {
            val folderMatch = rule.folderPatterns.firstOrNull { pattern ->
                val token = pattern.lowercase()
                lowerPaths.any { path ->
                    path.split('/').any { segment -> segment.contains(token) } || path.contains(token)
                }
            }
            if (folderMatch != null) {
                return CameraDetectionResult.Detected(
                    originKey = rule.targetFolder,
                    displayName = rule.name,
                    ruleId = rule.id,
                    matchedReason = "Carpeta detectada: $folderMatch",
                )
            }

            val extMatch = rule.fileExtensions.firstOrNull { ext ->
                val normalizedExt = ext.lowercase().let { if (it.startsWith(".")) it else ".$it" }
                lowerNames.any { it.endsWith(normalizedExt) }
            }
            if (extMatch != null) {
                return CameraDetectionResult.Detected(
                    originKey = rule.targetFolder,
                    displayName = rule.name,
                    ruleId = rule.id,
                    matchedReason = "Extensión detectada: $extMatch",
                )
            }

            val prefixMatch = rule.filenamePrefixes.firstOrNull { prefix ->
                val normalizedPrefix = prefix.lowercase()
                lowerNames.any { it.startsWith(normalizedPrefix) }
            }
            if (prefixMatch != null) {
                return CameraDetectionResult.Detected(
                    originKey = rule.targetFolder,
                    displayName = rule.name,
                    ruleId = rule.id,
                    matchedReason = "Prefijo de archivo detectado: $prefixMatch",
                )
            }
        }

        return CameraDetectionResult.Unknown
    }
}
