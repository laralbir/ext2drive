package com.laralnet.ext2drive.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackNavigationPolicyTest {

    @Test
    fun `closes update dialog first when open`() {
        val policy = BackNavigationPolicy()
        val action = policy.onBackPressed(
            destination = AppDestination.HOME,
            explorerCurrentFolder = "",
            showUpdateDialog = true,
            isBackupRunning = false,
        )
        assertEquals(BackAction.CloseUpdateDialog, action)
    }

    @Test
    fun `navigates up inside explorer subfolders before leaving explorer`() {
        val policy = BackNavigationPolicy()
        assertEquals(
            BackAction.NavigateExplorerUp,
            policy.onBackPressed(AppDestination.EXPLORER, "DCIM/100NCZ50", false, false),
        )
        assertEquals(
            BackAction.NavigateTo(AppDestination.HOME),
            policy.onBackPressed(AppDestination.EXPLORER, "", false, false),
        )
    }

    @Test
    fun `navigates back from About to Settings and from other screens to Home`() {
        val policy = BackNavigationPolicy()
        assertEquals(
            BackAction.NavigateTo(AppDestination.SETTINGS),
            policy.onBackPressed(AppDestination.ABOUT, "", false, false),
        )
        assertEquals(
            BackAction.NavigateTo(AppDestination.HOME),
            policy.onBackPressed(AppDestination.CAMERA_RULES, "", false, false),
        )
        assertEquals(
            BackAction.NavigateTo(AppDestination.HOME),
            policy.onBackPressed(AppDestination.LOGS, "", false, false),
        )
        assertEquals(
            BackAction.NavigateTo(AppDestination.HOME),
            policy.onBackPressed(AppDestination.SETTINGS, "", false, false),
        )
    }

    @Test
    fun `requires double back press within 2000ms on Home to exit`() {
        var now = 1_000L
        val policy = BackNavigationPolicy(windowMillis = 2_000L, clockMillis = { now })

        val first = policy.onBackPressed(AppDestination.HOME, "", false, isBackupRunning = false)
        assertTrue(first is BackAction.WarnDoublePressToExit)

        // Second press within window -> exit
        now = 2_500L
        val second = policy.onBackPressed(AppDestination.HOME, "", false, isBackupRunning = false)
        assertEquals(BackAction.ExitApp, second)
    }

    @Test
    fun `resets exit warning after timeout window expires and warns about active backup`() {
        var now = 1_000L
        val policy = BackNavigationPolicy(windowMillis = 2_000L, clockMillis = { now })

        val first = policy.onBackPressed(AppDestination.HOME, "", false, isBackupRunning = true)
        assertTrue(first is BackAction.WarnDoublePressToExit)
        assertTrue((first as BackAction.WarnDoublePressToExit).message.contains("segundo plano", ignoreCase = true))

        // Wait past window -> asks again instead of exiting
        now = 4_000L
        val afterTimeout = policy.onBackPressed(AppDestination.HOME, "", false, isBackupRunning = true)
        assertTrue(afterTimeout is BackAction.WarnDoublePressToExit)
    }
}
