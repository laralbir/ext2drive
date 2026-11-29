package com.laralnet.ext2drive.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeEnvironmentPolicyTest {

    @Test
    fun `allows demo mode only in debug build on emulator`() {
        val env = RuntimeEnvironmentPolicy.resolveEnvironment(isDebugBuild = true, isEmulator = true)
        assertEquals(AppEnvironment.DEVELOPMENT, env)
        assertTrue(env.isDemoModeAllowed)
    }

    @Test
    fun `classifies debug build on physical device as STAGING and disables demo mode`() {
        val env = RuntimeEnvironmentPolicy.resolveEnvironment(isDebugBuild = true, isEmulator = false)
        assertEquals(AppEnvironment.STAGING, env)
        assertFalse(env.isDemoModeAllowed)
    }

    @Test
    fun `classifies release build as PRODUCTION on both emulator and physical device`() {
        val emuRelease = RuntimeEnvironmentPolicy.resolveEnvironment(isDebugBuild = false, isEmulator = true)
        val phoneRelease = RuntimeEnvironmentPolicy.resolveEnvironment(isDebugBuild = false, isEmulator = false)

        assertEquals(AppEnvironment.PRODUCTION, emuRelease)
        assertFalse(emuRelease.isDemoModeAllowed)
        assertEquals(AppEnvironment.PRODUCTION, phoneRelease)
        assertFalse(phoneRelease.isDemoModeAllowed)
    }

    @Test
    fun `detects Android emulator vs physical Pixel 10 Pro XL accurately`() {
        val isEmu = RuntimeEnvironmentPolicy.isEmulatorDevice(
            fingerprint = "google/sdk_gphone16k_arm64/emu64a16k:16/...",
            model = "sdk_gphone16k_arm64",
            manufacturer = "Google",
            brand = "google",
            device = "emu64a16k",
            product = "sdk_gphone16k_arm64",
            hardware = "ranchu",
        )
        assertTrue(isEmu)

        val isPixelPhysical = RuntimeEnvironmentPolicy.isEmulatorDevice(
            fingerprint = "google/mustang/mustang:16/BP2A.250605/...",
            model = "Pixel 10 Pro XL",
            manufacturer = "Google",
            brand = "google",
            device = "mustang",
            product = "mustang",
            hardware = "mustang",
        )
        assertFalse(isPixelPhysical)
    }
}
