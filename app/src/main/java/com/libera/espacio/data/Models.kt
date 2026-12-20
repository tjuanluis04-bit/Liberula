package com.libera.espacio.data

enum class Category(val label: String) {
    VIDEOS("Videos"),
    IMAGES("Imágenes"),
    AUDIO("Audio"),
    DOCS("Documentos"),
    ARCHIVES("Comprimidos"),
    APKS("Instaladores"),
    OTHER("Otros"),
}

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val shortLabel: String,
    val path: String,
    val isPrimary: Boolean,
    val total: Long,
    val free: Long,
) {
    val used: Long get() = (total - free).coerceAtLeast(0L)
}

data class FileItem(
    val path: String,
    val name: String,
    val size: Long,
    val modified: Long,
    val category: Category,
    val volumeId: String,
) {
    val parentPath: String get() = path.substringBeforeLast('/', "")
    val shortParent: String
        get() = parentPath.split('/').filter { it.isNotEmpty() }.takeLast(2).joinToString("/")
}

/** Carpeta del árbol de tamaños. size y fileCount son acumulados (incluyen subcarpetas). */
class DirNode(val name: String, val parent: DirNode?) {
    var size: Long = 0L
    var fileCount: Int = 0
    val children: ArrayList<DirNode> = ArrayList()

    fun child(childName: String): DirNode? {
        for (c in children) {
            if (c.name == childName) return c
        }
        return null
    }

    /** Cadena de nodos desde este hasta el destino, o null si la ruta ya no existe. */
    fun chain(segments: List<String>): List<DirNode>? {
        val out = ArrayList<DirNode>(segments.size + 1)
        var cur: DirNode = this
        out.add(cur)
        for (s in segments) {
            cur = cur.child(s) ?: return null
            out.add(cur)
        }
        return out
    }
}

class DirDeleteResult(
    val freed: Long,
    val files: Int,
    val failed: Int,
    val catBytes: LongArray,
    val catCount: IntArray,
)

/** Resultado del análisis de un volumen. */
class VolumeScan(
    val volumeId: String,
    val rootPath: String,
    val root: DirNode,
    val categoryBytes: LongArray,
    val categoryCount: IntArray,
    val top: List<List<FileItem>>,
    val totalFiles: Long,
    val totalBytes: Long,
    val dupCandidates: List<FileItem>,
) {
    private fun segmentsOf(path: String): List<String> =
        path.removePrefix(rootPath).split('/').filter { it.isNotEmpty() }

    /** Devuelve el resumen actualizado tras borrar archivos sueltos (sin volver a escanear). */
    fun afterDeleting(deleted: List<FileItem>, paths: Set<String>): VolumeScan {
        val cb = categoryBytes.copyOf()
        val cc = categoryCount.copyOf()
        var tb = totalBytes
        var tf = totalFiles
        for (f in deleted) {
            val i = f.category.ordinal
            cb[i] = (cb[i] - f.size).coerceAtLeast(0L)
            cc[i] = (cc[i] - 1).coerceAtLeast(0)
            tb = (tb - f.size).coerceAtLeast(0L)
            tf = (tf - 1L).coerceAtLeast(0L)
            val dirs = segmentsOf(f.path).dropLast(1)
            val chain = root.chain(dirs)
            if (chain != null) {
                for (n in chain) {
                    n.size = (n.size - f.size).coerceAtLeast(0L)
                    n.fileCount = (n.fileCount - 1).coerceAtLeast(0)
                }
            }
        }
        return VolumeScan(
            volumeId = volumeId,
            rootPath = rootPath,
            root = root,
            categoryBytes = cb,
            categoryCount = cc,
            top = top.map { l -> l.filter { it.path !in paths } },
            totalFiles = tf,
            totalBytes = tb,
            dupCandidates = dupCandidates.filter { it.path !in paths },
        )
    }

    /** Devuelve el resumen actualizado tras borrar una carpeta completa. */
    fun afterDeletingFolder(segs: List<String>, dirPath: String, res: DirDeleteResult): VolumeScan {
        val cb = categoryBytes.copyOf()
        val cc = categoryCount.copyOf()
        for (i in cb.indices) {
            cb[i] = (cb[i] - res.catBytes[i]).coerceAtLeast(0L)
            cc[i] = (cc[i] - res.catCount[i]).coerceAtLeast(0)
        }
        val chain = root.chain(segs)
        if (chain != null && chain.size >= 2) {
            val last = chain.size - 1
            for (idx in 0 until last) {
                val n = chain[idx]
                n.size = (n.size - res.freed).coerceAtLeast(0L)
                n.fileCount = (n.fileCount - res.files).coerceAtLeast(0)
            }
            if (res.failed == 0) {
                chain[last - 1].children.remove(chain[last])
            } else {
                val n = chain[last]
                n.size = (n.size - res.freed).coerceAtLeast(0L)
                n.fileCount = (n.fileCount - res.files).coerceAtLeast(0)
            }
        }
        val prefix = "$dirPath/"
        return VolumeScan(
            volumeId = volumeId,
            rootPath = rootPath,
            root = root,
            categoryBytes = cb,
            categoryCount = cc,
            top = top.map { l -> l.filter { !it.path.startsWith(prefix) } },
            totalFiles = (totalFiles - res.files).coerceAtLeast(0L),
            totalBytes = (totalBytes - res.freed).coerceAtLeast(0L),
            dupCandidates = dupCandidates.filter { !it.path.startsWith(prefix) },
        )
    }
}

data class AppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val appBytes: Long,
    val dataBytes: Long,
    val cacheBytes: Long,
    val precise: Boolean,
    val lastUsed: Long,
    val installedAt: Long,
    val versionName: String,
) {
    val total: Long get() = appBytes + dataBytes + cacheBytes
}

/** Grupo de archivos idénticos. El primero de la lista es el "original" (el más antiguo). */
data class DuplicateGroup(val size: Long, val files: List<FileItem>) {
    val wasted: Long get() = size * (files.size - 1)
}
