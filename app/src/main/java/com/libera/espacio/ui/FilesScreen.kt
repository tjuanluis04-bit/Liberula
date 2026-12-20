package com.libera.espacio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.Category
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.StorageScanner
import com.libera.espacio.data.formatBytes

private fun categoryTotals(state: UiState, volumeId: String?): LongArray {
    val out = LongArray(Category.entries.size)
    for ((id, scan) in state.scans) {
        if (volumeId != null && volumeId != id) continue
        for (i in out.indices) out[i] += scan.categoryBytes[i]
    }
    return out
}

@Composable
fun FilesScreen(
    state: UiState,
    padding: PaddingValues,
    onFilter: (FilesFilter) -> Unit,
    onToggle: (FileItem) -> Unit,
    onSelectMany: (List<FileItem>) -> Unit,
    onClearSelection: () -> Unit,
    onDetail: (FileItem) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val filter = state.filter
    val list = remember(state.scans, filter, state.treeVersion) { queryFiles(state.scans, filter) }
    val maxSize = remember(list) { list.maxOfOrNull { it.size } ?: 0L }
    val totalBytes = remember(list) { list.sumOf { it.size } }
    val allSelected = list.isNotEmpty() && list.all { it.path in state.selection }
    val countText = "%,d".format(list.size)
    var sortMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding()),
        contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "title") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Archivos", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Orden: " + filter.sort.label.lowercase(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.Rounded.Sort, "Ordenar")
                    }
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        for (s in FileSort.entries) {
                            DropdownMenuItem(
                                text = { Text(s.label) },
                                onClick = {
                                    sortMenu = false
                                    onFilter(filter.copy(sort = s))
                                },
                                trailingIcon = {
                                    if (s == filter.sort) Icon(Icons.Rounded.Check, null)
                                },
                            )
                        }
                    }
                }
            }
        }

        item(key = "search") {
            Column {
                SearchField(
                    value = filter.query,
                    onChange = { onFilter(filter.copy(query = it)) },
                    placeholder = "Buscar por nombre o carpeta",
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        stickyHeader(key = "chips") { FilterBar(state, onFilter) }

        item(key = "summary") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    countText + " archivos · " + formatBytes(totalBytes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (list.isNotEmpty()) {
                    TextButton(
                        onClick = { if (allSelected) onClearSelection() else onSelectMany(list) }
                    ) {
                        Text(if (allSelected) "Quitar selección" else "Seleccionar todo")
                    }
                }
            }
        }

        if (list.isEmpty()) {
            item(key = "empty") {
                if (state.scanning && state.scans.isEmpty()) {
                    EmptyState(
                        Icons.Rounded.Description,
                        "Analizando…",
                        "Los archivos más pesados aparecerán aquí en cuanto termine el análisis.",
                    )
                } else {
                    EmptyState(
                        Icons.Rounded.Description,
                        "No hay archivos con estos filtros",
                        "Prueba con otro tipo o quita la búsqueda.",
                        actionLabel = "Quitar filtros",
                        onAction = { onFilter(FilesFilter(sort = filter.sort)) },
                    )
                }
            }
        }

        items(list, key = { it.path }) { f ->
            FileRow(
                item = f,
                maxSize = maxSize,
                selected = f.path in state.selection,
                onClick = {
                    if (state.selection.isNotEmpty()) onToggle(f) else onDetail(f)
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle(f)
                },
            )
        }

        if (list.isNotEmpty()) {
            item(key = "foot") {
                Text(
                    "Se muestran los " + StorageScanner.TOP_PER_CATEGORY + " archivos más pesados de cada tipo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun FilterBar(state: UiState, onFilter: (FilesFilter) -> Unit) {
    val f = state.filter
    val totals = remember(state.scans, f.volumeId, state.treeVersion) { categoryTotals(state, f.volumeId) }
    val visibleCategories = Category.entries.filter { totals[it.ordinal] > 0L }

    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                FilterChip(
                    selected = f.category == null,
                    onClick = { onFilter(f.copy(category = null)) },
                    label = { Text("Todo") },
                )
            }
            items(visibleCategories) { c ->
                FilterChip(
                    selected = f.category == c,
                    onClick = { onFilter(f.copy(category = if (f.category == c) null else c)) },
                    label = { Text(c.label + " · " + formatBytes(totals[c.ordinal])) },
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.volumes.size > 1) {
                items(state.volumes) { v ->
                    FilterChip(
                        selected = f.volumeId == v.id,
                        onClick = {
                            onFilter(f.copy(volumeId = if (f.volumeId == v.id) null else v.id))
                        },
                        label = { Text(v.shortLabel) },
                        leadingIcon = { Icon(volumeIcon(v), null, Modifier.size(18.dp)) },
                    )
                }
            }
            item {
                FilterChip(
                    selected = f.oldOnly,
                    onClick = { onFilter(f.copy(oldOnly = !f.oldOnly)) },
                    label = { Text("Sin modificar hace más de un año") },
                )
            }
        }
    }
}
