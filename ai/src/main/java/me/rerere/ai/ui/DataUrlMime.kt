package me.rerere.ai.ui

fun extractMimeTypeFromDataUrl(url: String, fallback: String = "image/jpeg"): String {
    val trimmed = url.trim()
    if (trimmed.startsWith("data:", ignoreCase = true)) {
        val afterData = trimmed.substring(5)
        val semiIndex = afterData.indexOf(';')
        val commaIndex = afterData.indexOf(',')
        val endIndex = when {
            semiIndex >= 0 && commaIndex >= 0 -> minOf(semiIndex, commaIndex)
            semiIndex >= 0 -> semiIndex
            commaIndex >= 0 -> commaIndex
            else -> -1
        }
        if (endIndex > 0) {
            val mime = afterData.substring(0, endIndex).trim().lowercase()
            if (mime.contains('/')) return mime
        }
    }
    return fallback.ifBlank { "image/jpeg" }
}
