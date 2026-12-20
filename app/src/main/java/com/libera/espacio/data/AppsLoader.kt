package com.libera.espacio.data

import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Process
import android.os.UserHandle
import android.os.storage.StorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

object AppsLoader {

    /**
     * Con acceso de uso: tamaño real (app + datos + caché) y último uso.
     * Sin acceso de uso: solo el tamaño del instalador.
     */
    suspend fun load(context: Context): List<AppItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val usage = Permissions.hasUsageAccess(context)
        val ssm = context.getSystemService(Context.STORAGE_STATS_SERVICE) as StorageStatsManager
        val me = Process.myUserHandle()

        val lastUsed: Map<String, Long> = if (usage) {
            try {
                val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
                val end = System.currentTimeMillis()
                val stats = usm.queryAndAggregateUsageStats(end - 400L * 86_400_000L, end)
                stats.mapValues { it.value.lastTimeUsed }
            } catch (e: Exception) {
                emptyMap()
            }
        } else {
            emptyMap()
        }

        @Suppress("DEPRECATION")
        val packages: List<PackageInfo> = pm.getInstalledPackages(0)

        val items = coroutineScope {
            packages.chunked(24).map { chunk ->
                async {
                    chunk.mapNotNull { pi -> buildItem(pm, ssm, me, usage, lastUsed, pi) }
                }
            }.awaitAll().flatten()
        }
        items.sortedByDescending { it.total }
    }

    private fun buildItem(
        pm: PackageManager,
        ssm: StorageStatsManager,
        me: UserHandle,
        usage: Boolean,
        lastUsed: Map<String, Long>,
        pi: PackageInfo,
    ): AppItem? {
        val ai: ApplicationInfo = pi.applicationInfo ?: return null
        val pkg = pi.packageName
        val flags = ai.flags
        val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
            (flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
        val label = try {
            pm.getApplicationLabel(ai).toString()
        } catch (e: Exception) {
            pkg
        }

        var appBytes = 0L
        var dataBytes = 0L
        var cacheBytes = 0L
        var precise = false
        if (usage) {
            try {
                val st = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, me)
                appBytes = st.appBytes
                cacheBytes = st.cacheBytes
                dataBytes = (st.dataBytes - st.cacheBytes).coerceAtLeast(0L)
                precise = true
            } catch (e: Exception) {
                // se usa el tamaño del instalador
            }
        }
        if (!precise) {
            appBytes = File(ai.sourceDir ?: "").length()
            ai.splitSourceDirs?.forEach { appBytes += File(it).length() }
        }

        return AppItem(
            packageName = pkg,
            label = label,
            isSystem = isSystem,
            appBytes = appBytes,
            dataBytes = dataBytes,
            cacheBytes = cacheBytes,
            precise = precise,
            lastUsed = lastUsed[pkg] ?: 0L,
            installedAt = pi.firstInstallTime,
            versionName = pi.versionName ?: "",
        )
    }
}
