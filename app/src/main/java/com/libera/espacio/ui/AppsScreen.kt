package com.libera.espacio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.AppItem
import com.libera.espacio.data.daysSince
import com.libera.espacio.data.formatBytes
import com.libera.espacio.data.relativeAge

fun appSubtitle(app: AppItem, sort: AppSort, hasUsage: Boolean): String {
    val used = if (!hasUsage) {
        ""
    } else if (app.lastUsed > 0L) {
        "usada " + relativeAge(app.lastUsed)
    } else {
        "sin registro de uso"
    }
    return when {
        sort == AppSort.UNUSED && used.isNotEmpty() -> used
        !app.precise ->
            if (app.versionName.isBlank()) "Tamaño del instalador" else "Instalador · v" + app.versionName
        sort == AppSort.CACHE -> "Caché " + formatBytes(app.cacheBytes)
        sort == AppSort.DATA -> "Datos " + formatBytes(app.dataBytes)
        else -> "Datos " + formatBytes(app.dataBytes) + " · Caché " + formatBytes(app.cacheBytes)
    }
}

/** Una app se marca como "sin usar" si no se abrió en más de 90 días (solo con acceso de uso). */
fun isStale(app: AppItem, hasUsage: Boolean): Boolean {
    if (!hasUsage) return false
    val last = if (app.lastUsed > 0L) app.lastUsed else app.installedAt
    return daysSince(last) > 90L
}

private fun filterApps(apps: List<AppItem>, sort: AppSort, showSystem: Boolean, q: String): List<AppItem> {
    val query = q.trim().lowercase()
    val base = apps.filter { a ->
        (showSystem || !a.isSystem) &&
            (query.isEmpty() || a.label.lowercase().contains(query) || a.packageName.contains(query))
    }
    return when (sort) {
        AppSort.SIZE -> base.sortedByDescending { it.total }
        AppSort.CACHE -> base.sortedByDescending { it.cacheBytes }
        AppSort.DATA -> base.sortedByDescending { it.dataBytes }
        AppSort.UNUSED -> base.sortedBy { if (it.lastUsed > 0L) it.lastUsed else it.installedAt }
        AppSort.NAME -> base.sortedBy { it.label.lowercase() }
    }
}

@Composable
fun AppsScreen(
    state: UiState,
    padding: PaddingValues,
    onSort: (AppSort) -> Unit,
    onShowSystem: (Boolean) -> Unit,
    onOpenUsageSettings: () -> Unit,
    onAppClick: (AppItem) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    val sorts = if (state.hasUsageAccess) AppSort.entries.toList() else listOf(AppSort.SIZE, AppSort.NAME)
    val sort = if (state.appSort in sorts) state.appSort else AppSort.SIZE
    val list = remember(state.apps, sort, state.showSystemApps, query) {
        filterApps(state.apps, sort, state.showSystemApps, query)
    }
    val maxTotal = remember(list) { list.maxOfOrNull { it.total } ?: 0L }
    val totalBytes = remember(list) { list.sumOf { it.total } }
    val codeBytes = remember(list) { list.sumOf { it.appBytes } }
    val dataBytes = remember(list) { list.sumOf { it.dataBytes } }
    val cacheBytes = remember(list) { list.sumOf { it.cacheBytes } }
    val precise = list.any { it.precise }
    val subtitleNote = if (precise) {
        "Tamaño de la app, sus datos y su caché"
    } else {
        "Tamaño del instalador de cada app"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding()),
        contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "title") {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                Text("Apps", style = MaterialTheme.typography.headlineMedium)
                Text(
                    subtitleNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        if (!state.hasUsageAccess) {
            item(key = "usage") {
                Column {
                    UsageBanner(onActivate = onOpenUsageSettings)
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        item(key = "search") {
            Column {
                SearchField(
                    value = query,
                    onChange = { query = it },
                    placeholder = "Buscar app",
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        stickyHeader(key = "chips") {
            SortBar(sorts, sort, state.showSystemApps, onSort, onShowSystem)
        }

        item(key = "summary") {
            Column {
                Spacer(Modifier.height(4.dp))
                SoftCard {
                    Column(Modifier.padding(16.dp)) {
                        Text(formatBytes(totalBytes), style = MaterialTheme.typography.headlineMedium)
                        Text(
                            list.size.toString() + " apps",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                        if (precise) {
                            Spacer(Modifier.height(12.dp))
                            StackedBar(
                                parts = listOf(
                                    codeBytes.toFloat() to Palette.apps,
                                    dataBytes.toFloat() to Palette.appData,
                                    cacheBytes.toFloat() to Palette.appCache,
                                ),
                                height = 10.dp,
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth()) {
                                DotLabel(Palette.apps, "App " + formatBytes(codeBytes), Modifier.weight(1f))
                                DotLabel(Palette.appData, "Datos " + formatBytes(dataBytes), Modifier.weight(1f))
                                DotLabel(Palette.appCache, "Caché " + formatBytes(cacheBytes), Modifier.weight(1f))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (list.isEmpty()) {
            item(key = "empty") {
                if (state.appsLoading && state.apps.isEmpty()) {
                    EmptyState(Icons.Rounded.Apps, "Cargando apps…", "Estoy midiendo lo que ocupa cada una.")
                } else {
                    EmptyState(
                        Icons.Rounded.Apps,
                        "No hay apps con este filtro",
                        "Prueba con otra búsqueda o muestra las apps del sistema.",
                    )
                }
            }
        }

        items(list, key = { it.packageName }) { a ->
            AppRow(
                app = a,
                maxTotal = maxTotal,
                subtitle = appSubtitle(a, sort, state.hasUsageAccess),
                warn = isStale(a, state.hasUsageAccess),
                onClick = { onAppClick(a) },
            )
        }
    }
}

@Composable
private fun SortBar(
    sorts: List<AppSort>,
    current: AppSort,
    showSystem: Boolean,
    onSort: (AppSort) -> Unit,
    onShowSystem: (Boolean) -> Unit,
) {
    LazyRow(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(bottom = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(sorts) { s ->
            FilterChip(
                selected = current == s,
                onClick = { onSort(s) },
                label = { Text(s.label) },
            )
        }
        item {
            FilterChip(
                selected = showSystem,
                onClick = { onShowSystem(!showSystem) },
                label = { Text("Apps del sistema") },
            )
        }
    }
}

@Composable
private fun DotLabel(color: Color, text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    }
}
