package com.libera.espacio.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.libera.espacio.data.StorageVolumeInfo
import com.libera.espacio.data.Volumes

class StorageWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val vols: List<StorageVolumeInfo> = try {
            Volumes.detect(context)
        } catch (e: Exception) {
            emptyList()
        }
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(
                id,
                StorageWidget.build(context, appWidgetManager.getAppWidgetOptions(id), vols),
            )
        }
    }

    /** Se llama al redimensionar el widget: cambia entre el diseño compacto y el ancho. */
    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        val vols: List<StorageVolumeInfo> = try {
            Volumes.detect(context)
        } catch (e: Exception) {
            emptyList()
        }
        appWidgetManager.updateAppWidget(appWidgetId, StorageWidget.build(context, newOptions, vols))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            StorageWidget.updateAll(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.libera.espacio.widget.REFRESH"
    }
}
