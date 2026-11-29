package com.laralnet.ext2drive.ui

sealed interface BackAction {
    data object CloseUpdateDialog : BackAction
    data object NavigateExplorerUp : BackAction
    data class NavigateTo(val destination: AppDestination) : BackAction
    data class WarnDoublePressToExit(val message: String) : BackAction
    data object ExitApp : BackAction
}

/**
 * Prevents accidental app closure on a single system Back press: navigates cleanly through
 * nested screens and requires a second Back press within [windowMillis] on Home to exit.
 */
class BackNavigationPolicy(
    private val windowMillis: Long = 2_000L,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private var lastHomeBackPressMillis: Long = 0L

    fun resetExitPrompt() {
        lastHomeBackPressMillis = 0L
    }

    fun onBackPressed(
        destination: AppDestination,
        explorerCurrentFolder: String,
        showUpdateDialog: Boolean,
        isBackupRunning: Boolean,
    ): BackAction {
        if (showUpdateDialog) {
            return BackAction.CloseUpdateDialog
        }

        if (destination == AppDestination.EXPLORER && explorerCurrentFolder.isNotEmpty()) {
            return BackAction.NavigateExplorerUp
        }

        if (destination == AppDestination.ABOUT) {
            return BackAction.NavigateTo(AppDestination.SETTINGS)
        }

        if (destination != AppDestination.HOME) {
            resetExitPrompt()
            return BackAction.NavigateTo(AppDestination.HOME)
        }

        val now = clockMillis()
        val elapsed = now - lastHomeBackPressMillis
        return if (lastHomeBackPressMillis > 0L && elapsed <= windowMillis) {
            resetExitPrompt()
            BackAction.ExitApp
        } else {
            lastHomeBackPressMillis = now
            val msg = if (isBackupRunning) {
                "Hay un backup activo en segundo plano · Pulsa atrás de nuevo para salir"
            } else {
                "Pulsa atrás de nuevo para salir de Ext2Drive"
            }
            BackAction.WarnDoublePressToExit(msg)
        }
    }
}
