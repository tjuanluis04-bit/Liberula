package com.libera.espacio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.Category
import com.libera.espacio.data.DuplicateGroup
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.formatBytes
import com.libera.espacio.data.relativeAge

@Composable
fun DuplicatesScreen(
    state: UiState,
    padding: PaddingValues,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onAutoSelect: () -> Unit,
    onToggle: (FileItem) -> Unit,
    onDetail: (FileItem) -> Unit,
) {
    val dup = state.dup
    val wasted = remember(dup.groups) { dup.groups.sumOf { it.wasted } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding())
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Volver") }
            Text("Archivos duplicados", style = MaterialTheme.typography.titleLarge)
        }

        if (dup.running) {
            DupRunning(dup.progress, onCancel, Modifier.weight(1f))
        } else if (!dup.done) {
            DupIdle(state.scanned && !state.scanning, onStart, Modifier.weight(1f))
        } else if (dup.groups.isEmpty()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    Icons.Rounded.CheckCircle,
                    "No encontré duplicados",
                    "Comparé los archivos de 1 MB o más y no hay copias idénticas.",
                    actionLabel = "Buscar de nuevo",
                    onAction = onStart,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 24.dp),
            ) {
                item(key = "summary") {
                    DupSummary(dup.groups.size, wasted, onAutoSelect)
                }
                items(dup.groups, key = { it.files[0].path }) { g ->
                    GroupCard(g, state.selection, onToggle, onDetail)
                }
            }
        }
    }
}

@Composable
private fun DupIdle(enabled: Boolean, onStart: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            Icons.Rounded.ContentCopy,
            null,
            Modifier.size(56.dp),
            tint = Palette.of(Category.IMAGES),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Encuentra copias idénticas",
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Compara el contenido de tus archivos de 1 MB o más, en la memoria y en la tarjeta SD. Con muchos videos puede tardar unos minutos.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onStart, enabled = enabled) { Text("Buscar duplicados") }
        if (!enabled) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Espera a que termine el análisis.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DupRunning(progress: Float, onCancel: () -> Unit, modifier: Modifier) {
    val cs = MaterialTheme.colorScheme
    val percent = (progress * 100f).toInt()
    Column(
        modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Comparando archivos…", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            percent.toString() + " %",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onCancel) { Text("Cancelar") }
    }
}

@Composable
private fun DupSummary(groupCount: Int, wasted: Long, onAutoSelect: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(
            groupCount.toString() + " grupos de archivos repetidos",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "Puedes recuperar hasta " + formatBytes(wasted) + " borrando las copias.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onClick = onAutoSelect) { Text("Marcar las copias") }
        Spacer(Modifier.height(4.dp))
        Text(
            "Se deja sin marcar el archivo más antiguo de cada grupo.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun GroupCard(
    group: DuplicateGroup,
    selection: Map<String, FileItem>,
    onToggle: (FileItem) -> Unit,
    onDetail: (FileItem) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Box(Modifier.padding(vertical = 6.dp)) {
        SoftCard {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    group.files.size.toString() + " copias de " + formatBytes(group.size),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "Libera " + formatBytes(group.wasted),
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.primary,
                )
            }
            group.files.forEachIndexed { index, f ->
                DupFileRow(
                    f = f,
                    oldest = index == 0,
                    checked = f.path in selection,
                    onToggle = { onToggle(f) },
                    onDetail = { onDetail(f) },
                )
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DupFileRow(
    f: FileItem,
    oldest: Boolean,
    checked: Boolean,
    onToggle: () -> Unit,
    onDetail: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onDetail)
            .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        FileThumb(f, selected = false, size = 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    f.name,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (oldest) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Más antiguo",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSecondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(cs.secondaryContainer)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Text(
                f.shortParent + " · " + relativeAge(f.modified),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
