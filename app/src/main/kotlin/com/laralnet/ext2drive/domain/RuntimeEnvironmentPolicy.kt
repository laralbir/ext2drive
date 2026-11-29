package com.laralnet.ext2drive.domain

enum class AppEnvironment(
    val label: String,
    val isDemoModeAllowed: Boolean,
) {
    DEVELOPMENT("Development · Emulador", isDemoModeAllowed = true),
    STAGING("Staging", isDemoModeAllowed = false),
    PRODUCTION("Producción", isDemoModeAllowed = false),
}

object RuntimeEnvironmentPolicy {

    fun resolveEnvironment(isDebugBuild: Boolean, isEmulator: Boolean): AppEnvironment {
        return when {
            !isDebugBuild -> AppEnvironment.PRODUCTION
            isEmulator -> AppEnvironment.DEVELOPMENT
            else -> AppEnvironment.STAGING
        }
    }

    fun isEmulatorDevice(
        fingerprint: String,
        model: String,
        manufacturer: String,
        brand: String,
        device: String,
        product: String,
        hardware: String,
    ): Boolean {
        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            model.contains("sdk_gphone") ||
            manufacturer.contains("Genymotion") ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            device.startsWith("emu64") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }
}
