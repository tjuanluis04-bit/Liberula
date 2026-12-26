package com.libera.espacio.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.AppItem
import com.libera.espacio.data.Category
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.StorageScanner
import com.libera.espacio.data.StorageVolumeInfo
import com.libera.espacio.data.VolumeScan
import com.libera.espacio.data.daysSince
import com.libera.espacio.data.formatBytes

private class Seg(
    val label: String,
    val bytes: Long,
    val color: Color,
    val count: Long,
    val category: Category?,
    val isApps: Boolean,
)

private sealed interface Act {
    data class Files(val filter: FilesFilter) : Act
    data class Apps(val sort: AppSort) : Act
    data object Duplicates : Act
}

private class Suggestion(
    val icon: ImageVector,
    val color: Color,
    val title: String,
    val detail: String,
    val act: Act,
)

private fun buildSegments(vol: StorageVolumeInfo, scan: VolumeScan?, apps: List<AppItem>): List<Seg> {
    val out = ArrayList<Seg>()
    var known = 0L
    if (scan != null) {
        for (c in Category.entries) {
            val b = scan.categoryBytes[c.ordinal]
            if (b > 0L) {
                out.add(Seg(c.label, b, Palette.of(c), scan.categoryCount[c.ordinal].toLong(), c, false))
                known += b
            }
        }
    }
    var appsBytes = 0L
    if (vol.isPrimary) {
        val user = apps.filter { !it.isSystem && it.precise }
        if (user.isNotEmpty()) {
            appsBytes = user.sumOf { it.total }
            out.add(Seg("Apps", appsBytes, Palette.apps, user.size.toLong(), null, true))
        }
    }
    out.sortByDescending { it.bytes }
    val rest = vol.used - known - appsBytes
    if (rest > 0L) {
        val label = if (vol.isPrimary) "Sistema y otros" else "Otros del sistema"
        out.add(Seg(label, rest, Palette.system, 0L, null, false))
    }
    return out
}

private fun buildSuggestions(state: UiState): List<Suggestion> {
    val out = ArrayList<Suggestion>()
    val scans = state.scans.values
    val now = System.currentTimeMillis()

    val videoBytes = scans.sumOf { it.categoryBytes[Category.VIDEOS.ordinal] }
    if (videoBytes >= 200_000_000L) {
        val big = scans.flatMap { it.top[Category.VIDEOS.ordinal] }.sortedByDescending { it.size }.take(10)
        val bigBytes = big.sumOf { it.size }
        out.add(
            Suggestion(
                Icons.Rounded.Videocam,
                Palette.of(Category.VIDEOS),
                "Videos pesados",
                "Tus ${big.size} videos más grandes suman ${formatBytes(bigBytes)}",
                Act.Files(FilesFilter(category = Category.VIDEOS)),
            )
        )
    }

    val apkBytes = scans.sumOf { it.categoryBytes[Category.APKS.ordinal] }
    val apkCount = scans.sumOf { it.categoryCount[Category.APKS.ordinal] }
    if (apkBytes >= 5_000_000L) {
        out.add(
            Suggestion(
                Icons.Rounded.Android,
                Palette.of(Category.APKS),
                "Instaladores APK",
                "$apkCount archivos ocupan ${formatBytes(apkBytes)}; suelen sobrar después de instalar",
                Act.Files(FilesFilter(category = Category.APKS)),
            )
        )
    }

    val limit = now - 365L * 86_400_000L
    val old = scans.flatMap { s -> s.top.flatten() }
        .filter { it.modified < limit && it.size >= 50_000_000L }
    if (old.isNotEmpty()) {
        val oldBytes = old.sumOf { it.size }
        out.add(
            Suggestion(
                Icons.Rounded.History,
                Palette.of(Category.OTHER),
                "Archivos grandes sin tocar",
                "${old.size} archivos de más de 50 MB sin modificar hace un año: ${formatBytes(oldBytes)}",
                Act.Files(FilesFilter(oldOnly = true, minSize = 50_000_000L)),
            )
        )
    }

    if (state.scanned) {
        out.add(
            Suggestion(
                Icons.Rounded.ContentCopy,
                Palette.of(Category.IMAGES),
                "Archivos duplicados",
                "Busca copias idénticas de fotos, videos y descargas",
                Act.Duplicates,
            )
        )
    }

    if (state.hasUsageAccess) {
        val unused = state.apps.filter { a ->
            !a.isSystem && daysSince(if (a.lastUsed > 0L) a.lastUsed else a.installedAt, now) > 60L
        }
        if (unused.isNotEmpty()) {
            val unusedBytes = unused.sumOf { it.total }
            out.add(
                Suggestion(
                    Icons.Rounded.Apps,
                    Palette.apps,
                    "Apps sin usar",
                    "${unused.size} apps sin abrir hace más de 2 meses: ${formatBytes(unusedBytes)}",
                    Act.Apps(AppSort.UNUSED),
                )
            )
        }
        val cache = state.apps.sumOf { it.cacheBytes }
        if (cache >= 100_000_000L) {
            out.add(
                Suggestion(
                    Icons.Rounded.Cached,
                    Palette.appCache,
                    "Caché de apps",
                    "${formatBytes(cache)} que se pueden vaciar desde los ajustes de cada app",
                    Act.Apps(AppSort.CACHE),
                )
            )
        }
    }
    return out
}

@Composable
fun HomeScreen(
    state: UiState,
    padding: PaddingValues,
    onRescan: () -> Unit,
    onSelectVolume: (String) -> Unit,
    onOpenFiles: (FilesFilter) -> Unit,
    onOpenApps: (AppSort) -> Unit,
    onOpenDuplicates: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onFileClick: (FileItem) -> Unit,
    onAppClick: (AppItem) -> Unit,
    onAddWidget: () -> Unit,
) {
    val vol = state.volumes.firstOrNull { it.id == state.homeVolumeId } ?: state.volumes.firstOrNull()
    val scan = if (vol != null) state.scans[vol.id] else null
    val segs = remember(vol, scan, state.apps, state.treeVersion) {
        if (vol == null) emptyList<Seg>() else buildSegments(vol, scan, state.apps)
    }
    val suggestions = remember(state.scans, state.apps, state.hasUsageAccess, state.scanned, state.treeVersion) {
        buildSuggestions(state)
    }
    val topFiles = remember(scan, state.treeVersion) {
        if (scan == null) {
            emptyList<FileItem>()
        } else {
            scan.top.flatten().sortedByDescending { it.size }.take(5)
        }
    }
    val userApps = remember(state.apps) { state.apps.filter { !it.isSystem }.take(5) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding()),
        contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") { HomeHeader(state.scanning, onRescan) }

        if (state.volumes.size > 1) {
            item(key = "volumes") { VolumeChips(state.volumes, vol?.id, onSelectVolume) }
        }

        if (state.scanning) {
            item(key = "scan") { ScanCard(state.progress) }
        }

        if (vol != null) {
            item(key = "hero") {
                VolumeHero(vol, segs, scan != null) { seg ->
                    val c = seg.category
                    if (c != null) {
                        onOpenFiles(FilesFilter(category = c, volumeId = vol.id))
                    } else if (seg.isApps) {
                        onOpenApps(AppSort.SIZE)
                    }
                }
            }
        }

        if (!state.hasWidget && state.volumes.isNotEmpty()) {
            item(key = "widget") { WidgetCard(onAddWidget) }
        }

        if (!state.hasUsageAccess && state.appsLoaded) {
            item(key = "usage") { UsageBanner(onActivate = onOpenUsageSettings) }
        }

        if (suggestions.isNotEmpty()) {
            item(key = "sug-title") { SectionTitle("Para liberar espacio") }
            items(suggestions, key = { it.title }) { s ->
                SuggestionCard(s) {
                    when (val a = s.act) {
                        is Act.Files -> onOpenFiles(a.filter)
                        is Act.Apps -> onOpenApps(a.sort)
                        Act.Duplicates -> onOpenDuplicates()
                    }
                }
            }
        }

        if (topFiles.isNotEmpty()) {
            item(key = "top-title") {
                SectionTitle("Lo que más pesa", actionLabel = "Ver todo") {
                    onOpenFiles(FilesFilter(volumeId = vol?.id))
                }
            }
            item(key = "top-files") {
                SoftCard {
                    val maxSize = topFiles[0].size
                    for (f in topFiles) {
                        FileRow(
                            item = f,
                            maxSize = maxSize,
                            selected = false,
                            onClick = { onFileClick(f) },
                            onLongClick = { onFileClick(f) },
                        )
                    }
                }
            }
        }

        if (userApps.isNotEmpty()) {
            item(key = "apps-title") {
                SectionTitle("Apps que más pesan", actionLabel = "Ver todas") {
                    onOpenApps(AppSort.SIZE)
                }
            }
            item(key = "apps") {
                SoftCard {
                    val maxTotal = userApps[0].total
                    for (a in userApps) {
                        AppRow(
                            app = a,
                            maxTotal = maxTotal,
                            subtitle = appSubtitle(a, AppSort.SIZE, state.hasUsageAccess),
                            warn = isStale(a, state.hasUsageAccess),
                            onClick = { onAppClick(a) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(scanning: Boolean, onRescan: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Libera", style = MaterialTheme.typography.headlineMedium)
            Text(
                "Descubre qué ocupa más espacio y bórralo.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(onClick = onRescan, enabled = !scanning) {
            Icon(Icons.Rounded.Refresh, "Volver a analizar")
        }
    }
}

@Composable
fun VolumeChips(
    volumes: List<StorageVolumeInfo>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    Row(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (v in volumes) {
            FilterChip(
                selected = v.id == selectedId,
                onClick = { onSelect(v.id) },
                label = { Text(v.shortLabel) },
                leadingIcon = { Icon(volumeIcon(v), null, Modifier.size(18.dp)) },
            )
        }
    }
}

@Composable
private fun ScanCard(progress: Map<String, StorageScanner.Progress>) {
    val cs = MaterialTheme.colorScheme
    val files = progress.values.sumOf { it.files }
    val bytes = progress.values.sumOf { it.bytes }
    val dir = progress.values.firstOrNull { it.dir.isNotEmpty() }?.dir ?: ""
    val line = "%,d".format(files) + " archivos · " + formatBytes(bytes)
    Card(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Analizando tu almacenamiento",
                style = MaterialTheme.typography.titleSmall,
                color = cs.onPrimaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp)),
            )
            Spacer(Modifier.height(10.dp))
            Text(line, style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer)
            if (dir.isNotEmpty()) {
                Text(
                    dir,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onPrimaryContainer.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun VolumeHero(
    vol: StorageVolumeInfo,
    segs: List<Seg>,
    scanned: Boolean,
    onSegClick: (Seg) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val denom = maxOf(vol.total, segs.sumOf { it.bytes }, 1L)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(vol.id, scanned) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    val parts: List<Pair<Float, Color>> = if (segs.isEmpty()) {
        listOf((vol.used.toFloat() / denom.toFloat()) to cs.outline)
    } else {
        segs.map { (it.bytes.toFloat() / denom.toFloat()) to it.color }
    }

    SoftCard {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(volumeIcon(vol), null, tint = cs.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(vol.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    formatBytes(vol.free) + " libres",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.primary,
                )
            }
            Spacer(Modifier.height(20.dp))
            RingChart(
                parts = parts,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(210.dp),
                progress = progress.value,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatBytes(vol.used), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "usados de " + formatBytes(vol.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
            if (segs.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                for (seg in segs) {
                    LegendRow(seg, seg.category != null || seg.isApps) { onSegClick(seg) }
                }
            } else if (!scanned) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Analizando para mostrar el detalle por tipo…",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
    }
}

@Composable
private fun LegendRow(seg: Seg, clickable: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val countText: String? = if (seg.count > 0L) {
        "%,d".format(seg.count) + (if (seg.isApps) " apps" else " archivos")
    } else {
        null
    }
    val base = Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
    Row(
        (if (clickable) base.clickable(onClick = onClick) else base)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(seg.color)
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(seg.label, style = MaterialTheme.typography.bodyLarge)
            if (countText != null) {
                Text(countText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Text(formatBytes(seg.bytes), style = MaterialTheme.typography.titleSmall)
        if (clickable) {
            Icon(Icons.Rounded.ChevronRight, null, tint = cs.outline)
        }
    }
}

@Composable
private fun WidgetCard(onAdd: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        onClick = onAdd,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Widgets, null, tint = cs.onPrimaryContainer)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Widget en tu pantalla",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onPrimaryContainer,
                )
                Text(
                    "Mira cuánto espacio te queda sin abrir la app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onPrimaryContainer,
                )
            }
            Text(
                "Agregar",
                style = MaterialTheme.typography.labelLarge,
                color = cs.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun SuggestionCard(s: Suggestion, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
        border = BorderStroke(1.dp, cs.outlineVariant),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(s.color.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(s.icon, null, tint = s.color)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(s.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    s.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = cs.outline)
        }
    }
}
