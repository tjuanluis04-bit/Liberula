package com.libera.espacio.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/**
 * Busca copias idénticas en tres pasos: mismo tamaño, misma huella rápida
 * (inicio, mitad y final) y por último el mismo hash del contenido completo.
 */
object DuplicateFinder {

    suspend fun find(candidates: List<FileItem>, onProgress: (Float) -> Unit): List<DuplicateGroup> =
        withContext(Dispatchers.IO) {
            val scope: CoroutineScope = this
            val sameSize = candidates.groupBy { it.size }.values.filter { it.size > 1 }
            val totalQuick = sameSize.sumOf { it.size }.coerceAtLeast(1)
            var doneQuick = 0
            var lastReport = 0L
            val quickGroups = ArrayList<List<FileItem>>()

            for (group in sameSize) {
                val byHash = HashMap<String, MutableList<FileItem>>()
                for (f in group) {
                    scope.ensureActive()
                    val h = quickHash(File(f.path), f.size)
                    if (h != null) byHash.getOrPut(h) { ArrayList() }.add(f)
                    doneQuick++
                    val now = System.nanoTime()
                    if (now - lastReport > 120_000_000L) {
                        lastReport = now
                        onProgress(0.15f * doneQuick / totalQuick)
                    }
                }
                for (g in byHash.values) {
                    if (g.size > 1) quickGroups.add(g)
                }
            }

            val totalBytes = quickGroups.sumOf { g -> g.sumOf { it.size } }.coerceAtLeast(1L)
            var doneBytes = 0L
            val result = ArrayList<DuplicateGroup>()

            for (g in quickGroups) {
                val byFull = HashMap<String, MutableList<FileItem>>()
                for (f in g) {
                    val h = fullHash(File(f.path), scope) { read ->
                        doneBytes += read
                        val now = System.nanoTime()
                        if (now - lastReport > 120_000_000L) {
                            lastReport = now
                            onProgress(0.15f + 0.85f * (doneBytes.toFloat() / totalBytes.toFloat()))
                        }
                    }
                    if (h != null) byFull.getOrPut(h) { ArrayList() }.add(f)
                }
                for (same in byFull.values) {
                    if (same.size > 1) {
                        val ordered = same.sortedWith(
                            compareBy<FileItem>({ it.modified }, { it.path.length })
                        )
                        result.add(DuplicateGroup(ordered[0].size, ordered))
                    }
                }
            }

            onProgress(1f)
            result.sortedByDescending { it.wasted }
        }

    private fun quickHash(file: File, size: Long): String? {
        return try {
            val md = MessageDigest.getInstance("MD5")
            RandomAccessFile(file, "r").use { raf ->
                val buf = ByteArray(65_536)
                var n = raf.read(buf)
                if (n > 0) md.update(buf, 0, n)
                if (size > 3L * buf.size) {
                    raf.seek(size / 2)
                    n = raf.read(buf)
                    if (n > 0) md.update(buf, 0, n)
                }
                if (size > 2L * buf.size) {
                    raf.seek(size - buf.size)
                    n = raf.read(buf)
                    if (n > 0) md.update(buf, 0, n)
                }
            }
            hex(md.digest())
        } catch (e: Exception) {
            null
        }
    }

    private fun fullHash(file: File, scope: CoroutineScope, onBytes: (Int) -> Unit): String? {
        return try {
            val md = MessageDigest.getInstance("MD5")
            FileInputStream(file).use { input ->
                val buf = ByteArray(256 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    if (n > 0) {
                        md.update(buf, 0, n)
                        onBytes(n)
                    }
                    scope.ensureActive()
                }
            }
            hex(md.digest())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun hex(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(digits[v ushr 4]).append(digits[v and 15])
        }
        return sb.toString()
    }
}
