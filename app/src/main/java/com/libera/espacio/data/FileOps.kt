package com.libera.espacio.data

import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

object FileOps {

    class FilesResult(val freed: Long, val ok: List<FileItem>, val failed: List<FileItem>)

    suspend fun deleteFiles(context: Context, items: List<FileItem>): FilesResult =
        withContext(Dispatchers.IO) {
            val ok = ArrayList<FileItem>()
            val failed = ArrayList<FileItem>()
            var freed = 0L
            for (item in items) {
                val file = File(item.path)
                val deleted = try {
                    file.delete() || !file.exists()
                } catch (e: Exception) {
                    false
                }
                if (deleted) {
                    ok.add(item)
                    freed += item.size
                } else {
                    failed.add(item)
                }
            }
            notifyMedia(context, ok.map { it.path })
            FilesResult(freed, ok, failed)
        }

    /** Borra una carpeta completa y cuenta lo que se fue liberando, por categoría. */
    suspend fun deleteDirectory(context: Context, folder: File): DirDeleteResult =
        withContext(Dispatchers.IO) {
            val n = Category.entries.size
            val catBytes = LongArray(n)
            val catCount = IntArray(n)
            var freed = 0L
            var files = 0
            var failed = 0
            val removed = ArrayList<String>()

            try {
                Files.walkFileTree(folder.toPath(), object : SimpleFileVisitor<Path>() {

                    override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                        val regular = attrs.isRegularFile
                        val size = if (regular) attrs.size() else 0L
                        try {
                            Files.delete(file)
                            files++
                            freed += size
                            if (regular) {
                                val c = FileTypes.categorize(file.fileName.toString())
                                catBytes[c.ordinal] += size
                                catCount[c.ordinal]++
                                if (removed.size < 1500) removed.add(file.toString())
                            }
                        } catch (e: Exception) {
                            failed++
                        }
                        return FileVisitResult.CONTINUE
                    }

                    override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                        failed++
                        return FileVisitResult.CONTINUE
                    }

                    override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                        try {
                            Files.delete(dir)
                        } catch (e: Exception) {
                            failed++
                        }
                        return FileVisitResult.CONTINUE
                    }
                })
            } catch (e: Exception) {
                failed++
            }

            notifyMedia(context, removed)
            DirDeleteResult(freed, files, failed, catBytes, catCount)
        }

    /** Archivos que están directamente dentro de una carpeta (sin entrar a subcarpetas). */
    fun listFilesIn(dir: File, volumeId: String): List<FileItem> {
        val arr: Array<File>? = try {
            dir.listFiles()
        } catch (e: Exception) {
            null
        }
        if (arr == null) return emptyList()
        val out = ArrayList<FileItem>(arr.size)
        for (f in arr) {
            try {
                if (f.isFile) {
                    out.add(
                        FileItem(
                            path = f.absolutePath,
                            name = f.name,
                            size = f.length(),
                            modified = f.lastModified(),
                            category = FileTypes.categorize(f.name),
                            volumeId = volumeId,
                        )
                    )
                }
            } catch (e: Exception) {
                // se omite el archivo ilegible
            }
        }
        return out
    }

    private fun notifyMedia(context: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        try {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                paths.take(1500).toTypedArray(),
                null,
                null,
            )
        } catch (e: Exception) {
            // la galería se actualizará sola más tarde
        }
    }

    private fun uriFor(context: Context, path: String): Uri =
        FileProvider.getUriForFile(context, context.packageName + ".fileprovider", File(path))

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    }

    fun openFile(context: Context, path: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uriFor(context, path), mimeOf(File(path).name))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun shareFile(context: Context, path: String): Boolean {
        return try {
            val send = Intent(Intent.ACTION_SEND)
                .setType(mimeOf(File(path).name))
                .putExtra(Intent.EXTRA_STREAM, uriFor(context, path))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(send, "Compartir").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            false
        }
    }
}
