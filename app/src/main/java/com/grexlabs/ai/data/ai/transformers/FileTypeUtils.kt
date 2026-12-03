package com.grexlabs.ai.data.ai.transformers

private val archiveExtensions = setOf(
    "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "iso",
)

private val archiveMimes = setOf(
    "application/zip",
    "application/x-rar-compressed",
    "application/x-7z-compressed",
    "application/x-tar",
    "application/gzip",
    "application/x-gzip",
    "application/x-bzip2",
    "application/x-xz",
    "application/zstd",
    "application/x-iso9660-image",
)

fun isArchiveOrBinaryFile(fileName: String?, mime: String?): Boolean {
    val normalizedMime = mime?.lowercase()?.substringBefore(';')?.trim()
    if (normalizedMime != null && normalizedMime in archiveMimes) return true
    val extension = fileName
        ?.substringAfterLast('.', missingDelimiterValue = "")
        ?.lowercase()
        ?.takeIf { it.isNotEmpty() }
    if (extension != null && extension in archiveExtensions) return true
    if (normalizedMime != null && !normalizedMime.startsWith("text/") &&
        normalizedMime !in setOf(
            "application/json",
            "application/xml",
            "application/x-yaml",
            "application/yaml",
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        )
    ) {
        return false
    }
    return false
}
