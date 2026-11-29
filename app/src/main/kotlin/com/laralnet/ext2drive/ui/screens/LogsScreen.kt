package com.laralnet.ext2drive.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.laralnet.ext2drive.domain.model.EventLogEntry
import com.laralnet.ext2drive.domain.model.LogLevel
import com.laralnet.ext2drive.ui.Ext2DriveUiState
import com.laralnet.ext2drive.ui.theme.EmptyStateIllustration
import com.laralnet.ext2drive.ui.theme.LocalSoftPalette
import com.laralnet.ext2drive.ui.theme.SoftCard
import com.laralnet.ext2drive.ui.theme.SoftRadius
import com.laralnet.ext2drive.ui.theme.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(
    uiState: Ext2DriveUiState,
    onBack: () -> Unit,
    onClearLogs: () -> Unit,
    exportText: () -> String,
    onNotify: (String) -> Unit,
) {
    val palette = LocalSoftPalette.current
    val clipboard = LocalClipboardManager.current
    var selectedLevel by remember { mutableStateOf<LogLevel?>(null) }
    var search by remember { mutableStateOf("") }

    val filtered = uiState.logs.filter { entry ->
        val matchesLevel = selectedLevel == null || entry.level == selectedLevel
        val q = search.trim().lowercase()
        val matchesQuery = q.isEmpty() ||
            entry.title.lowercase().contains(q) ||
            entry.message.lowercase().contains(q) ||
            entry.category.lowercase().contains(q)
        matchesLevel && matchesQuery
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
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                }
                Column {
                    Text(
                        text = "Registro de eventos",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = "Historial transparente de copias y errores",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary,
                    )
                }
            }
            Row {
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(exportText()))
                        onNotify("Log copiado al portapapeles.")
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar log", tint = palette.primary)
                }
                IconButton(onClick = onClearLogs) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Limpiar", tint = palette.coral)
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar evento o error...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = selectedLevel == null,
                onClick = { selectedLevel = null },
                label = { Text("Todos (${uiState.logs.size})") },
            )
            FilterChip(
                selected = selectedLevel == LogLevel.ERROR,
                onClick = { selectedLevel = LogLevel.ERROR },
                label = { Text("Errores (${uiState.logs.count { it.level == LogLevel.ERROR }})") },
            )
            FilterChip(
                selected = selectedLevel == LogLevel.WARNING,
                onClick = { selectedLevel = LogLevel.WARNING },
                label = { Text("Avisos (${uiState.logs.count { it.level == LogLevel.WARNING }})") },
            )
            FilterChip(
                selected = selectedLevel == LogLevel.INFO,
                onClick = { selectedLevel = LogLevel.INFO },
                label = { Text("Info (${uiState.logs.count { it.level == LogLevel.INFO }})") },
            )
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyStateIllustration(
                    icon = Icons.Rounded.History,
                    title = "Sin eventos registrados",
                    description = "Cuando conectes una tarjeta o hagas un backup verás aquí cada paso.",
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.id }) { entry ->
                    LogEntryCard(entry)
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: EventLogEntry) {
    val palette = LocalSoftPalette.current
    var expanded by remember { mutableStateOf(false) }

    val (accent, container, label) = when (entry.level) {
        LogLevel.INFO -> Triple(palette.teal, palette.tealContainer, "INFO")
        LogLevel.WARNING -> Triple(palette.amber, palette.amberContainer, "AVISO")
        LogLevel.ERROR -> Triple(palette.coral, palette.coralContainer, "ERROR")
    }
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    SoftCard(
        cornerRadius = SoftRadius.Tile,
        contentPadding = 14.dp,
        onClick = { if (!entry.technicalDetail.isNullOrBlank()) expanded = !expanded },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(SoftRadius.Pill))
                    .background(accent),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(text = "$label · ${entry.category}", containerColor = container, contentColor = accent)
                    Text(
                        text = formatter.format(Date(entry.timestampMillis)),
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                )
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                AnimatedVisibility(visible = expanded && !entry.technicalDetail.isNullOrBlank()) {
                    Column {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Detalle técnico: ${entry.technicalDetail}",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surfaceWell)
                                .padding(8.dp),
                        )
                    }
                }
            }
        }
    }
}
