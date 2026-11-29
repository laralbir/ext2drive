package com.laralnet.ext2drive.domain

object SemVerComparator {

    private data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val isPreRelease: Boolean,
        val preReleaseLabel: String,
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)
            if (isPreRelease != other.isPreRelease) {
                return if (isPreRelease) -1 else 1
            }
            return preReleaseLabel.compareTo(other.preReleaseLabel)
        }
    }

    fun normalizeVersionName(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val parsedCandidate = parse(candidate) ?: return false
        val parsedCurrent = parse(current) ?: return false
        return parsedCandidate > parsedCurrent
    }

    private fun parse(raw: String): ParsedVersion? {
        val cleaned = normalizeVersionName(raw)
        if (cleaned.isEmpty()) return null
        val dashIdx = cleaned.indexOf('-')
        val core = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val pre = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""
        val parts = core.split('.')
        val major = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return ParsedVersion(
            major = major,
            minor = minor,
            patch = patch,
            isPreRelease = pre.isNotEmpty(),
            preReleaseLabel = pre,
        )
    }
}
