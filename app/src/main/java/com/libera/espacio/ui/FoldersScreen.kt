package com.libera.espacio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.DirNode
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.FileOps
import com.libera.espacio.data.StorageVolumeInfo
import com.libera.espacio.data.VolumeScan
import com.libera.espacio.data.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface Entry {
    val size: Long
}

private class FolderEntry(val node: DirNode) : Entry {
    override val size: Long get() = node.size
}

private class FileEntry(val item: FileItem) : Entry {
    override val size: Long get() = item.size
}

/** Las carpetas de nivel superior de Android (data, obb, media) no se borran desde la app. */
private fun isProtectedPath(path: List<String>): Boolean =
    path.isNotEmpty() && path[0] == "Android" && path.size <= 2

@Composable
fun FoldersScreen(
    state: UiState,
    padding: PaddingValues,
    onVolume: (String) -> Unit,
    onPath: (List<String>) -> Unit,
    onToggle: (FileItem) -> Unit,
    onDetail: (FileItem) -> Unit,
    onDeleteFolder: (String, List<String>) -> Unit,
) {
    val vol = state.volumes.firstOrNull { it.id == state.folderVolumeId } ?: state.volumes.firstOrNull()
    val scan = if (vol != null) state.scans[vol.id] else null
    if (vol == null || scan == null) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(top = padding.calculateTopPadding()),
            verticalArrangement = Arrangement.Center,
        ) {
            EmptyState(
                Icons.Rounded.Folder,
                if (state.scanning) "Analizando…" else "Todavía no hay datos",
                "Cuando termine el análisis verás cuánto pesa cada carpeta.",
            )
        }
    } else {
        FoldersContent(state, padding, vol, scan, onVolume, onPath, onToggle, onDetail, onDeleteFolder)
    }
}

@Composable
private fun FoldersContent(
    state: UiState,
    padding: PaddingValues,
    vol: StorageVolumeInfo,
    scan: VolumeScan,
    onVolume: (String) -> Unit,
    onPath: (List<String>) -> Unit,
    onToggle: (FileItem) -> Unit,
    onDetail: (FileItem) -> Unit,
    onDeleteFolder: (String, List<String>) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var folderSheet by remember { mutableStateOf<DirNode?>(null) }
    var confirmFolder by remember { mutableStateOf<DirNode?>(null) }

    val chain = remember(scan, state.folderPath, state.treeVersion) { scan.root.chain(state.folderPath) }
    val segs: List<String> = if (chain != null) state.folderPath else emptyList()
    val node: DirNode = if (chain != null) chain[chain.size - 1] else scan.root
    val dirPath = if (segs.isEmpty()) vol.path else vol.path + "/" + segs.joinToString("/")

    val dirFiles by produceState(emptyList<FileItem>(), dirPath, state.treeVersion) {
        value = withContext(Dispatchers.IO) { FileOps.listFilesIn(File(dirPath), vol.id) }
    }

    val entries = remember(node, dirFiles, state.treeVersion) {
        val l = ArrayList<Entry>()
        for (c in node.children) l.add(FolderEntry(c))
        for (f in dirFiles) l.add(FileEntry(f))
        l.sortByDescending { it.size }
        l
    }
    val filesText = "%,d".format(node.fileCount) + (if (node.fileCount == 1) " archivo" else " archivos")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = padding.calculateTopPadding()),
        contentPadding = PaddingValues(top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
    ) {
        item(key = "title") {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
                Text("Carpetas", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Lo más pesado aparece primero",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        if (state.volumes.size > 1) {
            item(key = "vols") {
                Column {
                    VolumeChips(state.volumes, vol.id, onVolume)
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        stickyHeader(key = "crumbs") { Breadcrumb(vol.shortLabel, segs, onPath) }

        item(key = "summary") {
            Text(
                filesText + " · " + formatBytes(node.size),
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
            )
        }

        if (entries.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    Icons.Rounded.FolderOpen,
                    "Carpeta vacía",
                    "No hay archivos ni subcarpetas aquí.",
                )
            }
        }

        items(
            entries,
            key = { e ->
                when (e) {
                    is FolderEntry -> "d:" + e.node.name
                    is FileEntry -> "f:" + e.item.path
                }
            },
        ) { e ->
            when (e) {
                is FolderEntry -> FolderRow(
                    node = e.node,
                    parentSize = node.size,
                    onOpen = { onPath(segs + e.node.name) },
                    onMore = { folderSheet = e.node },
                )
                is FileEntry -> FileRow(
                    item = e.item,
                    maxSize = node.size,
                    selected = e.item.path in state.selection,
                    showFolder = false,
                    onClick = {
                        if (state.selection.isNotEmpty()) onToggle(e.item) else onDetail(e.item)
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onToggle(e.item)
                    },
                )
            }
        }
    }

    folderSheet?.let { n ->
        FolderSheet(
            node = n,
            canDelete = !isProtectedPath(segs + n.name),
            onDismiss = { folderSheet = null },
            onOpen = {
                onPath(segs + n.name)
                folderSheet = null
            },
            onDelete = {
                confirmFolder = n
                folderSheet = null
            },
        )
    }

    confirmFolder?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmFolder = null },
            icon = { Icon(Icons.Rounded.DeleteForever, null) },
            title = { Text("¿Eliminar la carpeta «" + n.name + "»?") },
            text = {
                Text(
                    "Se borrarán " + "%,d".format(n.fileCount) + " archivos (" + formatBytes(n.size) +
                        ") y todo lo que tenga dentro. No se puede deshacer."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = segs + n.name
                        confirmFolder = null
                        onDeleteFolder(vol.id, target)
                    }
                ) {
                    Text("Eliminar", color = cs.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmFolder = null }) { Text("Cancelar") }
            },
        )
    }
}

@Composable
private fun Breadcrumb(rootLabel: String, segs: List<String>, onPath: (List<String>) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val scroll = rememberScrollState()
    LaunchedEffect(segs) { scroll.animateScrollTo(scroll.maxValue) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(cs.background)
            .horizontalScroll(scroll)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crumb(rootLabel, segs.isEmpty()) { onPath(emptyList()) }
        segs.forEachIndexed { i, s ->
            Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = cs.outline)
            Crumb(s, i == segs.lastIndex) { onPath(segs.take(i + 1)) }
        }
    }
}

@Composable
private fun Crumb(text: String, last: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = if (last) cs.onSurface else cs.primary,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Composable
private fun FolderRow(node: DirNode, parentSize: Long, onOpen: () -> Unit, onMore: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val fraction = if (parentSize > 0L) node.size.toFloat() / parentSize.toFloat() else 0f
    val filesText = "%,d".format(node.fileCount) + (if (node.fileCount == 1) " archivo" else " archivos")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(cs.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Folder, null, tint = cs.onSecondaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                node.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(filesText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            WeightBar(fraction, cs.primary)
        }
        Spacer(Modifier.width(12.dp))
        Text(formatBytes(node.size), style = MaterialTheme.typography.titleSmall)
        IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreVert, "Más opciones") }
    }
}

@Composable
private fun FolderSheet(
    node: DirNode,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val detail = formatBytes(node.size) + " · " + "%,d".format(node.fileCount) + " archivos"
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cs.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Folder, null, tint = cs.onSecondaryContainer)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        node.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(detail, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Abrir carpeta")
            }
            Spacer(Modifier.height(8.dp))
            if (canDelete) {
                Button(
                    onClick = onDelete,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                ) {
                    Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Eliminar carpeta")
                }
            } else {
                Text(
                    "Es una carpeta del sistema de Android y no se puede eliminar desde aquí.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}
