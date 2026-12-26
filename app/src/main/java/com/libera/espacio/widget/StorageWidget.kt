package com.libera.espacio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.libera.espacio.MainActivity
import com.libera.espacio.R
import com.libera.espacio.data.StorageVolumeInfo
import com.libera.espacio.data.Volumes
import com.libera.espacio.data.formatBytes
import kotlin.math.roundToInt

/**
 * Widget de pantalla de inicio con el espacio libre de la memoria interna y, si hay, de la tarjeta SD.
 * Usa RemoteViews clásicos: no necesita librerías extra y funciona sin haber dado acceso a los archivos.
 */
object StorageWidget {

    /** Por debajo de este ancho (en dp) se usa el diseño compacto de 2 celdas. */
    private const val COMPACT_BELOW_DP = 220

    private val TRACK = Color.parseColor("#33FFFFFF")
    private val SD_COLOR = Color.parseColor("#7DD3FC")
    private val OK_COLOR = Color.parseColor("#5EEAD4")
    private val WARN_COLOR = Color.parseColor("#FFC857")
    private val FULL_COLOR = Color.parseColor("#FF8A91")

    fun updateAll(context: Context, volumes: List<StorageVolumeInfo>? = null) {
        try {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, StorageWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val vols = volumes ?: Volumes.detect(context)
            for (id in ids) {
                mgr.updateAppWidget(id, build(context, mgr.getAppWidgetOptions(id), vols))
            }
        } catch (e: Exception) {
            // si el sistema rechaza la actualización, el widget conserva lo último que mostró
        }
    }

    fun widgetCount(context: Context): Int {
        return try {
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, StorageWidgetProvider::class.java))
                .size
        } catch (e: Exception) {
            0
        }
    }

    /** Le pide al launcher que agregue el widget. Devuelve false si el launcher no lo permite. */
    fun requestPin(context: Context): Boolean {
        return try {
            val mgr = AppWidgetManager.getInstance(context)
            if (!mgr.isRequestPinAppWidgetSupported) {
                false
            } else {
                mgr.requestPinAppWidget(
                    ComponentName(context, StorageWidgetProvider::class.java),
                    null,
                    null,
                )
            }
        } catch (e: Exception) {
            false
        }
    }

    fun build(context: Context, options: Bundle?, volumes: List<StorageVolumeInfo>): RemoteViews {
        val minWidthDp = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
        val compact = minWidthDp < COMPACT_BELOW_DP
        val layout = if (compact) R.layout.widget_storage_compact else R.layout.widget_storage_wide
        val views = RemoteViews(context.packageName, layout)

        views.setOnClickPendingIntent(android.R.id.background, openAppIntent(context))
        views.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent(context))

        val internal = volumes.firstOrNull { it.isPrimary } ?: volumes.firstOrNull()
        if (internal == null || internal.total <= 0L) {
            views.setTextViewText(R.id.widget_free, context.getString(R.string.widget_no_data))
            views.setTextViewText(R.id.widget_percent, "")
            return views
        }
        val sd = volumes.firstOrNull { it.id != internal.id && it.total > 0L }

        val usedFrac = (internal.used.toFloat() / internal.total.toFloat()).coerceIn(0f, 1f)
        val sdFrac: Float? = if (sd != null) {
            (sd.used.toFloat() / sd.total.toFloat()).coerceIn(0f, 1f)
        } else {
            null
        }
        val dual = sdFrac != null
        val levelColor = levelColor(usedFrac)
        val percent = (usedFrac * 100f).roundToInt()

        // Anillo: en la memoria interna el color avisa qué tan llena está; la SD va en un anillo interior.
        val ringDp = if (compact) 68 else 84
        val px = (ringDp * context.resources.displayMetrics.density).roundToInt().coerceIn(96, 480)
        views.setImageViewBitmap(R.id.widget_ring, ringBitmap(px, usedFrac, levelColor, sdFrac))
        views.setContentDescription(
            R.id.widget_ring,
            "Memoria interna: $percent% usada, " + formatBytes(internal.free) + " libres",
        )

        val percentSize = if (compact) 14f else if (dual) 13f else 16f
        views.setTextViewText(R.id.widget_percent, "$percent%")
        views.setTextViewTextSize(R.id.widget_percent, TypedValue.COMPLEX_UNIT_SP, percentSize)

        views.setTextViewText(R.id.widget_free, bigUnit(formatBytes(internal.free), " libres"))

        if (!compact) {
            views.setTextViewText(
                R.id.widget_title,
                dotted(context.getString(R.string.widget_internal), levelColor),
            )
            views.setTextViewText(
                R.id.widget_detail,
                "usados " + formatBytes(internal.used) + " de " + formatBytes(internal.total),
            )
            if (sd != null) {
                views.setViewVisibility(R.id.widget_sd_text, View.VISIBLE)
                views.setTextViewText(
                    R.id.widget_sd_text,
                    dotted("SD " + formatBytes(sd.free) + " libres", SD_COLOR),
                )
            } else {
                views.setViewVisibility(R.id.widget_sd_text, View.GONE)
            }
        }
        return views
    }

    private fun levelColor(usedFrac: Float): Int = when {
        usedFrac >= 0.90f -> FULL_COLOR
        usedFrac >= 0.75f -> WARN_COLOR
        else -> OK_COLOR
    }

    /** Número grande con la unidad más chica al lado, para leerlo de un vistazo. */
    private fun bigUnit(value: String, unit: String): CharSequence {
        val s = SpannableString(value + unit)
        s.setSpan(RelativeSizeSpan(0.55f), value.length, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }

    /** Texto con un punto de color al inicio que enlaza la línea con su anillo. */
    private fun dotted(label: String, color: Int): CharSequence {
        val s = SpannableString("● " + label)
        s.setSpan(ForegroundColorSpan(color), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }

    private fun ringBitmap(px: Int, usedFrac: Float, color: Int, sdFrac: Float?): Bitmap {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        val stroke = px * (if (sdFrac != null) 0.085f else 0.115f)
        paint.strokeWidth = stroke
        drawRing(canvas, paint, px, stroke / 2f, usedFrac, color)
        if (sdFrac != null) {
            drawRing(canvas, paint, px, stroke / 2f + stroke * 1.6f, sdFrac, SD_COLOR)
        }
        return bmp
    }

    private fun drawRing(canvas: Canvas, paint: Paint, px: Int, inset: Float, frac: Float, color: Int) {
        val rect = RectF(inset, inset, px - inset, px - inset)
        paint.color = TRACK
        canvas.drawArc(rect, 0f, 360f, false, paint)
        val sweep = 360f * frac.coerceIn(0f, 1f)
        if (sweep > 1f) {
            paint.color = color
            canvas.drawArc(rect, -90f, sweep, false, paint)
        }
    }

    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun refreshIntent(context: Context): PendingIntent {
        val intent = Intent(context, StorageWidgetProvider::class.java)
            .setAction(StorageWidgetProvider.ACTION_REFRESH)
        return PendingIntent.getBroadcast(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
