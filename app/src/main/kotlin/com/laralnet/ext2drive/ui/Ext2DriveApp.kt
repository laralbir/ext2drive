package com.laralnet.ext2drive.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.AppUpdateState
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.DetectedRemovableVolume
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
    var showUpdateDialog by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(650L)
        showSplash = false
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val backPolicy = remember { BackNavigationPolicy() }

    LaunchedEffect(uiState.currentDestination) {
        backPolicy.resetExitPrompt()
    }

    BackHandler(enabled = !showSplash) {
        val isBackupRunning = uiState.backupState is BackupState.Scanning ||
            uiState.backupState is BackupState.Uploading ||
            uiState.backupState is BackupState.AwaitingConflictResolution ||
            uiState.backupState is BackupState.AwaitingUnknownOrigin

        when (
            val action = backPolicy.onBackPressed(
                destination = uiState.currentDestination,
                explorerCurrentFolder = uiState.explorerCurrentFolder,
                showUpdateDialog = showUpdateDialog,
                isBackupRunning = isBackupRunning,
            )
        ) {
            BackAction.CloseUpdateDialog -> showUpdateDialog = false
            BackAction.NavigateExplorerUp -> viewModel.navigateExplorerUp()
            is BackAction.NavigateTo -> viewModel.navigateTo(action.destination)
            is BackAction.WarnDoublePressToExit -> {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(action.message)
                }
            }
            BackAction.ExitApp -> (context as? Activity)?.finish()
        }
    }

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
            val isCompactLandscape = isTablet && maxHeight < 500.dp
            val railWidth = if (isCompactLandscape) 64.dp else 72.dp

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
                        CompactNavigationRail(
                            navItems = navItems,
                            currentDestination = uiState.currentDestination,
                            railWidth = railWidth,
                            onNavigate = viewModel::navigateTo,
                        )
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
                                onOpenUpdateDialog = { showUpdateDialog = true },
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
                                onOpenDriveFolderBrowser = viewModel::openDriveFolderBrowser,
                                onEnterDriveFolder = viewModel::enterDriveFolder,
                                onNavigateDriveUp = viewModel::navigateDriveFolderUp,
                                onNavigateDriveBreadcrumb = viewModel::navigateDriveBreadcrumb,
                                onSelectCurrentDriveFolder = viewModel::selectCurrentBrowseFolder,
                                onSelectDriveFolder = viewModel::selectDriveRootFolder,
                                onCreateDriveFolder = viewModel::createAndSelectDriveFolder,
                                onNetworkPolicyChange = viewModel::updateNetworkPolicy,
                                onBackupModeChange = viewModel::updateBackupMode,
                                onMaxConcurrentUploadsChange = viewModel::updateMaxConcurrentUploads,
                                onThemeModeChange = viewModel::updateThemeMode,
                                onFontScaleChange = viewModel::updateFontScale,
                                onAutoCheckUpdatesChange = viewModel::updateAutoCheckUpdates,
                                onUpdateFrequencyChange = viewModel::updateCheckFrequency,
                                onAutoDownloadOnWifiChange = viewModel::updateAutoDownloadOnWifi,
                                onCheckForUpdatesNow = { viewModel.checkForUpdates(manual = true) },
                                onDownloadUpdate = { viewModel.downloadAvailableUpdate() },
                                onInstallUpdate = viewModel::installDownloadedUpdate,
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
                                onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                                onOpenUpdateDialog = { showUpdateDialog = true },
                            )
                        }
                    }
                }
            }

            if (showUpdateDialog) {
                AppUpdateDialog(
                    state = uiState.appUpdateState,
                    onDismiss = { showUpdateDialog = false },
                    onDownload = { viewModel.downloadAvailableUpdate() },
                    onInstall = {
                        viewModel.installDownloadedUpdate()
                        showUpdateDialog = false
                    },
                )
            }

            val detectedVolume = uiState.pendingExternalVolumePrompt
            if (detectedVolume != null && !showSplash) {
                ExternalVolumeDetectedDialog(
                    volume = detectedVolume,
                    onSelect = { viewModel.acceptExternalVolumePrompt(detectedVolume) },
                    onDismiss = { viewModel.dismissExternalVolumePrompt(detectedVolume) },
                )
            }

            Ext2DriveSplashOverlay(visible = showSplash)
        }
    }
}

@Composable
private fun ExternalVolumeDetectedDialog(
    volume: DetectedRemovableVolume,
    onSelect: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        icon = { Icon(Icons.Rounded.Usb, contentDescription = null, tint = palette.primary) },
        title = { Text("Almacenamiento externo detectado") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Se ha conectado \"${volume.label}\". ¿Quieres seleccionarlo ahora para analizar su contenido y preparar el backup?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                if (!volume.isAlreadyAuthorized) {
                    Text(
                        text = "Se abrirá el selector de Android en esta unidad para que concedas acceso a su carpeta raíz o DCIM.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onSelect) {
                Text("Seleccionar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Ahora no")
            }
        },
    )
}

@Composable
private fun CompactNavigationRail(
    navItems: List<Triple<AppDestination, String, ImageVector>>,
    currentDestination: AppDestination,
    railWidth: Dp,
    onNavigate: (AppDestination) -> Unit,
) {
    val palette = LocalSoftPalette.current
    Surface(
        color = palette.surface,
        modifier = Modifier
            .width(railWidth)
            .fillMaxHeight(),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                navItems.forEach { (dest, label, icon) ->
                    val selected = currentDestination == dest
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onNavigate(dest) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 44.dp, height = 30.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .background(if (selected) palette.primaryContainer else Color.Transparent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) palette.primary else palette.textSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) palette.primary else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    }
                }
            }
            VerticalDivider(thickness = 1.dp, color = palette.border)
        }
    }
}

@Composable
private fun AppUpdateDialog(
    state: AppUpdateState,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val release = when (state) {
        is AppUpdateState.UpdateAvailable -> state.release
        is AppUpdateState.Downloading -> state.release
        is AppUpdateState.ReadyToInstall -> state.release
        else -> null
    } ?: return

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        icon = { Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = palette.primary) },
        title = { Text("Actualización disponible: v${release.versionName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Archivo firmado desde GitHub: ${release.apkFileName} (${ByteFormatter.formatBytes(release.apkSizeBytes)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary,
                )
                if (state is AppUpdateState.Downloading) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Descargando ${(state.fraction * 100).toInt()}%...",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.primary,
                    )
                    LinearProgressIndicator(
                        progress = { state.fraction },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            when (state) {
                is AppUpdateState.UpdateAvailable -> Button(onClick = onDownload) {
                    Text("Descargar APK")
                }
                is AppUpdateState.ReadyToInstall -> Button(onClick = onInstall) {
                    Text("Instalar ahora")
                }
                else -> Unit
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Más tarde")
            }
        },
    )
}
