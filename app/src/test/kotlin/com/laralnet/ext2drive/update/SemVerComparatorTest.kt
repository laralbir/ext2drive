package com.laralnet.ext2drive.update

import com.laralnet.ext2drive.domain.SemVerComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerComparatorTest {

    @Test
    fun `detects newer patch, minor, and major versions with or without v prefix`() {
        assertTrue(SemVerComparator.isNewerVersion(candidate = "v1.0.1", current = "1.0.0"))
        assertTrue(SemVerComparator.isNewerVersion(candidate = "1.1.0", current = "1.0.9"))
        assertTrue(SemVerComparator.isNewerVersion(candidate = "v2.0.0", current = "1.9.9"))
    }

    @Test
    fun `returns false for same or older versions`() {
        assertFalse(SemVerComparator.isNewerVersion(candidate = "v1.0.0", current = "1.0.0"))
        assertFalse(SemVerComparator.isNewerVersion(candidate = "0.9.9", current = "1.0.0"))
        assertFalse(SemVerComparator.isNewerVersion(candidate = "1.0.0-beta.1", current = "1.0.0"))
    }

    @Test
    fun `stable release is newer than same-version prerelease`() {
        assertTrue(SemVerComparator.isNewerVersion(candidate = "v1.2.0", current = "1.2.0-rc.1"))
    }
}
