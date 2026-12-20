package com.libera.espacio.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Settings as SettingsIcon
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.AppItem
import com.libera.espacio.data.Category
import com.libera.espacio.data.FileItem
import com.libera.espacio.data.FileOps
import com.libera.espacio.data.formatBytes
import com.libera.espacio.data.formatDate
import com.libera.espacio.data.relativeAge

@Composable
fun FileDetailSheet(
    item: FileItem,
    onDismiss: () -> Unit,
    onOpenFolder: () -> Unit,
    onDelete: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirm by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumb(item, selected = false, size = 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        formatBytes(item.size),
                        style = MaterialTheme.typography.headlineSmall,
                        color = cs.primary,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            InfoLine("Tipo", item.category.label)
            InfoLine("Modificado", formatDate(item.modified) + ", " + relativeAge(item.modified))
            InfoLine("Ubicación", item.parentPath)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                if (item.category != Category.APKS) {
                    SheetAction(Icons.Rounded.OpenInNew, "Abrir", Modifier.weight(1f)) {
                        if (!FileOps.openFile(ctx, item.path)) {
                            Toast.makeText(ctx, "No hay una app para abrir este archivo", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                SheetAction(Icons.Rounded.Share, "Compartir", Modifier.weight(1f)) {
                    FileOps.shareFile(ctx, item.path)
                }
                SheetAction(Icons.Rounded.Folder, "Ver carpeta", Modifier.weight(1f), onClick = onOpenFolder)
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
            ) {
                Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Eliminar")
            }
        }
    }

    if (confirm) {
        ConfirmDeleteDialog(
            count = 1,
            bytes = item.size,
            warning = null,
            onConfirm = {
                confirm = false
                onDelete()
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
fun AppDetailSheet(
    app: AppItem,
    hasUsage: Boolean,
    onDismiss: () -> Unit,
    onUninstall: () -> Unit,
) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val canOpen = remember(app.packageName) {
        ctx.packageManager.getLaunchIntentForPackage(app.packageName) != null
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(app.packageName, 60.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        app.label,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                formatBytes(app.total),
                style = MaterialTheme.typography.headlineMedium,
                color = cs.primary,
            )
            Spacer(Modifier.height(8.dp))
            if (app.precise) {
                StackedBar(
                    parts = listOf(
                        app.appBytes.toFloat() to Palette.apps,
                        app.dataBytes.toFloat() to Palette.appData,
                        app.cacheBytes.toFloat() to Palette.appCache,
                    ),
                    height = 10.dp,
                )
                Spacer(Modifier.height(10.dp))
                BreakdownLine(Palette.apps, "App", app.appBytes)
                BreakdownLine(Palette.appData, "Datos", app.dataBytes)
                BreakdownLine(Palette.appCache, "Caché", app.cacheBytes)
            } else {
                Text(
                    "Solo se conoce el tamaño del instalador. Activa el acceso de uso para ver datos y caché.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            InfoLine("Versión", if (app.versionName.isBlank()) "Sin dato" else app.versionName)
            InfoLine("Instalada", formatDate(app.installedAt))
            if (hasUsage) {
                InfoLine("Último uso", if (app.lastUsed > 0L) relativeAge(app.lastUsed) else "Sin registro")
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                SheetAction(Icons.Rounded.OpenInNew, "Abrir", Modifier.weight(1f), enabled = canOpen) {
                    val launch = ctx.packageManager.getLaunchIntentForPackage(app.packageName)
                    if (launch != null) {
                        try {
                            ctx.startActivity(launch)
                        } catch (e: Exception) {
                            Toast.makeText(ctx, "No se pudo abrir la app", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                SheetAction(Icons.Rounded.SettingsIcon, "Ajustes de la app", Modifier.weight(1f)) {
                    try {
                        ctx.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + app.packageName),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "No se pudo abrir los ajustes", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onUninstall,
                enabled = !app.isSystem,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
            ) {
                Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (app.isSystem) "App del sistema" else "Desinstalar")
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Para vaciar solo la caché o los datos, entra a Ajustes de la app y luego a Almacenamiento.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun BreakdownLine(color: Color, label: String, bytes: Long) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(10.dp))
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(formatBytes(bytes), style = MaterialTheme.typography.bodyMedium)
    }
}
