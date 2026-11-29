package com.laralnet.ext2drive.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.BuildConfig
import com.laralnet.ext2drive.domain.model.AppUpdateState
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.StatusPill

@Composable
fun AboutScreen(
    uiState: Ext2DriveUiState,
    onBack: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val uriHandler = LocalUriHandler.current
    var query by remember { mutableStateOf("") }

    val filteredLibs = uiState.libraries.filter { lib ->
        val q = query.trim().lowercase()
        q.isEmpty() ||
            lib.name.lowercase().contains(q) ||
            lib.groupArtifact.lowercase().contains(q) ||
            lib.license.lowercase().contains(q)
    }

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
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Column {
                Text(
                    text = "Acerca de Ext2Drive",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = "Versión, licencia y librerías Open Source",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SoftCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(palette.primary, palette.teal))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudDone,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Column {
                            Text("Ext2Drive", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Versión ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.textSecondary,
                            )
                            Text(
                                text = "Paquete: ${BuildConfig.APPLICATION_ID}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primary,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = BuildConfig.LICENSE_NAME,
                            containerColor = palette.tealContainer,
                            contentColor = palette.teal,
                        )
                        StatusPill(
                            text = uiState.appEnvironment.label,
                            containerColor = palette.primaryContainer,
                            contentColor = palette.primary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Repositorio oficial: ${BuildConfig.GITHUB_REPO}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { uriHandler.openUri(BuildConfig.USER_GUIDE_URL) },
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Abrir guía de usuario online")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (uiState.appUpdateState is AppUpdateState.UpdateAvailable ||
                                uiState.appUpdateState is AppUpdateState.Downloading ||
                                uiState.appUpdateState is AppUpdateState.ReadyToInstall
                            ) {
                                onOpenUpdateDialog()
                            } else {
                                onCheckForUpdates()
                            }
                        },
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (uiState.appUpdateState) {
                                AppUpdateState.Checking -> "Buscando actualizaciones..."
                                is AppUpdateState.UpdateAvailable -> "Actualizar a v${uiState.appUpdateState.release.versionName}"
                                is AppUpdateState.ReadyToInstall -> "Instalar actualización"
                                else -> "Buscar actualizaciones en GitHub"
                            },
                        )
                    }
                }
            }

            item {
                Text(
                    text = "Librerías de terceros (${filteredLibs.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary,
                )
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filtrar librería o licencia...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(SoftRadius.Pill),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.surface,
                        unfocusedContainerColor = palette.surface,
                        focusedBorderColor = palette.primary,
                        unfocusedBorderColor = palette.border,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            items(filteredLibs, key = { it.name }) { lib ->
                SoftCard(cornerRadius = SoftRadius.Tile, contentPadding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = lib.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        StatusPill(
                            text = lib.license,
                            containerColor = palette.surfaceWell,
                            contentColor = palette.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${lib.groupArtifact} · v${lib.version}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.primary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = lib.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
