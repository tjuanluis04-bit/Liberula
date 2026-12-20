package com.libera.espacio.data

import java.util.Locale

object FileTypes {

    private val videos = hashSetOf(
        "mp4", "mkv", "avi", "mov", "webm", "3gp", "3gpp", "flv", "wmv", "m4v",
        "mpg", "mpeg", "vob", "ogv", "mts", "m2ts",
    )
    private val images = hashSetOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif", "dng",
        "raw", "cr2", "nef", "arw", "tif", "tiff", "svg", "ico",
    )
    private val audio = hashSetOf(
        "mp3", "wav", "flac", "aac", "m4a", "ogg", "oga", "opus", "amr", "wma",
        "mid", "midi", "m4b", "3ga", "ac3",
    )
    private val docs = hashSetOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf",
        "odt", "ods", "odp", "epub", "mobi", "azw3", "html", "htm", "xml", "json", "md", "log",
    )
    private val archives = hashSetOf("zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "iso")
    private val apks = hashSetOf("apk", "xapk", "apks", "apkm", "aab", "obb")

    fun categorize(name: String): Category {
        val dot = name.lastIndexOf('.')
        if (dot <= 0 || dot == name.length - 1) return Category.OTHER
        val ext = name.substring(dot + 1).lowercase(Locale.ROOT)
        return when {
            ext in videos -> Category.VIDEOS
            ext in images -> Category.IMAGES
            ext in audio -> Category.AUDIO
            ext in docs -> Category.DOCS
            ext in archives -> Category.ARCHIVES
            ext in apks -> Category.APKS
            else -> Category.OTHER
        }
    }
}
