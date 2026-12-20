package com.libera.espacio.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.PriorityQueue

/**
 * Recorre un volumen completo una sola vez y construye:
 * - total de bytes y archivos por categoría
 * - árbol de carpetas con su tamaño acumulado
 * - los archivos más pesados de cada categoría
 * - candidatos a duplicados (archivos de 1 MB o más)
 */
object StorageScanner {

    const val TOP_PER_CATEGORY = 300
    const val DUP_MIN_SIZE = 1_000_000L

    class Progress(val files: Long, val bytes: Long, val dir: String)

    suspend fun scan(volume: StorageVolumeInfo, onProgress: (Progress) -> Unit): VolumeScan =
        withContext(Dispatchers.IO) {
            val scope: CoroutineScope = this
            val n = Category.entries.size
            val catBytes = LongArray(n)
            val catCount = IntArray(n)
            val heaps = Array(n) {
                PriorityQueue<FileItem>(TOP_PER_CATEGORY + 2, compareBy<FileItem> { it.size })
            }
            val dups = ArrayList<FileItem>()
            val rootNode = DirNode("", null)
            val stack = ArrayList<DirNode>()
            var files = 0L
            var bytes = 0L
            var lastReport = 0L

            val visitor = object : SimpleFileVisitor<Path>() {

                override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!scope.isActive) return FileVisitResult.TERMINATE
                    val node: DirNode
                    if (stack.isEmpty()) {
                        node = rootNode
                    } else {
                        val parent = stack[stack.size - 1]
                        node = DirNode(dir.fileName?.toString() ?: "?", parent)
                        parent.children.add(node)
                    }
                    stack.add(node)
                    return FileVisitResult.CONTINUE
                }

                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (!attrs.isRegularFile || stack.isEmpty()) return FileVisitResult.CONTINUE
                    val size = attrs.size()
                    val node = stack[stack.size - 1]
                    node.size += size
                    node.fileCount++
                    files++
                    bytes += size

                    val name = file.fileName.toString()
                    val cat = FileTypes.categorize(name)
                    val ci = cat.ordinal
                    catBytes[ci] += size
                    catCount[ci]++

                    val heap = heaps[ci]
                    val needTop = heap.size < TOP_PER_CATEGORY || size > (heap.peek()?.size ?: 0L)
                    val needDup = size >= DUP_MIN_SIZE
                    if (needTop || needDup) {
                        val item = FileItem(
                            path = file.toString(),
                            name = name,
                            size = size,
                            modified = attrs.lastModifiedTime().toMillis(),
                            category = cat,
                            volumeId = volume.id,
                        )
                        if (needTop) {
                            heap.add(item)
                            if (heap.size > TOP_PER_CATEGORY) heap.poll()
                        }
                        if (needDup) dups.add(item)
                    }

                    if ((files and 511L) == 0L) {
                        if (!scope.isActive) return FileVisitResult.TERMINATE
                        val now = System.nanoTime()
                        if (now - lastReport > 150_000_000L) {
                            lastReport = now
                            val label = stack.takeLast(3).joinToString("/") { it.name }
                            onProgress(Progress(files, bytes, label))
                        }
                    }
                    return FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult =
                    FileVisitResult.CONTINUE

                override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                    if (stack.isNotEmpty()) {
                        val node = stack.removeAt(stack.size - 1)
                        if (stack.isNotEmpty()) {
                            val parent = stack[stack.size - 1]
                            parent.size += node.size
                            parent.fileCount += node.fileCount
                        }
                    }
                    return FileVisitResult.CONTINUE
                }
            }

            val start: Path = try {
                val p = File(volume.path).toPath()
                if (Files.isSymbolicLink(p)) p.toRealPath() else p
            } catch (e: Exception) {
                File(volume.path).toPath()
            }

            try {
                Files.walkFileTree(start, visitor)
            } catch (e: Exception) {
                // se usan los datos que alcanzaron a leerse
            }
            scope.ensureActive()

            onProgress(Progress(files, bytes, ""))
            VolumeScan(
                volumeId = volume.id,
                rootPath = volume.path,
                root = rootNode,
                categoryBytes = catBytes,
                categoryCount = catCount,
                top = heaps.map { h -> h.sortedByDescending { it.size } },
                totalFiles = files,
                totalBytes = bytes,
                dupCandidates = dups,
            )
        }
}
