package com.libera.espacio.data

import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Unidades decimales (1 GB = 1000 MB), igual que muestra Android en Ajustes. */
fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    if (bytes < 1000L) return "$bytes B"
    val units = arrayOf("KB", "MB", "GB", "TB", "PB")
    var v = bytes.toDouble()
    var i = -1
    while (v >= 999.5 && i < units.size - 1) {
        v /= 1000.0
        i++
    }
    val text = when {
        v >= 99.5 -> String.format(Locale.getDefault(), "%.0f", v)
        v >= 9.95 -> String.format(Locale.getDefault(), "%.1f", v)
        else -> String.format(Locale.getDefault(), "%.2f", v)
    }
    return "$text ${units[i]}"
}

fun formatDate(ms: Long): String =
    DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))

fun daysSince(ms: Long, now: Long = System.currentTimeMillis()): Long =
    ((now - ms) / 86_400_000L).coerceAtLeast(0L)

fun relativeAge(ms: Long, now: Long = System.currentTimeMillis()): String {
    val days = daysSince(ms, now)
    return when {
        days < 1L -> "hoy"
        days == 1L -> "ayer"
        days < 30L -> "hace $days días"
        days < 365L -> {
            val m = days / 30L
            if (m == 1L) "hace 1 mes" else "hace $m meses"
        }
        else -> {
            val y = days / 365L
            if (y == 1L) "hace 1 año" else "hace $y años"
        }
    }
}
