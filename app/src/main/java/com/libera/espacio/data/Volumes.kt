package com.libera.espacio.data

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.core.content.ContextCompat
import java.io.File
import java.util.Locale

object Permissions {

    fun hasStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean {
        return try {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            } else {
                ops.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    Process.myUid(),
                    context.packageName,
                )
            }
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }
}

object Volumes {

    /** Lista el almacenamiento interno y las tarjetas SD o USB montadas, con espacio total y libre. */
    fun detect(context: Context): List<StorageVolumeInfo> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as StorageManager
        val primaryPath = Environment.getExternalStorageDirectory().absolutePath

        val roots = ArrayList<File>()
        try {
            for (dir in context.getExternalFilesDirs(null)) {
                if (dir == null) continue
                val abs = dir.absolutePath
                val cut = abs.indexOf("/Android/data")
                if (cut > 0) {
                    val root = File(abs.substring(0, cut))
                    if (roots.none { it.absolutePath == root.absolutePath }) roots.add(root)
                }
            }
        } catch (e: Exception) {
            // si falla, se usa solo el almacenamiento principal
        }
        if (roots.none { it.absolutePath == primaryPath }) roots.add(0, File(primaryPath))

        val out = ArrayList<StorageVolumeInfo>()
        for (root in roots) {
            val isPrimary = root.absolutePath == primaryPath
            var total = 0L
            var free = 0L
            try {
                val fs = StatFs(root.absolutePath)
                total = fs.totalBytes
                free = fs.availableBytes
            } catch (e: Exception) {
                continue
            }
            if (isPrimary) {
                try {
                    val ssm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
                    val t = ssm.getTotalBytes(StorageManager.UUID_DEFAULT)
                    val f = ssm.getFreeBytes(StorageManager.UUID_DEFAULT)
                    if (t > 0L) {
                        total = t
                        free = f.coerceIn(0L, t)
                    }
                } catch (e: Exception) {
                    // se queda con los valores de StatFs
                }
            }
            if (total <= 0L) continue

            val label: String
            val shortLabel: String
            if (isPrimary) {
                label = "Almacenamiento interno"
                shortLabel = "Interno"
            } else {
                val sv = try {
                    sm.getStorageVolume(root)
                } catch (e: Exception) {
                    null
                }
                val rawDesc: String? = try {
                    sv?.getDescription(context)
                } catch (e: Exception) {
                    null
                }
                val desc = (rawDesc ?: "").lowercase(Locale.ROOT)
                if (desc.contains("usb")) {
                    label = "Memoria USB"
                    shortLabel = "USB"
                } else {
                    label = "Tarjeta SD"
                    shortLabel = "Tarjeta SD"
                }
            }

            out.add(
                StorageVolumeInfo(
                    id = if (isPrimary) "primary" else root.name,
                    label = label,
                    shortLabel = shortLabel,
                    path = root.absolutePath,
                    isPrimary = isPrimary,
                    total = total,
                    free = free,
                )
            )
        }
        return out.sortedByDescending { it.isPrimary }
    }
}
