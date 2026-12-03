package com.grexlabs.ai.ui.components.ai

import android.content.Context
import android.net.Uri
import me.rerere.ai.ui.UIMessagePart
import com.grexlabs.ai.data.files.FileUtils.getFileNameFromUri
import com.grexlabs.ai.data.repository.ChatAttachmentManager

private const val PDF_MIME_TYPE = "application/pdf"

/**
 * Extensions the Android MIME database does not know (or reports as generic) but that
 * we still support as media attachments.
 */
private val knownAudioExtensions = setOf(
    "mp3", "m4a", "aac", "ogg", "oga", "opus", "wav", "wave", "flac", "amr", "3ga",
    "aif", "aiff", "aifc", "mid", "midi", "mka", "m4b", "aac2", "weba",
)

private val knownVideoExtensions = setOf(
    "mp4", "m4v", "mkv", "mov", "avi", "webm", "3gp", "3g2", "ts", "m2ts", "flv", "wmv",
)

private val knownDocumentExtensions = setOf(
    "pdf", "txt", "md", "markdown", "csv", "json", "xml", "html", "htm", "log", "rtf",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "epub",
)

/**
 * Resolves the MIME type of a picked file. The system MIME database is used first and
 * a small extension table covers the formats it does not know (for example Audacity
 * projects or unusual audio containers).
 */
internal fun Context.resolvePickedFileMimeType(uri: Uri, fileName: String): String {
    val fromResolver = contentResolver.getType(uri).orEmpty()
    if (fromResolver.isNotBlank() && fromResolver != "application/octet-stream") {
        return fromResolver
    }
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when {
        extension in knownAudioExtensions -> "audio/*"
        extension in knownVideoExtensions -> "video/*"
        extension in knownDocumentExtensions -> {
            android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(extension)
                ?: "text/plain"
        }
        extension == "abb" -> "application/x-audacity-project"
        else -> fromResolver.ifBlank { "application/octet-stream" }
    }
}

internal data class ImportedPickerFiles(
    val imageUris: List<Uri>,
    val documents: List<UIMessagePart.Document>,
    val mediaParts: List<UIMessagePart> = emptyList(),
    val unsupportedFileNames: List<String>,
    val failedFileNames: List<String>,
)

private data class PendingDocumentImport(
    val sourceUri: Uri,
    val fileName: String,
    val mimeType: String,
)

internal suspend fun Context.prepareImportedPickerFiles(
    selectedUris: List<Uri>,
    isWorkspaceEnabled: Boolean,
): ImportedPickerFiles {
    val imageUris = mutableListOf<Uri>()
    val documentsToImport = mutableListOf<PendingDocumentImport>()
    val unsupportedFileNames = mutableListOf<String>()

    val audioUris = mutableListOf<Uri>()
    val videoUris = mutableListOf<Uri>()

    selectedUris.forEach { uri ->
        val fileName = getFileNameFromUri(uri) ?: "file"
        val mimeType = resolvePickedFileMimeType(uri, fileName)
        val isNativelySupported =
            mimeType.startsWith("image/") ||
                mimeType.startsWith("text/") ||
                mimeType.startsWith("audio/") ||
                mimeType.startsWith("video/") ||
                mimeType == PDF_MIME_TYPE ||
                mimeType == "application/x-audacity-project"

        if (!isWorkspaceEnabled && !isNativelySupported) {
            unsupportedFileNames.add(fileName)
            return@forEach
        }

        when {
            mimeType.startsWith("image/") -> imageUris.add(uri)
            mimeType.startsWith("audio/") -> audioUris.add(uri)
            mimeType.startsWith("video/") -> videoUris.add(uri)
            else -> documentsToImport.add(
                PendingDocumentImport(
                    sourceUri = uri,
                    fileName = fileName,
                    mimeType = mimeType.ifEmpty { "application/octet-stream" }
                )
            )
        }
    }

    val importedImages = if (imageUris.isNotEmpty()) {
        ChatAttachmentManager.importChatFiles(imageUris)
    } else {
        emptyList()
    }

    val importedAudio = audioUris.mapNotNull { audioUri ->
        ChatAttachmentManager.importChatFile(
            uri = audioUri,
            fileNameHint = getFileNameFromUri(audioUri) ?: "audio",
            mimeHint = resolvePickedFileMimeType(audioUri, getFileNameFromUri(audioUri) ?: "audio"),
        )?.uri?.let { localUri ->
            UIMessagePart.Audio(url = localUri.toString())
        }
    }

    val importedVideo = videoUris.mapNotNull { videoUri ->
        ChatAttachmentManager.importChatFile(
            uri = videoUri,
            fileNameHint = getFileNameFromUri(videoUri) ?: "video",
            mimeHint = resolvePickedFileMimeType(videoUri, getFileNameFromUri(videoUri) ?: "video"),
        )?.uri?.let { localUri ->
            UIMessagePart.Video(url = localUri.toString())
        }
    }

    val importedDocuments = mutableListOf<UIMessagePart.Document>()
    val failedFileNames = mutableListOf<String>()
    documentsToImport.forEach { document ->
        val localUri = ChatAttachmentManager.importChatFile(
            uri = document.sourceUri,
            fileNameHint = document.fileName,
            mimeHint = document.mimeType,
        )?.uri
        if (localUri == null) {
            failedFileNames.add(document.fileName)
            return@forEach
        }

        importedDocuments.add(
            UIMessagePart.Document(
                url = localUri.toString(),
                fileName = document.fileName,
                mime = document.mimeType
            )
        )
    }

    return ImportedPickerFiles(
        imageUris = importedImages,
        documents = importedDocuments,
        mediaParts = importedAudio + importedVideo,
        unsupportedFileNames = unsupportedFileNames,
        failedFileNames = failedFileNames,
    )
}
