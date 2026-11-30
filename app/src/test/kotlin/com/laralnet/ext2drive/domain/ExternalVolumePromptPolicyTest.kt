package com.laralnet.ext2drive.domain

import com.laralnet.ext2drive.domain.model.DetectedRemovableVolume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalVolumePromptPolicyTest {

    private val sdCard = DetectedRemovableVolume(
        id = "ABCD-1234",
        label = "NIKON Z50II SD",
        uuid = "ABCD-1234",
        isAlreadyAuthorized = false,
        matchedAuthorizedDeviceId = null,
    )

    private val authorizedSd = DetectedRemovableVolume(
        id = "EFGH-5678",
        label = "GOPRO SD",
        uuid = "EFGH-5678",
        isAlreadyAuthorized = true,
        matchedAuthorizedDeviceId = "content://com.android.externalstorage.documents/tree/EFGH-5678%3A",
    )

    @Test
    fun `newly mounted removable volume triggers prompt`() {
        val policy = ExternalVolumePromptPolicy()

        val prompt = policy.evaluate(
            mountedVolumes = listOf(sdCard),
            activeDeviceId = null,
            isBackupRunning = false,
        )

        assertEquals(sdCard, prompt)
    }

    @Test
    fun `already active authorized volume does not trigger redundant prompt`() {
        val policy = ExternalVolumePromptPolicy()

        val prompt = policy.evaluate(
            mountedVolumes = listOf(authorizedSd),
            activeDeviceId = authorizedSd.matchedAuthorizedDeviceId,
            isBackupRunning = false,
        )

        assertNull(prompt)
    }

    @Test
    fun `dismissing a volume suppresses re-prompt until physically unplugged and reconnected`() {
        val policy = ExternalVolumePromptPolicy()

        assertEquals(
            sdCard,
            policy.evaluate(listOf(sdCard), activeDeviceId = null, isBackupRunning = false),
        )

        policy.dismiss(sdCard.id)

        // Remains suppressed while still connected
        assertNull(policy.evaluate(listOf(sdCard), activeDeviceId = null, isBackupRunning = false))

        // Unplugging clears dismissal state
        assertNull(policy.evaluate(emptyList(), activeDeviceId = null, isBackupRunning = false))

        // Plugging back in prompts again
        assertEquals(
            sdCard,
            policy.evaluate(listOf(sdCard), activeDeviceId = null, isBackupRunning = false),
        )
    }

    @Test
    fun `marking volume selected suppresses duplicate prompt even if saf picker cancelled until reconnect`() {
        val policy = ExternalVolumePromptPolicy()

        policy.markSelected(sdCard.id)
        assertNull(policy.evaluate(listOf(sdCard), activeDeviceId = null, isBackupRunning = false))

        // Reconnect clears previous selection suppression
        policy.evaluate(emptyList(), activeDeviceId = null, isBackupRunning = false)
        assertEquals(
            sdCard,
            policy.evaluate(listOf(sdCard), activeDeviceId = null, isBackupRunning = false),
        )
    }

    @Test
    fun `never prompts while backup is actively running`() {
        val policy = ExternalVolumePromptPolicy()

        val prompt = policy.evaluate(
            mountedVolumes = listOf(sdCard),
            activeDeviceId = null,
            isBackupRunning = true,
        )

        assertNull(prompt)
    }
}
