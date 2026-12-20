package com.libera.espacio.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Category as CategoryIcon
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.libera.espacio.data.Category
import com.libera.espacio.data.StorageVolumeInfo

/** Cada tipo de archivo tiene su color; se repite en el anillo, las barras y las miniaturas. */
object Palette {
    val apps = Color(0xFF8B5CF6)
    val appData = Color(0xFF3B82F6)
    val appCache = Color(0xFFF59E0B)
    val system = Color(0xFF6B7280)

    fun of(c: Category): Color = when (c) {
        Category.VIDEOS -> Color(0xFFF97316)
        Category.IMAGES -> Color(0xFF3B82F6)
        Category.AUDIO -> Color(0xFFEC4899)
        Category.DOCS -> Color(0xFFEAB308)
        Category.ARCHIVES -> Color(0xFF84CC16)
        Category.APKS -> Color(0xFFEF4444)
        Category.OTHER -> Color(0xFF94A3B8)
    }
}

fun categoryIcon(c: Category): ImageVector = when (c) {
    Category.VIDEOS -> Icons.Rounded.Videocam
    Category.IMAGES -> Icons.Rounded.Image
    Category.AUDIO -> Icons.Rounded.MusicNote
    Category.DOCS -> Icons.Rounded.Description
    Category.ARCHIVES -> Icons.Rounded.Archive
    Category.APKS -> Icons.Rounded.Android
    Category.OTHER -> Icons.Rounded.CategoryIcon
}

fun volumeIcon(v: StorageVolumeInfo): ImageVector =
    if (v.isPrimary) Icons.Rounded.PhoneAndroid else Icons.Rounded.SdCard
