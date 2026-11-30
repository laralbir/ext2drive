package com.laralnet.ext2drive.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.FileCategory
import com.laralnet.ext2drive.domain.model.StorageFileItem
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.FileSyncBadge
import com.laralnet.ext2drive.ui.theme.EmptyStateIllustration
import com.laralnet.ext2drive.ui.theme.FolderScanProgressCard
import com.laralnet.ext2drive.ui.theme.JetBrainsMonoFamily
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.StatusPill

@Composable
fun ExplorerScreen(
    uiState: Ext2DriveUiState,
    isTablet: Boolean,
    onOpenFolder: (String) -> Unit,
    onNavigateUp: () -> Unit,
    onSearchChange: (String) -> Unit,
    onCategoryFilterChange: (FileCategory?) -> Unit,
    onToggleGridMode: () -> Unit,
    onToggleSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onBackupSelection: () -> Unit,
    onGoHome: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val device = uiState.activeDevice

    if (uiState.isScanningDevice) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            SoftCard {
                FolderScanProgressCard(
                    scanProgress = uiState.scanProgress,
                    fallbackLabel = device?.label ?: "almacenamiento externo",
                )
            }
        }
        return
    }

    if (device == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas),
            contentAlignment = Alignment.Center,
        ) {
            EmptyStateIllustration(
                icon = Icons.Rounded.SdCard,
                title = "No hay almacenamiento conectado",
                description = if (uiState.isDemoModeAllowed) {
                    "Conecta tu tarjeta SD o activa una tarjeta demo desde Inicio para explorar archivos."
                } else {
                    "Conecta tu tarjeta SD o unidad USB OTG desde Inicio para explorar archivos."
                },
                action = {
                    Button(
                        onClick = onGoHome,
                        shape = RoundedCornerShape(SoftRadius.Pill),
                    ) {
                        Text("Ir a Inicio")
                    }
                },
            )
        }
        return
    }

    val query = uiState.explorerSearchQuery.trim().lowercase()
    val filteredItems = uiState.scannedItems.filter { item ->
        val matchesLocation = if (query.isNotEmpty() || uiState.explorerCategoryFilter != null) {
            true
        } else {
            item.parentPath == uiState.explorerCurrentFolder
        }
        val matchesQuery = query.isEmpty() || item.name.lowercase().contains(query)
        val matchesCategory = uiState.explorerCategoryFilter == null ||
            (!item.isDirectory && item.category == uiState.explorerCategoryFilter)
        matchesLocation && matchesQuery && matchesCategory
    }.sortedWith(compareByDescending<StorageFileItem> { it.isDirectory }.thenBy { it.name })

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header + View switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (uiState.explorerCurrentFolder.isNotEmpty()) {
                        IconButton(onClick = onNavigateUp) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Subir carpeta",
                                tint = palette.textPrimary,
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Explorador",
                            style = MaterialTheme.typography.headlineMedium,
                            color = palette.textPrimary,
                        )
                        val crumb = if (uiState.explorerCurrentFolder.isEmpty()) {
                            device.label.uppercase()
                        } else {
                            "${device.label.uppercase()} > ${uiState.explorerCurrentFolder.replace("/", " > ")}"
                        }
                        Text(
                            text = crumb,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onToggleGridMode,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.surface)
                        .border(1.dp, palette.border, CircleShape),
                ) {
                    Icon(
                        imageVector = if (uiState.explorerGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                        contentDescription = "Cambiar vista",
                        tint = palette.primary,
                    )
                }
            }

            // Search Pill
            OutlinedTextField(
                value = uiState.explorerSearchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text("Buscar fotos, vídeos o carpetas...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.explorerSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(SoftRadius.Pill),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedBorderColor = palette.primary,
                    unfocusedBorderColor = palette.border,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )

            // Filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = uiState.explorerCategoryFilter == null,
                    onClick = { onCategoryFilterChange(null) },
                    label = { Text("Todo") },
                )
                FilterChip(
                    selected = uiState.explorerCategoryFilter == FileCategory.RAW_PHOTO,
                    onClick = { onCategoryFilterChange(FileCategory.RAW_PHOTO) },
                    label = { Text("RAW") },
                )
                FilterChip(
                    selected = uiState.explorerCategoryFilter == FileCategory.PHOTO,
                    onClick = { onCategoryFilterChange(FileCategory.PHOTO) },
                    label = { Text("Fotos") },
                )
                FilterChip(
                    selected = uiState.explorerCategoryFilter == FileCategory.VIDEO,
                    onClick = { onCategoryFilterChange(FileCategory.VIDEO) },
                    label = { Text("Vídeos") },
                )
            }

            val bottomPad = if (uiState.selectedRelativePaths.isNotEmpty()) 96.dp else 18.dp
            if (uiState.explorerGridMode) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(if (isTablet) 4 else 2),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomPad),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(filteredItems, key = { it.relativePath }) { item ->
                        ExplorerGridCard(
                            item = item,
                            isSelected = item.relativePath in uiState.selectedRelativePaths,
                            badge = uiState.fileSyncBadges[item.relativePath],
                            onClick = {
                                if (item.isDirectory) onOpenFolder(item.relativePath) else onToggleSelection(item.relativePath)
                            },
                            onToggleCheck = { onToggleSelection(item.relativePath) },
                        )
                    }
                }
            } else {
                SoftCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 20.dp),
                    contentPadding = 0.dp,
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomPad),
                    ) {
                        items(filteredItems, key = { it.relativePath }) { item ->
                            ExplorerListRow(
                                item = item,
                                isSelected = item.relativePath in uiState.selectedRelativePaths,
                                badge = uiState.fileSyncBadges[item.relativePath],
                                onClick = {
                                    if (item.isDirectory) onOpenFolder(item.relativePath) else onToggleSelection(item.relativePath)
                                },
                                onToggleCheck = { onToggleSelection(item.relativePath) },
                            )
                            HorizontalDivider(color = palette.border, thickness = 0.7.dp)
                        }
                    }
                }
            }
        }

        // Contextual multi-select action bar (Sleek-style floating pill)
        AnimatedVisibility(
            visible = uiState.selectedRelativePaths.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(SoftRadius.HeroCard),
                color = palette.primary,
                shadowElevation = 4.dp,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Rounded.Close, contentDescription = "Deseleccionar", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "${uiState.selectedRelativePaths.size} seleccionados",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = "${uiState.selectedFilesCount} archivos · ${ByteFormatter.formatBytes(uiState.selectedFilesBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }
                    Button(
                        onClick = onBackupSelection,
                        shape = RoundedCornerShape(SoftRadius.Pill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = palette.primary,
                        ),
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Subir selección")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExplorerListRow(
    item: StorageFileItem,
    isSelected: Boolean,
    badge: FileSyncBadge?,
    onClick: () -> Unit,
    onToggleCheck: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val (icon, tint, well) = itemVisuals(item)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) palette.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(SoftRadius.Control))
                .background(well),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = if (item.isDirectory) "Carpeta" else ByteFormatter.formatBytes(item.sizeBytes)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
            )
        }
        if (!item.isDirectory && badge != null) {
            SyncStatusChip(badge)
        }
        Checkbox(
            checked = isSelected,
            onCheckedChange = { onToggleCheck() },
        )
    }
}

@Composable
private fun ExplorerGridCard(
    item: StorageFileItem,
    isSelected: Boolean,
    badge: FileSyncBadge?,
    onClick: () -> Unit,
    onToggleCheck: () -> Unit,
) {
    val palette = LocalSoftPalette.current
    val (icon, tint, well) = itemVisuals(item)

    SoftCard(
        cornerRadius = SoftRadius.Tile,
        containerColor = if (isSelected) palette.primaryContainer else palette.surface,
        borderColor = if (isSelected) palette.primary else palette.border,
        contentPadding = 12.dp,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(SoftRadius.Control))
                .background(well),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center),
            )
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onToggleCheck() },
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (item.isDirectory) "Carpeta" else ByteFormatter.formatBytes(item.sizeBytes),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                color = palette.textSecondary,
            )
            if (!item.isDirectory && badge != null) {
                SyncStatusChip(badge)
            }
        }
    }
}

@Composable
private fun SyncStatusChip(badge: FileSyncBadge) {
    val palette = LocalSoftPalette.current
    when (badge) {
        FileSyncBadge.UPLOADED -> StatusPill("Subido", palette.tealContainer, palette.teal)
        FileSyncBadge.MODIFIED -> StatusPill("Modificado", palette.amberContainer, palette.amber)
        FileSyncBadge.NEW -> StatusPill("Nuevo", palette.surfaceWell, palette.textSecondary)
    }
}

@Composable
private fun itemVisuals(item: StorageFileItem) = LocalSoftPalette.current.let { palette ->
    when {
        item.isDirectory -> Triple(Icons.Rounded.Folder, palette.primary, palette.primaryContainer)
        item.category == FileCategory.RAW_PHOTO -> Triple(Icons.Rounded.CameraAlt, palette.amber, palette.amberContainer)
        item.category == FileCategory.PHOTO -> Triple(Icons.Rounded.Image, palette.primary, palette.primaryContainer)
        item.category == FileCategory.VIDEO -> Triple(Icons.Rounded.Videocam, palette.teal, palette.tealContainer)
        else -> Triple(Icons.Rounded.Description, palette.coral, palette.coralContainer)
    }
}
