package com.laralnet.ext2drive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.data.storage.DemoCardProfile
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.AppUpdateState
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.CameraDetectionResult
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.ui.AppDestination
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.CameraBrandBadge
import com.laralnet.ext2drive.ui.theme.EmptyStateIllustration
import com.laralnet.ext2drive.ui.theme.FolderScanProgressCard
import com.laralnet.ext2drive.ui.theme.JetBrainsMonoFamily
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.OrbitalBackupSpinner
import com.laralnet.ext2drive.ui.theme.SegmentedStorageBar
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.StatusPill
import com.laralnet.ext2drive.ui.theme.StorageBarSegment

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: Ext2DriveUiState,
    isTablet: Boolean,
    onOpenSafPicker: () -> Unit,
    onSelectDemoProfile: (DemoCardProfile) -> Unit,
    onStartFullBackup: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
    onSimulateModifiedFile: () -> Unit,
    onSimulateDisconnect: () -> Unit,
    onReconnectDemo: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    var showSourceSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Ext2Drive",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Copias inteligentes de tus tarjetas SD a Google Drive",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(onClick = { onNavigate(AppDestination.SETTINGS) }) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Ajustes",
                            tint = palette.textPrimary,
                        )
                    }
                }
            }
        }

        // Live update available / downloading banner
        when (val upd = uiState.appUpdateState) {
            is AppUpdateState.UpdateAvailable,
            is AppUpdateState.Downloading,
            is AppUpdateState.ReadyToInstall -> {
                item {
                    SoftCard(
                        onClick = onOpenUpdateDialog,
                        containerColor = palette.tealContainer,
                        borderColor = palette.teal.copy(alpha = 0.45f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (upd) {
                                        is AppUpdateState.UpdateAvailable -> "Nueva versión disponible: v${upd.release.versionName}"
                                        is AppUpdateState.Downloading -> "Descargando actualización (${(upd.fraction * 100).toInt()}%)..."
                                        is AppUpdateState.ReadyToInstall -> "Actualización lista para instalar (v${upd.release.versionName})"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = "Pulsa para ver novedades e instalar desde GitHub",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                            Text(
                                text = "Actualizar →",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.teal,
                            )
                        }
                    }
                }
            }
            else -> Unit
        }

        // Live active backup banner
        val activeState = uiState.backupState
        if (activeState is BackupState.Uploading ||
            activeState is BackupState.AwaitingConflictResolution ||
            activeState is BackupState.AwaitingUnknownOrigin
        ) {
            item {
                SoftCard(
                    onClick = { onNavigate(AppDestination.BACKUP) },
                    containerColor = palette.primaryContainer,
                    borderColor = palette.primary.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        OrbitalBackupSpinner(size = 38.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (activeState) {
                                    is BackupState.Uploading -> "Respaldo en curso · ${activeState.progress.percentage}%"
                                    is BackupState.AwaitingConflictResolution -> "Decisión requerida (archivo modificado)"
                                    is BackupState.AwaitingUnknownOrigin -> "Elige carpeta para origen desconocido"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                            val detail = (activeState as? BackupState.Uploading)?.let {
                                val label = if (it.progress.activeUploadsCount > 1) {
                                    "${it.progress.activeUploadsCount} archivos en paralelo"
                                } else {
                                    it.progress.currentFileName ?: "..."
                                }
                                "$label · ${ByteFormatter.formatSpeed(it.progress.speedBytesPerSecond)}"
                            } ?: "Pulsa para ver y responder"
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "Ver →",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.primary,
                        )
                    }
                }
            }
        }

        if (isTablet) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ExternalStorageHeroCard(
                        uiState = uiState,
                        modifier = Modifier.weight(1.25f),
                        onChangeSource = {
                            if (uiState.isDemoModeAllowed) showSourceSheet = true else onOpenSafPicker()
                        },
                        onStartFullBackup = onStartFullBackup,
                        onOpenExplorer = { onNavigate(AppDestination.EXPLORER) },
                        onReconnectDemo = onReconnectDemo,
                    )
                    DriveDestinationCard(
                        uiState = uiState,
                        modifier = Modifier.weight(1f),
                        onOpenSettings = { onNavigate(AppDestination.SETTINGS) },
                        onSimulateModifiedFile = onSimulateModifiedFile,
                        onSimulateDisconnect = onSimulateDisconnect,
                    )
                }
            }
        } else {
            item {
                ExternalStorageHeroCard(
                    uiState = uiState,
                    onChangeSource = {
                        if (uiState.isDemoModeAllowed) showSourceSheet = true else onOpenSafPicker()
                    },
                    onStartFullBackup = onStartFullBackup,
                    onOpenExplorer = { onNavigate(AppDestination.EXPLORER) },
                    onReconnectDemo = onReconnectDemo,
                )
            }
            item {
                DriveDestinationCard(
                    uiState = uiState,
                    onOpenSettings = { onNavigate(AppDestination.SETTINGS) },
                    onSimulateModifiedFile = onSimulateModifiedFile,
                    onSimulateDisconnect = onSimulateDisconnect,
                )
            }
        }

        item {
            Text(
                text = "Acciones rápidas",
                style = MaterialTheme.typography.titleLarge,
                color = palette.textPrimary,
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuickActionTile(
                        title = "Backup completo",
                        subtitle = "Todo el contenido nuevo",
                        icon = Icons.Rounded.Backup,
                        tint = palette.primary,
                        wellColor = palette.primaryContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onStartFullBackup,
                    )
                    QuickActionTile(
                        title = "Elegir archivos",
                        subtitle = "Carpetas o ficheros",
                        icon = Icons.Rounded.FolderOpen,
                        tint = palette.teal,
                        wellColor = palette.tealContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppDestination.EXPLORER) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    QuickActionTile(
                        title = "Reglas cámaras",
                        subtitle = "${uiState.cameraRules.count { it.isEnabled }} firmas activas",
                        icon = Icons.Rounded.PhotoCamera,
                        tint = palette.amber,
                        wellColor = palette.amberContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppDestination.CAMERA_RULES) },
                    )
                    QuickActionTile(
                        title = "Logs y errores",
                        subtitle = "${uiState.logs.size} registros",
                        icon = Icons.Rounded.History,
                        tint = palette.coral,
                        wellColor = palette.coralContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppDestination.LOGS) },
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showSourceSheet && uiState.isDemoModeAllowed) {
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            containerColor = palette.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Conectar almacenamiento externo",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Selecciona una tarjeta SD o pendrive USB real mediante Android, o prueba al instante con una tarjeta simulada.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Button(
                    onClick = {
                        showSourceSheet = false
                        onOpenSafPicker()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                ) {
                    Icon(Icons.Rounded.Usb, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir selector USB / Tarjeta SD real")
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Tarjetas de cámara simuladas (Modo Demo)",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                DemoCardProfile.entries.forEach { profile ->
                    val selected = uiState.activeDemoProfile == profile
                    SoftCard(
                        cornerRadius = SoftRadius.Tile,
                        containerColor = if (selected) palette.primaryContainer else palette.surfaceWell,
                        borderColor = if (selected) palette.primary else palette.border,
                        contentPadding = 14.dp,
                        onClick = {
                            onSelectDemoProfile(profile)
                            showSourceSheet = false
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = profile.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.textPrimary,
                                )
                                Text(
                                    text = profile.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Activa",
                                    tint = palette.primary,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ExternalStorageHeroCard(
    uiState: Ext2DriveUiState,
    modifier: Modifier = Modifier,
    onChangeSource: () -> Unit,
    onStartFullBackup: () -> Unit,
    onOpenExplorer: () -> Unit,
    onReconnectDemo: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val device = uiState.activeDevice

    SoftCard(modifier = modifier) {
        if (uiState.isScanningDevice) {
            FolderScanProgressCard(
                scanProgress = uiState.scanProgress,
                fallbackLabel = device?.label ?: "almacenamiento externo",
            )
            return@SoftCard
        }

        if (device == null) {
            EmptyStateIllustration(
                icon = Icons.Rounded.SdCard,
                title = "Ninguna tarjeta conectada",
                description = if (uiState.isDemoModeAllowed) {
                    "Conecta un lector USB OTG o activa una tarjeta demo para comenzar."
                } else {
                    "Conecta un lector USB OTG con tu tarjeta SD para comenzar."
                },
                action = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onChangeSource,
                            shape = RoundedCornerShape(SoftRadius.Pill),
                        ) {
                            Text("Conectar unidad")
                        }
                        if (uiState.isDemoModeAllowed && uiState.settings.demoModeEnabled) {
                            OutlinedButton(
                                onClick = onReconnectDemo,
                                shape = RoundedCornerShape(SoftRadius.Pill),
                            ) {
                                Text("Reconectar demo")
                            }
                        }
                    }
                },
            )
            return@SoftCard
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Almacenamiento conectado",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = device.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            when (val cam = uiState.detectedCamera) {
                is CameraDetectionResult.Detected -> CameraBrandBadge(
                    originKey = cam.originKey,
                    displayLabel = cam.originKey.uppercase(),
                )
                CameraDetectionResult.Unknown -> CameraBrandBadge(
                    originKey = "unknown",
                    displayLabel = "SIN DEFINIR",
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        val filesOnly = uiState.scannedItems.filterNot { it.isDirectory }
        val rawBytes = filesOnly.filter { it.category == FileCategory.RAW_PHOTO }.sumOf { it.sizeBytes }
        val photoBytes = filesOnly.filter { it.category == FileCategory.PHOTO }.sumOf { it.sizeBytes }
        val videoBytes = filesOnly.filter { it.category == FileCategory.VIDEO }.sumOf { it.sizeBytes }
        val otherBytes = filesOnly.filter {
            it.category != FileCategory.RAW_PHOTO &&
                it.category != FileCategory.PHOTO &&
                it.category != FileCategory.VIDEO
        }.sumOf { it.sizeBytes }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = ByteFormatter.formatBytes(uiState.totalScannedFilesBytes),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.textPrimary,
            )
            Text(
                text = "en ${uiState.totalScannedFilesCount} archivos · de ${ByteFormatter.formatBytes(device.totalBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary,
                modifier = Modifier.padding(bottom = 3.dp),
            )
        }

        Spacer(Modifier.height(10.dp))
        val barScale = (uiState.totalScannedFilesBytes.coerceAtLeast(1L) * 1.4).toLong()
        SegmentedStorageBar(
            segments = listOf(
                StorageBarSegment("RAW", rawBytes, palette.amber),
                StorageBarSegment("Fotos", photoBytes, palette.primary),
                StorageBarSegment("Vídeo", videoBytes, palette.teal),
                StorageBarSegment("Otros", otherBytes, palette.coral),
            ),
            totalCapacityBytes = barScale,
        )

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LegendDot("RAW", rawBytes, palette.amber, Modifier.weight(1f))
            LegendDot("Fotos", photoBytes, palette.primary, Modifier.weight(1f))
            LegendDot("Vídeo", videoBytes, palette.teal, Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))
        val detectedSubtext = when (val cam = uiState.detectedCamera) {
            is CameraDetectionResult.Detected ->
                "Se guardará automáticamente en ${uiState.settings.rootDriveFolderName}/${cam.originKey} (${cam.matchedReason})"
            CameraDetectionResult.Unknown ->
                "Origen no reconocido: al iniciar se preguntará dónde guardarlo en Google Drive."
        }
        Text(
            text = detectedSubtext,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )

        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = onStartFullBackup,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(SoftRadius.Pill),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
            ) {
                Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Hacer Backup")
            }
            OutlinedButton(
                onClick = onChangeSource,
                shape = RoundedCornerShape(SoftRadius.Pill),
            ) {
                Text("Cambiar SD")
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "O explora carpetas para elegir archivos concretos →",
            style = MaterialTheme.typography.labelLarge,
            color = palette.primary,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenExplorer)
                .padding(vertical = 4.dp),
        )
    }
}

@Composable
private fun LegendDot(label: String, bytes: Long, color: Color, modifier: Modifier = Modifier) {
    val palette = LocalSoftPalette.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
            Text(
                text = ByteFormatter.formatBytes(bytes),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textPrimary,
            )
        }
    }
}

@Composable
private fun DriveDestinationCard(
    uiState: Ext2DriveUiState,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit,
    onSimulateModifiedFile: () -> Unit,
    onSimulateDisconnect: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val account = uiState.settings.driveAccount

    SoftCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(palette.tealContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = palette.teal,
                    )
                }
                Column {
                    Text(
                        text = account?.displayName ?: "Sin cuenta Google Drive",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = account?.email ?: "Pulsa Configurar para vincular",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Tune, contentDescription = "Configurar Drive", tint = palette.primary)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusPill(
                text = uiState.settings.rootDriveFolderName,
                containerColor = palette.surfaceWell,
                contentColor = palette.textPrimary,
                icon = Icons.Rounded.FolderOpen,
            )
            StatusPill(
                text = uiState.settings.networkPolicy.label,
                containerColor = palette.primaryContainer,
                contentColor = palette.primary,
                icon = Icons.Rounded.Wifi,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusPill(
                text = "Modo ${uiState.settings.backupMode.label}",
                containerColor = palette.surfaceWell,
                contentColor = palette.textSecondary,
            )
            StatusPill(
                text = if (uiState.settings.maxConcurrentUploads > 1) {
                    "${uiState.settings.maxConcurrentUploads} en paralelo"
                } else {
                    "1 a 1"
                },
                containerColor = palette.primaryContainer,
                contentColor = palette.primary,
            )
            StatusPill(
                text = uiState.networkSummary,
                containerColor = palette.tealContainer,
                contentColor = palette.teal,
            )
        }

        if (uiState.isDemoModeAllowed && uiState.settings.demoModeEnabled) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Herramientas de prueba rápida (Modo Demo):",
                style = MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onSimulateModifiedFile,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("Simular cambio", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onSimulateDisconnect,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text("Simular corte USB", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    wellColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    SoftCard(
        modifier = modifier,
        cornerRadius = SoftRadius.Tile,
        contentPadding = 16.dp,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(wellColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
