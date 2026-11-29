package com.laralnet.ext2drive.data

import android.os.Build
import com.laralnet.ext2drive.BuildConfig
import com.laralnet.ext2drive.domain.AppEnvironment
import com.laralnet.ext2drive.domain.RuntimeEnvironmentPolicy

object DeviceEnvironmentDetector {
    fun currentEnvironment(): AppEnvironment {
        val isEmulator = RuntimeEnvironmentPolicy.isEmulatorDevice(
            fingerprint = Build.FINGERPRINT.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            hardware = Build.HARDWARE.orEmpty(),
        )
        return RuntimeEnvironmentPolicy.resolveEnvironment(
            isDebugBuild = BuildConfig.DEBUG,
            isEmulator = isEmulator,
        )
    }
}
