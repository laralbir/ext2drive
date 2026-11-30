package com.laralnet.ext2drive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.BuildConfig
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.AppUpdateState
import com.laralnet.ext2drive.domain.model.BackupMode
import com.laralnet.ext2drive.domain.model.DriveFolder
import com.laralnet.ext2drive.domain.model.NetworkPolicy
import com.laralnet.ext2drive.domain.model.UpdateCheckFrequency
import com.laralnet.ext2drive.domain.model.UploadConcurrency
import com.laralnet.ext2drive.ui.AppDestination
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.FontScaleOption
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.ThemeMode

@Composable
fun SettingsScreen(
    uiState: Ext2DriveUiState,
    onConnectGoogleDrive: () -> Unit,
    onEnableDemoAccount: () -> Unit,
    onOpenDriveFolderBrowser: () -> Unit,
    onEnterDriveFolder: (DriveFolder) -> Unit,
    onNavigateDriveUp: () -> Unit,
    onNavigateDriveBreadcrumb: (Int) -> Unit,
    onSelectCurrentDriveFolder: (() -> Unit) -> Unit,
    onSelectDriveFolder: (DriveFolder, () -> Unit) -> Unit,
    onCreateDriveFolder: (String, Boolean, () -> Unit) -> Unit,
    onNetworkPolicyChange: (NetworkPolicy) -> Unit,
    onBackupModeChange: (BackupMode) -> Unit,
    onMaxConcurrentUploadsChange: (Int) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onFontScaleChange: (FontScaleOption) -> Unit,
    onAutoCheckUpdatesChange: (Boolean) -> Unit,
    onUpdateFrequencyChange: (UpdateCheckFrequency) -> Unit,
    onAutoDownloadOnWifiChange: (Boolean) -> Unit,
    onCheckForUpdatesNow: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onClearUploadHistory: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
) {
    val palette = LocalSoftPalette.current
    val uriHandler = LocalUriHandler.current
    var showFolderDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Cuenta Google Drive, red, automatización y apariencia",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        // Google Drive account & destination folder
        item {
            SoftCard {
                Text(
                    text = "Google Drive",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.AccountCircle, contentDescription = null, tint = palette.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.settings.driveAccount?.displayName ?: "Ninguna cuenta conectada",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = uiState.settings.driveAccount?.email ?: "Elige una cuenta Google para respaldar",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onConnectGoogleDrive,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(SoftRadius.Pill),
                    ) {
                        Text("Elegir cuenta Google")
                    }
                    if (uiState.isDemoModeAllowed) {
                        OutlinedButton(
                            onClick = onEnableDemoAccount,
                            shape = RoundedCornerShape(SoftRadius.Pill),
                        ) {
                            Text("Modo Demo")
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(SoftRadius.Control))
                        .clickable {
                            onOpenDriveFolderBrowser()
                            showFolderDialog = true
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = palette.teal)
                        Column {
                            Text("Carpeta base en Drive", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${uiState.settings.rootDriveFolderName}/<cámara>",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textSecondary)
                }
            }
        }

        // Network & Backup Mode
        item {
            SoftCard {
                Text("Red y automatización", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                Text("Conexión permitida", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                NetworkPolicy.entries.forEach { policy ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onNetworkPolicyChange(policy) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = uiState.settings.networkPolicy == policy,
                            onClick = { onNetworkPolicyChange(policy) },
                        )
                        Column {
                            Text(policy.label, style = MaterialTheme.typography.titleMedium)
                            Text(policy.description, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(10.dp))
                Text("Modo de disparo del backup", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                BackupMode.entries.forEach { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onBackupModeChange(mode) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = uiState.settings.backupMode == mode,
                            onClick = { onBackupModeChange(mode) },
                        )
                        Column {
                            Text(mode.label, style = MaterialTheme.typography.titleMedium)
                            Text(mode.description, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = palette.border)
                Spacer(Modifier.height(10.dp))
                Text("Subida simultánea de archivos", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UploadConcurrency.OPTIONS.forEach { count ->
                        val active = uiState.settings.maxConcurrentUploads == count
                        OutlinedButton(
                            onClick = { onMaxConcurrentUploadsChange(count) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(SoftRadius.Pill),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) palette.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        ) {
                            Text(count.toString(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = when (uiState.settings.maxConcurrentUploads) {
                        1 -> "Modo secuencial (1 a 1): menor consumo de batería y red."
                        2, 3 -> "Equilibrado (recomendado): sube ${uiState.settings.maxConcurrentUploads} archivos a la vez para acelerar RAW y vídeos."
                        else -> "Alta velocidad: hasta ${uiState.settings.maxConcurrentUploads} subidas paralelas simultáneas (ideal con Wi-Fi rápido)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        // Appearance & Font Scale
        item {
            SoftCard {
                Text("Apariencia y lectura", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(10.dp))
                Text("Tema de la aplicación", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val active = uiState.settings.themeMode == mode
                        OutlinedButton(
                            onClick = { onThemeModeChange(mode) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(SoftRadius.Pill),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) palette.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        ) {
                            Text(
                                text = when (mode) {
                                    ThemeMode.SYSTEM -> "Auto"
                                    ThemeMode.LIGHT -> "Claro"
                                    ThemeMode.DARK -> "Oscuro"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Tamaño de letra", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FontScaleOption.entries.forEach { option ->
                        val active = uiState.settings.fontScale == option
                        OutlinedButton(
                            onClick = { onFontScaleChange(option) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(SoftRadius.Pill),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) palette.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        ) {
                            Text(option.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Vista previa: Así se leerán los nombres de archivos y mensajes de ayuda.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        // GitHub Auto-Updater
        item {
            SoftCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = palette.primary)
                    Column {
                        Text("Actualizaciones (GitHub)", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Versión actual: v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Buscar actualizaciones automáticamente", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Consulta las releases oficiales firmadas en GitHub",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                    Switch(
                        checked = uiState.settings.autoCheckUpdates,
                        onCheckedChange = onAutoCheckUpdatesChange,
                    )
                }

                if (uiState.settings.autoCheckUpdates) {
                    Spacer(Modifier.height(10.dp))
                    Text("Frecuencia de comprobación", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        UpdateCheckFrequency.entries.forEach { freq ->
                            val active = uiState.settings.updateCheckFrequency == freq
                            OutlinedButton(
                                onClick = { onUpdateFrequencyChange(freq) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(SoftRadius.Pill),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (active) palette.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                ),
                            ) {
                                Text(
                                    text = when (freq) {
                                        UpdateCheckFrequency.MANUAL -> "Manual"
                                        UpdateCheckFrequency.ON_APP_START -> "Al abrir"
                                        UpdateCheckFrequency.DAILY -> "Diaria"
                                        UpdateCheckFrequency.WEEKLY -> "Semanal"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Descargar APK automáticamente en Wi-Fi", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Prepara la actualización sin gastar datos móviles",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                            )
                        }
                        Switch(
                            checked = uiState.settings.autoDownloadOnWifi,
                            onCheckedChange = onAutoDownloadOnWifiChange,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                when (val upd = uiState.appUpdateState) {
                    AppUpdateState.Checking -> {
                        Text(
                            text = "Comprobando releases en GitHub...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primary,
                        )
                    }
                    is AppUpdateState.UpToDate -> {
                        Text(
                            text = "Tienes la última versión disponible (v${upd.currentVersion}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.teal,
                        )
                    }
                    is AppUpdateState.UpdateAvailable -> {
                        Text(
                            text = "Nueva versión v${upd.release.versionName} (${ByteFormatter.formatBytes(upd.release.apkSizeBytes)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.teal,
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = onDownloadUpdate,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(SoftRadius.Pill),
                        ) {
                            Text("Descargar APK v${upd.release.versionName}")
                        }
                    }
                    is AppUpdateState.Downloading -> {
                        Text(
                            text = "Descargando v${upd.release.versionName}: ${(upd.fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { upd.fraction },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    is AppUpdateState.ReadyToInstall -> {
                        Button(
                            onClick = onInstallUpdate,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(SoftRadius.Pill),
                        ) {
                            Text("Instalar actualización v${upd.release.versionName}")
                        }
                    }
                    is AppUpdateState.Error -> {
                        Text(
                            text = upd.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.coral,
                        )
                    }
                    AppUpdateState.Idle -> Unit
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCheckForUpdatesNow,
                    enabled = uiState.appUpdateState !is AppUpdateState.Checking &&
                        uiState.appUpdateState !is AppUpdateState.Downloading,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                ) {
                    Text("Buscar actualizaciones ahora")
                }
            }
        }

        // Links & Maintenance
        item {
            SoftCard(contentPadding = 6.dp) {
                SettingsNavRow(
                    icon = Icons.Rounded.PhotoCamera,
                    title = "Reglas de directorios y cámaras",
                    subtitle = "Personaliza Nikon, GoPro, Insta360 o crea tus propias reglas",
                    onClick = { onNavigate(AppDestination.CAMERA_RULES) },
                )
                HorizontalDivider(color = palette.border)
                SettingsNavRow(
                    icon = Icons.Rounded.History,
                    title = "Log de eventos y errores",
                    subtitle = "${uiState.logs.size} registros guardados",
                    onClick = { onNavigate(AppDestination.LOGS) },
                )
                HorizontalDivider(color = palette.border)
                SettingsNavRow(
                    icon = Icons.Rounded.DeleteOutline,
                    title = "Limpiar índice de archivos subidos",
                    subtitle = "Fuerza a re-comprobar todos los archivos contra Drive",
                    onClick = onClearUploadHistory,
                )
                HorizontalDivider(color = palette.border)
                SettingsNavRow(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = "Guía de usuario online",
                    subtitle = BuildConfig.USER_GUIDE_URL,
                    onClick = { uriHandler.openUri(BuildConfig.USER_GUIDE_URL) },
                )
                HorizontalDivider(color = palette.border)
                SettingsNavRow(
                    icon = Icons.Rounded.Info,
                    title = "Acerca de Ext2Drive y licencias",
                    subtitle = "Versión, paquete com.laralnet.ext2drive y librerías Open Source",
                    onClick = { onNavigate(AppDestination.ABOUT) },
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showFolderDialog) {
        DriveFolderPickerDialog(
            folders = uiState.driveFolders,
            breadcrumbs = uiState.driveFolderBreadcrumbs,
            currentBrowsePath = uiState.driveCurrentBrowsePath,
            selectedFolderId = uiState.settings.rootDriveFolderId,
            isLoading = uiState.isLoadingDriveFolders,
            isCreating = uiState.isCreatingDriveFolder,
            errorMessage = uiState.driveFolderError,
            needsReauth = uiState.driveFolderNeedsReauth,
            onDismiss = { showFolderDialog = false },
            onEnterFolder = onEnterDriveFolder,
            onNavigateUp = onNavigateDriveUp,
            onNavigateBreadcrumb = onNavigateDriveBreadcrumb,
            onSelectCurrentFolder = {
                onSelectCurrentDriveFolder { showFolderDialog = false }
            },
            onSelectSubfolder = { folder ->
                onSelectDriveFolder(folder) { showFolderDialog = false }
            },
            onCreateFolder = { name, selectAfterCreate ->
                onCreateDriveFolder(name, selectAfterCreate) {
                    if (selectAfterCreate) showFolderDialog = false
                }
            },
            onReauthorizeDrive = onConnectGoogleDrive,
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = palette.primary)
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textSecondary)
    }
}

@Composable
private fun DriveFolderPickerDialog(
    folders: List<DriveFolder>,
    breadcrumbs: List<DriveFolder>,
    currentBrowsePath: String,
    selectedFolderId: String,
    isLoading: Boolean,
    isCreating: Boolean,
    errorMessage: String?,
    needsReauth: Boolean,
    onDismiss: () -> Unit,
    onEnterFolder: (DriveFolder) -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateBreadcrumb: (Int) -> Unit,
    onSelectCurrentFolder: () -> Unit,
    onSelectSubfolder: (DriveFolder) -> Unit,
    onCreateFolder: (name: String, selectAfterCreate: Boolean) -> Unit,
    onReauthorizeDrive: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    var newFolderName by remember { mutableStateOf("") }
    val currentFolder = breadcrumbs.lastOrNull() ?: DriveFolder("root", "Mi unidad", null)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("Carpeta raíz en Google Drive") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Navigation bar + clickable breadcrumbs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (breadcrumbs.size > 1) {
                        IconButton(
                            onClick = onNavigateUp,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Subir carpeta",
                                tint = palette.primary,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        breadcrumbs.forEachIndexed { index, crumb ->
                            if (index > 0) {
                                Text(
                                    text = " / ",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = palette.textSecondary,
                                )
                            }
                            Text(
                                text = crumb.name,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (index == breadcrumbs.lastIndex) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (index == breadcrumbs.lastIndex) palette.primary else palette.textSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onNavigateBreadcrumb(index) }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            )
                        }
                    }
                }

                // Current folder selection card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(SoftRadius.Control))
                        .background(palette.primaryContainer)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = currentBrowsePath,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Carpeta actual",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onSelectCurrentFolder,
                        enabled = !isCreating,
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text("Usar esta", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (isLoading || isCreating) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.coral,
                    )
                    if (needsReauth) {
                        OutlinedButton(
                            onClick = onReauthorizeDrive,
                            shape = RoundedCornerShape(SoftRadius.Pill),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Autorizar Google Drive")
                        }
                    }
                }

                if (folders.isEmpty() && !isLoading && errorMessage.isNullOrBlank()) {
                    Text(
                        text = "No hay subcarpetas dentro de \"${currentFolder.name}\". Puedes usarla como destino o crear una nueva abajo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                    )
                }

                if (folders.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = 210.dp),
                    ) {
                        items(folders, key = { it.id }) { folder ->
                            val isSelected = folder.id == selectedFolderId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(SoftRadius.Control))
                                    .clickable(enabled = !isLoading && !isCreating) {
                                        onEnterFolder(folder)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = palette.teal,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = folder.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { onSelectSubfolder(folder) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.CheckCircleOutline,
                                        contentDescription = "Seleccionar carpeta",
                                        tint = if (isSelected) palette.primary else palette.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Abrir subcarpeta",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = palette.border)
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Nueva carpeta en ${currentFolder.name}") },
                    singleLine = true,
                    enabled = !isCreating,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val candidate = newFolderName.trim()
                            if (candidate.isNotEmpty()) {
                                onCreateFolder(candidate, false)
                                newFolderName = ""
                            }
                        },
                        enabled = newFolderName.isNotBlank() && !isCreating,
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Text("Crear aquí", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val candidate = newFolderName.trim()
                            if (candidate.isNotEmpty()) {
                                onCreateFolder(candidate, true)
                                newFolderName = ""
                            }
                        },
                        enabled = newFolderName.isNotBlank() && !isCreating,
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isCreating) "Creando..." else "Crear y usar", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        },
    )
}
