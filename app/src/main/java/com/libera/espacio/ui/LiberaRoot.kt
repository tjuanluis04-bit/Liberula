package com.libera.espacio.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.libera.espacio.data.AppItem
import com.libera.espacio.data.FileItem

private class TabSpec(val tab: Tab, val label: String, val icon: ImageVector)

private val tabSpecs = listOf(
    TabSpec(Tab.HOME, "Inicio", Icons.Rounded.PieChart),
    TabSpec(Tab.FILES, "Archivos", Icons.Rounded.Description),
    TabSpec(Tab.APPS, "Apps", Icons.Rounded.Apps),
    TabSpec(Tab.FOLDERS, "Carpetas", Icons.Rounded.Folder),
)

@Composable
fun LiberaRoot(
    vm: MainViewModel,
    onRequestStorage: () -> Unit,
    onOpenUsageSettings: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    if (!state.accessChecked) {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        )
    } else if (!state.hasStorageAccess) {
        PermissionScreen(onGrant = onRequestStorage)
    } else {
        MainShell(vm, state, snackbar, onOpenUsageSettings)
    }
}

@Composable
private fun MainShell(
    vm: MainViewModel,
    state: UiState,
    snackbar: SnackbarHostState,
    onOpenUsageSettings: () -> Unit,
) {
    var detailFile by remember { mutableStateOf<FileItem?>(null) }
    var detailApp by remember { mutableStateOf<AppItem?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val uninstallLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.loadApps() }

    val selecting = state.selection.isNotEmpty()
    BackHandler(enabled = selecting || state.showDuplicates || state.tab != Tab.HOME) {
        vm.handleBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (selecting) {
                SelectionBar(
                    count = state.selection.size,
                    bytes = state.selection.values.sumOf { it.size },
                    onClear = { vm.clearSelection() },
                    onDelete = { confirmDelete = true },
                )
            } else if (!state.showDuplicates) {
                NavigationBar {
                    for (t in tabSpecs) {
                        NavigationBarItem(
                            selected = state.tab == t.tab,
                            onClick = { vm.setTab(t.tab) },
                            icon = { Icon(t.icon, contentDescription = t.label) },
                            label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { inner ->
        if (state.showDuplicates) {
            DuplicatesScreen(
                state = state,
                padding = inner,
                onBack = { vm.closeDuplicates() },
                onStart = { vm.startDuplicateSearch() },
                onCancel = { vm.cancelDuplicateSearch() },
                onAutoSelect = { vm.autoSelectCopies() },
                onToggle = { vm.toggleSelect(it) },
                onDetail = { detailFile = it },
            )
        } else {
            Crossfade(targetState = state.tab, animationSpec = tween(160), label = "tabs") { tab ->
                when (tab) {
                    Tab.HOME -> HomeScreen(
                        state = state,
                        padding = inner,
                        onRescan = { vm.startScan() },
                        onSelectVolume = { vm.selectHomeVolume(it) },
                        onOpenFiles = { vm.openFiles(it) },
                        onOpenApps = { vm.openApps(it) },
                        onOpenDuplicates = { vm.openDuplicates() },
                        onOpenUsageSettings = onOpenUsageSettings,
                        onFileClick = { detailFile = it },
                        onAppClick = { detailApp = it },
                        onAddWidget = {
                            if (!vm.addWidget()) {
                                Toast.makeText(
                                    ctx,
                                    "Mantén pulsada la pantalla de inicio, elige Widgets y busca Libera",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                    )
                    Tab.FILES -> FilesScreen(
                        state = state,
                        padding = inner,
                        onFilter = { vm.setFilter(it) },
                        onToggle = { vm.toggleSelect(it) },
                        onSelectMany = { vm.selectMany(it) },
                        onClearSelection = { vm.clearSelection() },
                        onDetail = { detailFile = it },
                    )
                    Tab.APPS -> AppsScreen(
                        state = state,
                        padding = inner,
                        onSort = { vm.setAppSort(it) },
                        onShowSystem = { vm.setShowSystem(it) },
                        onOpenUsageSettings = onOpenUsageSettings,
                        onAppClick = { detailApp = it },
                    )
                    Tab.FOLDERS -> FoldersScreen(
                        state = state,
                        padding = inner,
                        onVolume = { vm.selectFolderVolume(it) },
                        onPath = { vm.setFolderPath(it) },
                        onToggle = { vm.toggleSelect(it) },
                        onDetail = { detailFile = it },
                        onDeleteFolder = { volumeId, segs -> vm.deleteFolder(volumeId, segs) },
                    )
                }
            }
        }
    }

    detailFile?.let { f ->
        FileDetailSheet(
            item = f,
            onDismiss = { detailFile = null },
            onOpenFolder = {
                vm.openFolderOf(f)
                detailFile = null
            },
            onDelete = {
                detailFile = null
                vm.deleteFiles(listOf(f))
            },
        )
    }

    detailApp?.let { a ->
        AppDetailSheet(
            app = a,
            hasUsage = state.hasUsageAccess,
            onDismiss = { detailApp = null },
            onUninstall = {
                val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:" + a.packageName))
                    .putExtra(Intent.EXTRA_RETURN_RESULT, true)
                try {
                    uninstallLauncher.launch(intent)
                } catch (e: Exception) {
                    // el sistema no pudo abrir el desinstalador
                }
                detailApp = null
            },
        )
    }

    if (confirmDelete) {
        val items = state.selection.values.toList()
        val allCopiesSelected = state.showDuplicates &&
            state.dup.groups.any { g -> g.files.all { it.path in state.selection } }
        ConfirmDeleteDialog(
            count = items.size,
            bytes = items.sumOf { it.size },
            warning = if (allCopiesSelected) {
                "Marcaste todas las copias de algún archivo: no quedaría ninguna."
            } else {
                null
            },
            onConfirm = {
                confirmDelete = false
                vm.deleteFiles(items)
            },
            onDismiss = { confirmDelete = false },
        )
    }

    if (state.deleting) DeletingDialog()
}
