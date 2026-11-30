package com.laralnet.ext2drive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.BackupProgress
import com.laralnet.ext2drive.domain.model.BackupState
import com.laralnet.ext2drive.domain.model.ConflictAction
import com.laralnet.ext2drive.domain.model.ConflictItem
import com.laralnet.ext2drive.domain.model.ConflictResolution
import com.laralnet.ext2drive.domain.model.ConflictSessionPolicy
import com.laralnet.ext2drive.domain.model.FileQueueStatus
import com.laralnet.ext2drive.domain.model.FileTransferProgress
import com.laralnet.ext2drive.ui.AppDestination
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.CameraBrandBadge
import com.laralnet.ext2drive.ui.theme.EmptyStateIllustration
import com.laralnet.ext2drive.ui.theme.FolderScanProgressCard
import com.laralnet.ext2drive.ui.theme.JetBrainsMonoFamily
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.OrbitalBackupSpinner
import com.laralnet.ext2drive.ui.theme.RadialProgressRing
import com.laralnet.ext2drive.ui.theme.SdToCloudLoader
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.StatusPill

@Composable
fun BackupScreen(
    uiState: Ext2DriveUiState,
    isTablet: Boolean,
    onStartFullBackup: () -> Unit,
    onAbortBackup: () -> Unit,
    onSubmitUnknownOrigin: (folderName: String, saveAsRule: Boolean) -> Unit,
    onSubmitConflict: (ConflictResolution) -> Unit,
    onResetToIdle: () -> Unit,
    onNavigate: (AppDestination) -> Unit,
) {
    val palette = LocalSoftPalette.current
    val backupState = uiState.backupState
    var showAbortConfirmDialog by remember { mutableStateOf(false) }

    LaunchedEffect(backupState) {
        if (backupState !is BackupState.Scanning && backupState !is BackupState.Uploading) {
            showAbortConfirmDialog = false
        }
    }

    val progress = when (backupState) {
        is BackupState.Uploading -> backupState.progress
        is BackupState.AwaitingConflictResolution -> backupState.progress
        is BackupState.Completed -> backupState.progress
        is BackupState.Aborted -> backupState.progress
        is BackupState.Failed -> backupState.progress
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Pinned top header (never scrolls)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Estado del Backup",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Transferencias en segundo plano hacia Google Drive",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
            progress?.currentOriginFolder?.let { origin ->
                Spacer(Modifier.width(8.dp))
                CameraBrandBadge(originKey = origin, displayLabel = origin.uppercase())
            }
        }

        if (progress != null && progress.totalFiles > 0) {
            // Optional pinned terminal status banner above telemetry
            when (backupState) {
                is BackupState.Failed -> BackupFailedCard(
                    state = backupState,
                    onRetry = onStartFullBackup,
                    onOpenLogs = { onNavigate(AppDestination.LOGS) },
                    onDismiss = onResetToIdle,
                )
                is BackupState.Completed -> BackupCompletedCard(
                    state = backupState,
                    onDone = onResetToIdle,
                    onRecheck = onStartFullBackup,
                )
                is BackupState.Aborted -> BackupAbortedCard(onResetToIdle = onResetToIdle)
                else -> Unit
            }

            if (isTablet) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    TelemetryOverviewCard(
                        progress = progress,
                        isUploading = backupState is BackupState.Uploading,
                        onAbortBackup = { showAbortConfirmDialog = true },
                        modifier = Modifier.weight(0.95f),
                    )
                    QueueCard(
                        queue = progress.queue,
                        completedCount = progress.completedFiles,
                        filesToUpload = progress.filesToUpload,
                        skippedCount = progress.skippedFiles,
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                // Telemetry card is pinned; ONLY QueueCard scrolls below it
                TelemetryOverviewCard(
                    progress = progress,
                    isUploading = backupState is BackupState.Uploading,
                    onAbortBackup = { showAbortConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                QueueCard(
                    queue = progress.queue,
                    completedCount = progress.completedFiles,
                    filesToUpload = progress.filesToUpload,
                    skippedCount = progress.skippedFiles,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when (backupState) {
                    BackupState.Idle -> {
                        SoftCard {
                            EmptyStateIllustration(
                                icon = Icons.Rounded.Backup,
                                title = "Listo para respaldar",
                                description = "Inicia una copia completa de tu tarjeta conectada o elige archivos concretos en el Explorador.",
                                action = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = onStartFullBackup,
                                            shape = RoundedCornerShape(SoftRadius.Pill),
                                        ) {
                                            Text("Iniciar Backup")
                                        }
                                        OutlinedButton(
                                            onClick = { onNavigate(AppDestination.EXPLORER) },
                                            shape = RoundedCornerShape(SoftRadius.Pill),
                                        ) {
                                            Text("Explorar")
                                        }
                                    }
                                },
                            )
                        }
                    }

                    is BackupState.Scanning -> {
                        SoftCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                FolderScanProgressCard(
                                    scanProgress = backupState.scanProgress,
                                    fallbackLabel = backupState.deviceLabel,
                                )
                                Text(
                                    text = "Detectando cámara y comprobando qué archivos ya existen en Google Drive...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textSecondary,
                                )
                                SdToCloudLoader()
                                OutlinedButton(
                                    onClick = { showAbortConfirmDialog = true },
                                    shape = RoundedCornerShape(SoftRadius.Pill),
                                ) {
                                    Text("Cancelar")
                                }
                            }
                        }
                    }

                    is BackupState.Failed -> BackupFailedCard(
                        state = backupState,
                        onRetry = onStartFullBackup,
                        onOpenLogs = { onNavigate(AppDestination.LOGS) },
                        onDismiss = onResetToIdle,
                    )

                    is BackupState.Completed -> BackupCompletedCard(
                        state = backupState,
                        onDone = onResetToIdle,
                        onRecheck = onStartFullBackup,
                    )

                    is BackupState.Aborted -> BackupAbortedCard(onResetToIdle = onResetToIdle)

                    else -> Unit
                }
            }
        }
    }

    if (backupState is BackupState.AwaitingUnknownOrigin) {
        UnknownOriginDialog(
            deviceLabel = backupState.deviceLabel,
            samplePaths = backupState.samplePaths,
            onConfirm = onSubmitUnknownOrigin,
            onAbort = onAbortBackup,
        )
    }

    if (backupState is BackupState.AwaitingConflictResolution) {
        FileZillaConflictDialog(
            conflict = backupState.conflict,
            onResolve = onSubmitConflict,
            onAbort = onAbortBackup,
        )
    }

    if (showAbortConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showAbortConfirmDialog = false },
            containerColor = palette.surface,
            icon = { Icon(Icons.Rounded.StopCircle, contentDescription = null, tint = palette.coral) },
            title = { Text("¿Abortar el backup en curso?") },
            text = {
                Text(
                    text = "Se detendrán al instante las transferencias activas. Los archivos ya completados permanecerán a salvo en Google Drive.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAbortConfirmDialog = false
                        onAbortBackup()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.coral,
                        contentColor = Color.White,
                    ),
                ) {
                    Text("Sí, abortar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAbortConfirmDialog = false }) {
                    Text("Seguir subiendo")
                }
            },
        )
    }
}

@Composable
private fun BackupFailedCard(
    state: BackupState.Failed,
    onRetry: () -> Unit,
    onOpenLogs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    SoftCard(
        containerColor = palette.coralContainer,
        borderColor = palette.coral.copy(alpha = 0.4f),
        contentPadding = 14.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = palette.coral,
                modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.error.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${state.error.userMessage} ${state.error.suggestedAction}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRetry,
                shape = RoundedCornerShape(SoftRadius.Pill),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("Reintentar")
            }
            OutlinedButton(
                onClick = onOpenLogs,
                shape = RoundedCornerShape(SoftRadius.Pill),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("Ver log")
            }
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    }
}

@Composable
private fun BackupCompletedCard(
    state: BackupState.Completed,
    onDone: () -> Unit,
    onRecheck: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    SoftCard(
        containerColor = palette.tealContainer,
        borderColor = palette.teal.copy(alpha = 0.45f),
        contentPadding = 14.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = palette.teal,
                modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "¡Backup completado en ${state.originFolder}!",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "${state.progress.completedFiles} subidos · ${state.progress.skippedFiles} omitidos · ${ByteFormatter.formatBytes(state.progress.uploadedBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onDone,
                shape = RoundedCornerShape(SoftRadius.Pill),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text("Listo")
            }
            OutlinedButton(
                onClick = onRecheck,
                shape = RoundedCornerShape(SoftRadius.Pill),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("Comprobar de nuevo")
            }
        }
    }
}

@Composable
private fun BackupAbortedCard(onResetToIdle: () -> Unit) {
    val palette = LocalSoftPalette.current
    SoftCard(
        containerColor = palette.amberContainer,
        borderColor = palette.amber.copy(alpha = 0.4f),
        contentPadding = 14.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.amber)
            Column(modifier = Modifier.weight(1f)) {
                Text("Backup abortado por el usuario", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Los archivos ya completados siguen a salvo en Drive.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary,
                )
            }
            OutlinedButton(
                onClick = onResetToIdle,
                shape = RoundedCornerShape(SoftRadius.Pill),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text("Volver")
            }
        }
    }
}

@Composable
private fun TelemetryOverviewCard(
    progress: BackupProgress,
    isUploading: Boolean,
    onAbortBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    SoftCard(modifier = modifier, contentPadding = 14.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RadialProgressRing(
                progress = progress.fraction,
                percentageText = "${progress.percentage}%",
                subtitle = "${progress.completedFiles}/${progress.filesToUpload}",
                ringSize = 104.dp,
                strokeWidth = 9.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TelemetryBox(
                    label = "TRANSFERIDO",
                    value = "${ByteFormatter.formatBytes(progress.uploadedBytes)} / ${ByteFormatter.formatBytes(progress.totalBytes)}",
                    modifier = Modifier.fillMaxWidth(),
                    compact = true,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TelemetryBox(
                        label = "VELOCIDAD",
                        value = ByteFormatter.formatSpeed(progress.speedBytesPerSecond),
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                    TelemetryBox(
                        label = "TIEMPO REST.",
                        value = ByteFormatter.formatDuration(progress.estimatedRemainingSeconds),
                        modifier = Modifier.weight(1f),
                        compact = true,
                    )
                }
            }
        }

        if (isUploading) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (progress.maxConcurrentUploads > 1) {
                    StatusPill(
                        text = "${progress.activeUploadsCount.coerceAtLeast(1)}/${progress.maxConcurrentUploads} en paralelo",
                        containerColor = palette.primaryContainer,
                        contentColor = palette.primary,
                    )
                }
                Button(
                    onClick = onAbortBackup,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.coral,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.StopCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (progress.maxConcurrentUploads > 1) "Abortar" else "Abortar Backup",
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val palette = LocalSoftPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(SoftRadius.Control))
            .background(palette.surfaceWell)
            .padding(horizontal = if (compact) 10.dp else 10.dp, vertical = if (compact) 7.dp else 10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFamily,
                fontFeatureSettings = "tnum",
            ),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun QueueCard(
    queue: List<FileTransferProgress>,
    completedCount: Int,
    filesToUpload: Int,
    skippedCount: Int,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    val sortedQueue = queue.sortedBy { item ->
        when (item.status) {
            FileQueueStatus.UPLOADING -> 0
            FileQueueStatus.FAILED -> 1
            FileQueueStatus.PENDING -> 2
            FileQueueStatus.COMPLETED -> 3
            FileQueueStatus.SKIPPED -> 4
        }
    }

    SoftCard(modifier = modifier, contentPadding = 0.dp) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Cola de archivos (${queue.size})",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
            )
            Text(
                text = buildString {
                    append("$completedCount/$filesToUpload a subir")
                    if (skippedCount > 0) append(" · $skippedCount omit.")
                },
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.textSecondary,
            )
        }
        HorizontalDivider(color = palette.border)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp),
        ) {
            itemsIndexed(
                items = sortedQueue,
                key = { _, item -> item.relativePath },
            ) { idx, item ->
                QueueRow(item)
                if (idx < sortedQueue.lastIndex) {
                    HorizontalDivider(color = palette.border, thickness = 0.7.dp)
                }
            }
        }
    }
}

@Composable
private fun QueueRow(item: FileTransferProgress) {
    val palette = LocalSoftPalette.current
    val (pillBg, pillFg, statusText) = when (item.status) {
        FileQueueStatus.COMPLETED -> Triple(palette.tealContainer, palette.teal, "SUBIDO")
        FileQueueStatus.UPLOADING -> Triple(palette.primaryContainer, palette.primary, "${(item.fraction * 100).toInt()}%")
        FileQueueStatus.SKIPPED -> Triple(palette.surfaceWell, palette.textSecondary, "OMITIDO")
        FileQueueStatus.FAILED -> Triple(palette.coralContainer, palette.coral, "ERROR")
        FileQueueStatus.PENDING -> Triple(palette.surfaceWell, palette.textSecondary, "PENDIENTE")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${ByteFormatter.formatBytes(item.totalBytes)}${item.note?.let { " · $it" } ?: ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(text = statusText, containerColor = pillBg, contentColor = pillFg)
        }

        if (item.status == FileQueueStatus.UPLOADING || item.status == FileQueueStatus.COMPLETED) {
            LinearProgressIndicator(
                progress = { item.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(SoftRadius.Pill)),
                color = if (item.status == FileQueueStatus.COMPLETED) palette.teal else palette.primary,
                trackColor = palette.surfaceWell,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun UnknownOriginDialog(
    deviceLabel: String,
    samplePaths: List<String>,
    onConfirm: (folderName: String, saveAsRule: Boolean) -> Unit,
    onAbort: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    var folderName by remember { mutableStateOf("varios") }
    var saveAsRule by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = {},
        containerColor = palette.surface,
        icon = { Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = palette.primary) },
        title = { Text("¿De qué cámara o dispositivo es?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "No pudimos identificar automáticamente la marca de \"$deviceLabel\". Indica en qué subcarpeta de Google Drive quieres guardar este backup:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Subcarpeta destino (ej. sony, dji, viajes)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (samplePaths.isNotEmpty()) {
                    Text(
                        text = "Archivos vistos: ${samplePaths.take(3).joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = saveAsRule, onCheckedChange = { saveAsRule = it })
                    Text(
                        text = "Guardar como regla personalizada",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(folderName, saveAsRule) },
                enabled = folderName.isNotBlank(),
            ) {
                Text("Continuar backup")
            }
        },
        dismissButton = {
            TextButton(onClick = onAbort) {
                Text("Abortar")
            }
        },
    )
}

@Composable
private fun FileZillaConflictDialog(
    conflict: ConflictItem,
    onResolve: (ConflictResolution) -> Unit,
    onAbort: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    var selectedAction by remember { mutableStateOf(ConflictAction.OVERWRITE) }
    var selectedPolicy by remember { mutableStateOf(ConflictSessionPolicy.ASK) }

    val policyOptions = listOf(
        ConflictSessionPolicy.ASK to "Solo para este archivo",
        ConflictSessionPolicy.OVERWRITE_ALL to "Sobreescribir siempre durante este backup",
        ConflictSessionPolicy.OVERWRITE_IF_NEWER to "Sobreescribir si el archivo local es más reciente",
        ConflictSessionPolicy.OVERWRITE_IF_SIZE_DIFFERS to "Sobreescribir si cambia el tamaño",
        ConflictSessionPolicy.SKIP_ALL to "Omitir siempre durante este backup",
        ConflictSessionPolicy.RENAME_ALL to "Renombrar siempre durante este backup",
    )

    AlertDialog(
        onDismissRequest = {},
        containerColor = palette.surface,
        icon = { Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = palette.amber) },
        title = { Text("El archivo destino ya existe") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${conflict.localFile.name} ha cambiado (${conflict.reason}).",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                val remoteSize = conflict.existingRemote?.sizeBytes ?: conflict.localRecord?.fileSizeBytes ?: 0L
                Text(
                    text = "Tarjeta: ${ByteFormatter.formatBytes(conflict.localFile.sizeBytes)} · Drive: ${ByteFormatter.formatBytes(remoteSize)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary,
                )

                Text(
                    text = "Acción:",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        ConflictAction.OVERWRITE to "Sobreescribir",
                        ConflictAction.SKIP to "Omitir",
                        ConflictAction.RENAME to "Renombrar",
                    ).forEach { (action, label) ->
                        val active = selectedAction == action
                        OutlinedButton(
                            onClick = { selectedAction = action },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(SoftRadius.Control),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (active) palette.primaryContainer else Color.Transparent,
                            ),
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                }

                Text(
                    text = "Aplicar regla (estilo FileZilla):",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary,
                )
                policyOptions.forEach { (policy, label) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedPolicy == policy,
                            onClick = {
                                selectedPolicy = policy
                                when (policy) {
                                    ConflictSessionPolicy.OVERWRITE_ALL,
                                    ConflictSessionPolicy.OVERWRITE_IF_NEWER,
                                    ConflictSessionPolicy.OVERWRITE_IF_SIZE_DIFFERS -> selectedAction = ConflictAction.OVERWRITE
                                    ConflictSessionPolicy.SKIP_ALL -> selectedAction = ConflictAction.SKIP
                                    ConflictSessionPolicy.RENAME_ALL -> selectedAction = ConflictAction.RENAME
                                    ConflictSessionPolicy.ASK -> Unit
                                }
                            },
                        )
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onResolve(ConflictResolution(selectedAction, selectedPolicy)) }) {
                Text("Aceptar")
            }
        },
        dismissButton = {
            TextButton(onClick = onAbort) {
                Text("Abortar")
            }
        },
    )
}
