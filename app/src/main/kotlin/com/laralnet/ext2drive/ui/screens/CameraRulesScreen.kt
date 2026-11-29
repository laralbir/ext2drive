package com.laralnet.ext2drive.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.domain.model.CameraRule
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.CameraBrandBadge
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius

@Composable
fun CameraRulesScreen(
    uiState: Ext2DriveUiState,
    onBack: () -> Unit,
    onToggleEnabled: (CameraRule) -> Unit,
    onSaveRule: (CameraRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onResetDefaults: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    var editingRule by remember { mutableStateOf<CameraRule?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
                Column {
                    Text(
                        text = "Directorios y cámaras",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Personaliza cómo se detectan y guardan tus tarjetas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
            IconButton(onClick = onResetDefaults) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Restaurar por defecto", tint = palette.textSecondary)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(SoftRadius.Pill),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Añadir regla o carpeta personalizada")
                }
            }

            items(uiState.cameraRules, key = { it.id }) { rule ->
                SoftCard(cornerRadius = SoftRadius.Tile) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            CameraBrandBadge(originKey = rule.targetFolder, displayLabel = rule.targetFolder)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = rule.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary,
                            )
                        }
                        Switch(
                            checked = rule.isEnabled,
                            onCheckedChange = { onToggleEnabled(rule) },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Carpetas: ${rule.folderPatterns.ifEmpty { listOf("—") }.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    Text(
                        text = "Extensiones: ${rule.fileExtensions.ifEmpty { listOf("—") }.joinToString(", ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { editingRule = rule },
                            shape = RoundedCornerShape(SoftRadius.Pill),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                            Text("Editar")
                        }
                        if (rule.isCustom) {
                            OutlinedButton(
                                onClick = { onDeleteRule(rule.id) },
                                shape = RoundedCornerShape(SoftRadius.Pill),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, tint = palette.coral)
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar", color = palette.coral)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingRule != null) {
        CameraRuleEditorDialog(
            initial = editingRule,
            onDismiss = {
                showCreateDialog = false
                editingRule = null
            },
            onSave = { rule ->
                onSaveRule(rule)
                showCreateDialog = false
                editingRule = null
            },
        )
    }
}

@Composable
private fun CameraRuleEditorDialog(
    initial: CameraRule?,
    onDismiss: () -> Unit,
    onSave: (CameraRule) -> Unit,
) {
    val palette = LocalSoftPalette.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var targetFolder by remember { mutableStateOf(initial?.targetFolder ?: "") }
    var folders by remember { mutableStateOf(initial?.folderPatterns?.joinToString(", ") ?: "") }
    var extensions by remember { mutableStateOf(initial?.fileExtensions?.joinToString(", ") ?: "") }
    var prefixes by remember { mutableStateOf(initial?.filenamePrefixes?.joinToString(", ") ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text(if (initial == null) "Nueva regla de cámara" else "Editar regla") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre (ej. Sony A7 IV)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = targetFolder,
                    onValueChange = { targetFolder = it },
                    label = { Text("Carpeta en Drive (ej. sony)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = folders,
                    onValueChange = { folders = it },
                    label = { Text("Carpetas clave (separadas por coma)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = extensions,
                    onValueChange = { extensions = it },
                    label = { Text("Extensiones (ej. .arw, .mp4)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = prefixes,
                    onValueChange = { prefixes = it },
                    label = { Text("Prefijos de archivo (ej. DSC0)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val split = { raw: String ->
                        raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                    }
                    onSave(
                        CameraRule(
                            id = initial?.id ?: "custom_${System.currentTimeMillis()}",
                            name = name.trim(),
                            targetFolder = targetFolder.trim(),
                            folderPatterns = split(folders),
                            fileExtensions = split(extensions),
                            filenamePrefixes = split(prefixes),
                            priority = initial?.priority ?: 15,
                            isCustom = initial?.isCustom ?: true,
                            isEnabled = initial?.isEnabled ?: true,
                        ),
                    )
                },
                enabled = name.isNotBlank() && targetFolder.isNotBlank(),
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        },
    )
}
