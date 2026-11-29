package com.laralnet.ext2drive.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.ui.screens.AboutScreen
import com.laralnet.ext2drive.ui.screens.BackupScreen
import com.laralnet.ext2drive.ui.screens.CameraRulesScreen
import com.laralnet.ext2drive.ui.screens.ExplorerScreen
import com.laralnet.ext2drive.ui.screens.HomeScreen
import com.laralnet.ext2drive.ui.screens.LogsScreen
import com.laralnet.ext2drive.ui.screens.SettingsScreen
import com.laralnet.ext2drive.ui.theme.Ext2DriveSplashOverlay
import com.laralnet.ext2drive.ui.theme.Ext2DriveTheme
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun Ext2DriveApp(
    uiState: Ext2DriveUiState,
    viewModel: Ext2DriveViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenSafPicker: () -> Unit,
) {
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(650L)
        showSplash = false
    }

    val scope = rememberCoroutineScope()

    Ext2DriveTheme(
        themeMode = uiState.settings.themeMode,
        fontScaleOption = uiState.settings.fontScale,
    ) {
        val palette = LocalSoftPalette.current
        val navItems = listOf(
            Triple(AppDestination.HOME, "Inicio", Icons.Rounded.Home),
            Triple(AppDestination.EXPLORER, "Explorar", Icons.Rounded.FolderOpen),
            Triple(AppDestination.BACKUP, "Backup", Icons.Rounded.Backup),
            Triple(AppDestination.SETTINGS, "Ajustes", Icons.Rounded.Settings),
        )
        val showTopLevelNav = uiState.currentDestination in navItems.map { it.first }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp

            Scaffold(
                containerColor = palette.canvas,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isTablet && showTopLevelNav) {
                        NavigationBar(
                            containerColor = palette.surface,
                            tonalElevation = 0.dp,
                        ) {
                            navItems.forEach { (dest, label, icon) ->
                                val selected = uiState.currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = palette.primary,
                                        selectedTextColor = palette.primary,
                                        indicatorColor = palette.primaryContainer,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (isTablet && showTopLevelNav) {
                        NavigationRail(
                            containerColor = palette.surface,
                            modifier = Modifier
                                .fillMaxHeight()
                                .background(palette.surface),
                        ) {
                            navItems.forEach { (dest, label, icon) ->
                                val selected = uiState.currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(dest) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = palette.primary,
                                        selectedTextColor = palette.primary,
                                        indicatorColor = palette.primaryContainer,
                                        unselectedIconColor = palette.textSecondary,
                                        unselectedTextColor = palette.textSecondary,
                                    ),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (uiState.currentDestination) {
                            AppDestination.HOME -> HomeScreen(
                                uiState = uiState,
                                isTablet = isTablet,
                                onOpenSafPicker = onOpenSafPicker,
                                onSelectDemoProfile = viewModel::selectDemoCardProfile,
                                onStartFullBackup = viewModel::startFullBackup,
                                onNavigate = viewModel::navigateTo,
                                onSimulateModifiedFile = viewModel::simulateModifiedFileOnCard,
                                onSimulateDisconnect = viewModel::simulateUsbDisconnect,
                                onReconnectDemo = viewModel::reconnectDemoCard,
                            )
                            AppDestination.EXPLORER -> ExplorerScreen(
                                uiState = uiState,
                                isTablet = isTablet,
                                onOpenFolder = viewModel::openExplorerFolder,
                                onNavigateUp = viewModel::navigateExplorerUp,
                                onSearchChange = viewModel::setExplorerSearchQuery,
                                onCategoryFilterChange = viewModel::setExplorerCategoryFilter,
                                onToggleGridMode = viewModel::toggleExplorerGridMode,
                                onToggleSelection = viewModel::toggleSelection,
                                onClearSelection = viewModel::clearSelection,
                                onBackupSelection = viewModel::startSelectedBackup,
                                onGoHome = { viewModel.navigateTo(AppDestination.HOME) },
                            )
                            AppDestination.BACKUP -> BackupScreen(
                                uiState = uiState,
                                isTablet = isTablet,
                                onStartFullBackup = viewModel::startFullBackup,
                                onAbortBackup = viewModel::abortBackup,
                                onSubmitUnknownOrigin = viewModel::submitUnknownOriginFolder,
                                onSubmitConflict = viewModel::submitConflictResolution,
                                onResetToIdle = viewModel::dismissBackupCompletion,
                                onNavigate = viewModel::navigateTo,
                            )
                            AppDestination.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onConnectGoogleDrive = viewModel::connectGoogleDriveAccount,
                                onEnableDemoAccount = viewModel::enableDemoAccount,
                                onSelectDriveFolder = viewModel::selectDriveRootFolder,
                                onCreateDriveFolder = viewModel::createAndSelectDriveFolder,
                                onRefreshDriveFolders = viewModel::refreshDriveFolders,
                                onNetworkPolicyChange = viewModel::updateNetworkPolicy,
                                onBackupModeChange = viewModel::updateBackupMode,
                                onThemeModeChange = viewModel::updateThemeMode,
                                onFontScaleChange = viewModel::updateFontScale,
                                onClearUploadHistory = viewModel::clearUploadedHistory,
                                onNavigate = viewModel::navigateTo,
                            )
                            AppDestination.CAMERA_RULES -> CameraRulesScreen(
                                uiState = uiState,
                                onBack = { viewModel.navigateTo(AppDestination.HOME) },
                                onToggleEnabled = viewModel::toggleRuleEnabled,
                                onSaveRule = viewModel::saveCameraRule,
                                onDeleteRule = viewModel::deleteCameraRule,
                                onResetDefaults = viewModel::resetDefaultCameraRules,
                            )
                            AppDestination.LOGS -> LogsScreen(
                                uiState = uiState,
                                onBack = { viewModel.navigateTo(AppDestination.HOME) },
                                onClearLogs = viewModel::clearLogs,
                                exportText = viewModel::buildLogsExportText,
                                onNotify = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            )
                            AppDestination.ABOUT -> AboutScreen(
                                uiState = uiState,
                                onBack = { viewModel.navigateTo(AppDestination.SETTINGS) },
                            )
                        }
                    }
                }
            }

            Ext2DriveSplashOverlay(visible = showSplash)
        }
    }
}
