package com.libera.espacio.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.libera.espacio.data.AppItem
import com.libera.espacio.data.AppsLoader
import com.libera.espacio.data.Category
import com.libera.espacio.data.DirDeleteResult
import com.libera.espacio.data.DuplicateFinder
import com.libera.espacio.data.DuplicateGroup
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.FileOps
import com.libera.espacio.data.Permissions
import com.libera.espacio.data.StorageScanner
import com.libera.espacio.data.StorageVolumeInfo
import com.libera.espacio.data.VolumeScan
import com.libera.espacio.data.Volumes
import com.libera.espacio.data.formatBytes
import com.libera.espacio.widget.StorageWidget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Tab { HOME, FILES, APPS, FOLDERS }

enum class FileSort(val label: String) {
    SIZE("Más pesados"),
    OLDEST("Más antiguos"),
    NEWEST("Más recientes"),
    NAME("Nombre"),
}

enum class AppSort(val label: String) {
    SIZE("Tamaño"),
    CACHE("Caché"),
    DATA("Datos"),
    UNUSED("Sin usar"),
    NAME("Nombre"),
}

data class FilesFilter(
    val category: Category? = null,
    val volumeId: String? = null,
    val query: String = "",
    val sort: FileSort = FileSort.SIZE,
    val oldOnly: Boolean = false,
    val minSize: Long = 0L,
)

data class DupState(
    val running: Boolean = false,
    val done: Boolean = false,
    val progress: Float = 0f,
    val groups: List<DuplicateGroup> = emptyList(),
)

data class UiState(
    val accessChecked: Boolean = false,
    val hasStorageAccess: Boolean = false,
    val hasUsageAccess: Boolean = false,
    val volumes: List<StorageVolumeInfo> = emptyList(),
    val scanning: Boolean = false,
    val scanned: Boolean = false,
    val progress: Map<String, StorageScanner.Progress> = emptyMap(),
    val scans: Map<String, VolumeScan> = emptyMap(),
    val apps: List<AppItem> = emptyList(),
    val appsLoading: Boolean = false,
    val appsLoaded: Boolean = false,
    val tab: Tab = Tab.HOME,
    val homeVolumeId: String? = null,
    val filter: FilesFilter = FilesFilter(),
    val appSort: AppSort = AppSort.SIZE,
    val showSystemApps: Boolean = false,
    val folderVolumeId: String? = null,
    val folderPath: List<String> = emptyList(),
    val showDuplicates: Boolean = false,
    val dup: DupState = DupState(),
    val selection: Map<String, FileItem> = emptyMap(),
    val deleting: Boolean = false,
    val treeVersion: Int = 0,
    val hasWidget: Boolean = false,
)

/** Une las listas de "más pesados" de todos los volúmenes y aplica filtros y orden. */
fun queryFiles(scans: Map<String, VolumeScan>, f: FilesFilter): List<FileItem> {
    val src = ArrayList<FileItem>()
    val cat = f.category
    for ((id, scan) in scans) {
        if (f.volumeId != null && f.volumeId != id) continue
        if (cat == null) {
            for (l in scan.top) src.addAll(l)
        } else {
            src.addAll(scan.top[cat.ordinal])
        }
    }
    val q = f.query.trim().lowercase()
    val limit = System.currentTimeMillis() - 365L * 86_400_000L
    val list = src.filter { item ->
        (q.isEmpty() || item.name.lowercase().contains(q) || item.parentPath.lowercase().contains(q)) &&
            (!f.oldOnly || item.modified < limit) &&
            (f.minSize <= 0L || item.size >= f.minSize)
    }
    return when (f.sort) {
        FileSort.SIZE -> list.sortedByDescending { it.size }
        FileSort.OLDEST -> list.sortedBy { it.modified }
        FileSort.NEWEST -> list.sortedByDescending { it.modified }
        FileSort.NAME -> list.sortedBy { it.name.lowercase() }
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app: Application = application

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var scanJob: Job? = null
    private var appsJob: Job? = null
    private var dupJob: Job? = null

    private fun say(text: String) {
        _messages.trySend(text)
    }

    // ---------- Permisos y carga inicial ----------

    fun refreshAccess() {
        viewModelScope.launch {
            val storage = Permissions.hasStorageAccess(app)
            val usage = Permissions.hasUsageAccess(app)
            val vols = withContext(Dispatchers.IO) { Volumes.detect(app) }
            val hasWidget = withContext(Dispatchers.IO) {
                StorageWidget.updateAll(app, vols)
                StorageWidget.widgetCount(app) > 0
            }
            val before = _state.value
            _state.update { s ->
                s.copy(
                    accessChecked = true,
                    hasStorageAccess = storage,
                    hasUsageAccess = usage,
                    hasWidget = hasWidget,
                    volumes = vols,
                    homeVolumeId = s.homeVolumeId?.takeIf { id -> vols.any { it.id == id } }
                        ?: vols.firstOrNull()?.id,
                    folderVolumeId = s.folderVolumeId?.takeIf { id -> vols.any { it.id == id } }
                        ?: vols.firstOrNull()?.id,
                )
            }
            if (storage && !before.scanned && !before.scanning) startScan()
            if (!before.appsLoaded || usage != before.hasUsageAccess) loadApps()
        }
    }

    fun startScan() {
        if (scanJob?.isActive == true) return
        scanJob = viewModelScope.launch {
            _state.update { it.copy(scanning = true, progress = emptyMap(), selection = emptyMap()) }
            try {
                val vols = withContext(Dispatchers.IO) { Volumes.detect(app) }
                val results = coroutineScope {
                    vols.map { v ->
                        async {
                            val scan = StorageScanner.scan(v) { p ->
                                _state.update { s -> s.copy(progress = s.progress + (v.id to p)) }
                            }
                            v.id to scan
                        }
                    }.awaitAll()
                }
                _state.update {
                    it.copy(
                        scanning = false,
                        scanned = true,
                        scans = results.toMap(),
                        volumes = vols,
                        treeVersion = it.treeVersion + 1,
                        dup = DupState(),
                    )
                }
                withContext(Dispatchers.IO) { StorageWidget.updateAll(app, vols) }
            } catch (e: CancellationException) {
                _state.update { it.copy(scanning = false) }
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(scanning = false) }
                say("No se pudo analizar el almacenamiento")
            }
        }
    }

    fun loadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            _state.update { it.copy(appsLoading = true) }
            try {
                val list = AppsLoader.load(app)
                _state.update { it.copy(apps = list, appsLoading = false, appsLoaded = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(appsLoading = false, appsLoaded = true) }
            }
        }
    }

    // ---------- Navegación y filtros ----------

    fun setTab(tab: Tab) {
        _state.update { it.copy(tab = tab, selection = emptyMap(), showDuplicates = false) }
    }

    fun openFiles(filter: FilesFilter) {
        _state.update {
            it.copy(tab = Tab.FILES, filter = filter, selection = emptyMap(), showDuplicates = false)
        }
    }

    fun openApps(sort: AppSort) {
        _state.update {
            it.copy(tab = Tab.APPS, appSort = sort, selection = emptyMap(), showDuplicates = false)
        }
    }

    fun setFilter(f: FilesFilter) {
        _state.update { it.copy(filter = f) }
    }

    fun setAppSort(s: AppSort) {
        _state.update { it.copy(appSort = s) }
    }

    fun setShowSystem(v: Boolean) {
        _state.update { it.copy(showSystemApps = v) }
    }

    fun selectHomeVolume(id: String) {
        _state.update { it.copy(homeVolumeId = id) }
    }

    fun selectFolderVolume(id: String) {
        _state.update { it.copy(folderVolumeId = id, folderPath = emptyList()) }
    }

    fun setFolderPath(path: List<String>) {
        _state.update { it.copy(folderPath = path) }
    }

    fun openFolderOf(item: FileItem) {
        val vol = _state.value.volumes.firstOrNull { it.id == item.volumeId } ?: return
        val segs = item.parentPath.removePrefix(vol.path).split('/').filter { it.isNotEmpty() }
        _state.update {
            it.copy(
                tab = Tab.FOLDERS,
                folderVolumeId = vol.id,
                folderPath = segs,
                selection = emptyMap(),
                showDuplicates = false,
            )
        }
    }

    fun handleBack(): Boolean {
        val s = _state.value
        return when {
            s.selection.isNotEmpty() -> {
                clearSelection()
                true
            }
            s.showDuplicates -> {
                closeDuplicates()
                true
            }
            s.tab == Tab.FOLDERS && s.folderPath.isNotEmpty() -> {
                _state.update { it.copy(folderPath = it.folderPath.dropLast(1)) }
                true
            }
            s.tab != Tab.HOME -> {
                setTab(Tab.HOME)
                true
            }
            else -> false
        }
    }

    // ---------- Selección ----------

    fun toggleSelect(item: FileItem) {
        _state.update { s ->
            val m = LinkedHashMap<String, FileItem>(s.selection)
            if (m.remove(item.path) == null) m[item.path] = item
            s.copy(selection = m)
        }
    }

    fun selectMany(items: List<FileItem>) {
        _state.update { s ->
            val m = LinkedHashMap<String, FileItem>(s.selection)
            for (i in items) m[i.path] = i
            s.copy(selection = m)
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selection = emptyMap()) }
    }

    // ---------- Borrado ----------

    fun deleteFiles(items: List<FileItem>) {
        val s0 = _state.value
        if (items.isEmpty() || s0.deleting) return
        if (s0.scanning) {
            say("Espera a que termine el análisis")
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(deleting = true) }
            val res = try {
                FileOps.deleteFiles(app, items)
            } catch (e: Exception) {
                null
            }
            if (res != null) applyFileDeletion(res.ok)
            val vols = withContext(Dispatchers.IO) {
                val v = Volumes.detect(app)
                StorageWidget.updateAll(app, v)
                v
            }
            _state.update { it.copy(deleting = false, selection = emptyMap(), volumes = vols) }
            if (res == null) {
                say("No se pudo eliminar")
            } else if (res.failed.isEmpty()) {
                say("Listo: liberaste ${formatBytes(res.freed)}")
            } else if (res.ok.isEmpty()) {
                say("No se pudo eliminar. Android no permite borrar esos archivos")
            } else {
                say("Liberaste ${formatBytes(res.freed)}. ${res.failed.size} no se pudieron eliminar")
            }
        }
    }

    private fun applyFileDeletion(deleted: List<FileItem>) {
        if (deleted.isEmpty()) return
        val paths = HashSet<String>()
        for (d in deleted) paths.add(d.path)
        val s = _state.value
        val newScans = HashMap<String, VolumeScan>()
        for ((id, scan) in s.scans) {
            val mine = deleted.filter { it.volumeId == id }
            newScans[id] = if (mine.isEmpty()) scan else scan.afterDeleting(mine, paths)
        }
        val newGroups = s.dup.groups.mapNotNull { g ->
            val left = g.files.filter { it.path !in paths }
            if (left.size >= 2) DuplicateGroup(g.size, left) else null
        }
        _state.update {
            it.copy(
                scans = newScans,
                dup = it.dup.copy(groups = newGroups),
                treeVersion = it.treeVersion + 1,
            )
        }
    }

    fun deleteFolder(volumeId: String, segs: List<String>) {
        val s0 = _state.value
        if (segs.isEmpty() || s0.deleting) return
        if (s0.scanning) {
            say("Espera a que termine el análisis")
            return
        }
        val vol = s0.volumes.firstOrNull { it.id == volumeId } ?: return
        if (s0.scans[volumeId] == null) return
        viewModelScope.launch {
            _state.update { it.copy(deleting = true) }
            val dir = File(vol.path, segs.joinToString("/"))
            val res = try {
                FileOps.deleteDirectory(app, dir)
            } catch (e: Exception) {
                null
            }
            if (res != null) applyFolderDeletion(volumeId, segs, dir.absolutePath, res)
            val vols = withContext(Dispatchers.IO) {
                val v = Volumes.detect(app)
                StorageWidget.updateAll(app, v)
                v
            }
            _state.update { it.copy(deleting = false, selection = emptyMap(), volumes = vols) }
            if (res == null) {
                say("No se pudo eliminar la carpeta")
            } else if (res.failed == 0) {
                say("Carpeta eliminada: liberaste ${formatBytes(res.freed)}")
            } else {
                say("Liberaste ${formatBytes(res.freed)}. Algunos archivos no se pudieron borrar")
                startScan()
            }
        }
    }

    private fun applyFolderDeletion(
        volumeId: String,
        segs: List<String>,
        dirPath: String,
        res: DirDeleteResult,
    ) {
        val s = _state.value
        val scan = s.scans[volumeId] ?: return
        val updated = scan.afterDeletingFolder(segs, dirPath, res)
        val prefix = "$dirPath/"
        val newScans = HashMap<String, VolumeScan>(s.scans)
        newScans[volumeId] = updated
        val newGroups = s.dup.groups.mapNotNull { g ->
            val left = g.files.filter { !it.path.startsWith(prefix) }
            if (left.size >= 2) DuplicateGroup(g.size, left) else null
        }
        _state.update {
            it.copy(
                scans = newScans,
                dup = it.dup.copy(groups = newGroups),
                treeVersion = it.treeVersion + 1,
            )
        }
    }

    // ---------- Widget ----------

    /** Le pide al launcher que agregue el widget; false si no lo permite (hay que hacerlo a mano). */
    fun addWidget(): Boolean = StorageWidget.requestPin(app)

    // ---------- Duplicados ----------

    fun openDuplicates() {
        _state.update { it.copy(showDuplicates = true, selection = emptyMap()) }
    }

    fun closeDuplicates() {
        _state.update { it.copy(showDuplicates = false, selection = emptyMap()) }
    }

    fun startDuplicateSearch() {
        val s = _state.value
        if (dupJob?.isActive == true || s.scanning) return
        val candidates = s.scans.values.flatMap { it.dupCandidates }
        dupJob = viewModelScope.launch {
            _state.update { it.copy(dup = DupState(running = true)) }
            try {
                val groups = DuplicateFinder.find(candidates) { p ->
                    _state.update { st -> st.copy(dup = st.dup.copy(progress = p)) }
                }
                _state.update { it.copy(dup = DupState(done = true, groups = groups)) }
            } catch (e: CancellationException) {
                _state.update { it.copy(dup = DupState()) }
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(dup = DupState()) }
                say("No se pudo buscar duplicados")
            }
        }
    }

    fun cancelDuplicateSearch() {
        dupJob?.cancel()
    }

    /** Marca todas las copias y deja sin marcar la más antigua de cada grupo. */
    fun autoSelectCopies() {
        val groups = _state.value.dup.groups
        val m = LinkedHashMap<String, FileItem>()
        for (g in groups) {
            for (f in g.files.drop(1)) m[f.path] = f
        }
        _state.update { it.copy(selection = m) }
    }
}
