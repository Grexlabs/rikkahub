package com.grexlabs.ai.utils

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toFile
import androidx.core.net.toUri
import com.grexlabs.ai.R
import com.grexlabs.ai.data.ai.tools.local.LocalToolOption
import com.grexlabs.ai.data.datastore.FontAxis
import com.grexlabs.ai.data.datastore.FontFeature
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.datastore.findModelById
import com.grexlabs.ai.data.db.dao.ChatEpisodeDAO
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.AssistantMemory
import com.grexlabs.ai.data.model.Avatar
import com.grexlabs.ai.data.model.CharacterCardV2
import com.grexlabs.ai.data.model.CharacterCardV2Data
import com.grexlabs.ai.data.model.ChubCharacterV2
import com.grexlabs.ai.data.model.Lorebook
import com.grexlabs.ai.data.model.LorebookEntry
import com.grexlabs.ai.data.model.LorebookExport
import com.grexlabs.ai.data.model.ModeAttachment
import com.grexlabs.ai.data.model.ModeAttachmentType
import com.grexlabs.ai.data.model.SillyTavernWorldInfo
import com.grexlabs.ai.data.model.Skill
import com.grexlabs.ai.data.model.SkillExport
import com.grexlabs.ai.data.model.TavernCharacterBook
import com.grexlabs.ai.data.model.TavernCharacterBookEntry
import com.grexlabs.ai.data.model.toLorebook
import com.grexlabs.ai.data.model.toSillyTavernWorldInfo
import com.grexlabs.ai.data.model.toTavernCharacterBook
import com.grexlabs.ai.data.repository.MemoryRepository
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URLDecoder
import java.util.Locale
import java.util.zip.Inflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import me.rerere.common.http.urlDecode
import me.rerere.common.platform.PlatformHttpClient
import me.rerere.common.platform.PlatformHttpRequest
import me.rerere.locallm.LiteRtRuntime
import okio.Buffer
import okio.buffer
import okio.sink
import okio.source
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.context.GlobalContext

private const val TAG = "PortedUtils"

enum class BidiDirection {
    Ltr,
    Rtl,
}

fun resolveBidiDirection(
    text: CharSequence,
    fallbackLocale: Locale = Locale.getDefault(),
): BidiDirection {
    var index = 0
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        when (Character.getDirectionality(codePoint)) {
            Character.DIRECTIONALITY_LEFT_TO_RIGHT,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_EMBEDDING,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_OVERRIDE,
            Character.DIRECTIONALITY_LEFT_TO_RIGHT_ISOLATE -> return BidiDirection.Ltr

            Character.DIRECTIONALITY_RIGHT_TO_LEFT,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_EMBEDDING,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_OVERRIDE,
            Character.DIRECTIONALITY_RIGHT_TO_LEFT_ISOLATE -> return BidiDirection.Rtl
        }
        index += Character.charCount(codePoint)
    }
    return if (fallbackLocale.isRtlLanguage()) BidiDirection.Rtl else BidiDirection.Ltr
}

fun Locale.isRtlLanguage(): Boolean {
    return language.lowercase(Locale.ROOT) in RTL_LANGUAGE_CODES
}

fun BidiDirection.toHtmlDir(): String = if (this == BidiDirection.Rtl) "rtl" else "ltr"

private val RTL_LANGUAGE_CODES = setOf(
    "ar",
    "fa",
    "he",
    "ps",
    "sd",
    "ug",
    "ur",
    "yi",
)



fun Context.appLocale(): Locale = resources.configuration.primaryLocale()

fun currentAppLocale(): Locale {
    return runCatching { GlobalContext.get().get<Context>().appLocale() }
        .getOrElse { Locale.getDefault() }
}

fun Locale.localizedDisplayLanguage(displayLocale: Locale = currentAppLocale()): String {
    return getDisplayLanguage(displayLocale).ifBlank { displayLanguage }
}

private fun Configuration.primaryLocale(): Locale {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        locales[0] ?: Locale.getDefault()
    } else {
        @Suppress("DEPRECATION")
        locale ?: Locale.getDefault()
    }
}



fun Throwable.toLocalInferenceUserMessage(context: Context): String? {
    val memoryError = generateSequence(this) { current ->
        current.cause?.takeUnless { it === current }
    }.filterIsInstance<LiteRtRuntime.InsufficientMemoryException>().firstOrNull()

    return memoryError?.info?.let { info ->
        context.getString(
            R.string.local_llm_insufficient_memory_format,
            info.requiredMb,
            info.modelMb,
            info.availableMb,
        )
    } ?: message
}



enum class OwnedFileDirectory(
    val folderName: String,
) {
    AVATAR("avatars"),
    ASSISTANT_BACKGROUND("assistant_backgrounds"),
    LOREBOOK_COVER("lorebook_covers"),
    LOREBOOK_ATTACHMENT("lorebook_attachments"),
}

suspend fun Context.importOwnedFile(
    sourceUri: Uri,
    directory: OwnedFileDirectory,
    fileNameHint: String? = null,
    mimeHint: String? = null,
): Uri? = withContext(Dispatchers.IO) {
    val inputStream = openOwnedUriInputStream(sourceUri) ?: return@withContext null
    val originalName = fileNameHint ?: getFileNameFromUri(sourceUri)
    val mimeType = mimeHint ?: getFileMimeType(sourceUri)
    val targetDir = getOwnedDirectory(directory)
    val targetFile = targetDir.resolve(buildOwnedFileName(originalName, mimeType))
    inputStream.use { input ->
        targetFile.sink().buffer().outputStream().use { output ->
            input.copyTo(output)
        }
    }
    targetFile.toUri()
}

suspend fun Context.importOwnedFiles(
    uris: List<Uri>,
    directory: OwnedFileDirectory,
): List<Uri> = withContext(Dispatchers.IO) {
    uris.mapNotNull { uri ->
        importOwnedFile(
            sourceUri = uri,
            directory = directory,
        )
    }
}

suspend fun Context.deleteOwnedFileIfPresent(
    uri: Uri,
    directory: OwnedFileDirectory,
): Boolean = withContext(Dispatchers.IO) {
    val file = resolveOwnedFile(uri) ?: return@withContext false
    val canonicalDirectory = getOwnedDirectory(directory).canonicalFile
    val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return@withContext false
    val directoryPath = canonicalDirectory.path
    val filePath = canonicalFile.path
    if (filePath != directoryPath && !filePath.startsWith(directoryPath + File.separator)) {
        return@withContext false
    }
    canonicalFile.delete()
}

fun Context.getOwnedDirectory(directory: OwnedFileDirectory): File {
    return filesDir.resolve(directory.folderName).apply { mkdirs() }
}

fun Context.resolveOwnedFile(uri: Uri): File? {
    return when (uri.scheme) {
        "file" -> runCatching { uri.toFile() }.getOrNull()
        "content" -> resolveAppOwnedFileProviderFile(
            authority = uri.authority,
            encodedPath = uri.encodedPath,
            expectedAuthority = "$packageName.fileprovider",
            cacheDir = cacheDir,
            filesDir = filesDir,
            externalFilesDir = getExternalFilesDir(null),
        )

        else -> null
    }
}

private fun buildOwnedFileName(
    originalName: String?,
    mimeType: String?,
): String {
    val extension = originalName
        ?.substringAfterLast('.', "")
        ?.takeIf { it.isNotBlank() && it != originalName }
        ?.lowercase()
        ?: mimeType
            ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.takeIf { it.isNotBlank() }
            ?.lowercase()
    val safeBaseName = sanitizeOwnedBaseName(originalName?.substringBeforeLast('.', originalName))
    return buildString {
        append(safeBaseName)
        append('-')
        append(Uuid.random())
        extension?.let {
            append('.')
            append(it)
        }
    }
}

private fun sanitizeOwnedBaseName(rawName: String?): String {
    val cleaned = rawName
        ?.replace(Regex("[^A-Za-z0-9._-]+"), "-")
        ?.trim('-', '.', '_')
        ?.take(48)
    return cleaned?.takeIf { it.isNotBlank() } ?: "file"
}



/**
 * PlayStore utility functions
 */
object PlayStoreUtil {
    
    /**
     * Check if the app was installed from Google Play Store
     * 
     * @param context The application context
     * @return true if the app was installed from Play Store, false otherwise
     */
    fun isInstalledFromPlayStore(context: Context): Boolean {
        return try {
            val installer = getInstallerPackageName(context)
            installer == "com.android.vending"
        } catch (e: Exception) {
            false
        }
    }
    
    /**
     * Get the installer package name
     * 
     * @param context The application context
     * @return The installer package name, or null if unknown
     */
    fun getInstallerPackageName(context: Context): String? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Android API 30+
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                // Android API < 30
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
        } catch (e: Exception) {
            null
        }
    }
}



/**
 * Utility for checking and mapping feature permissions.
 * Used to ensure required permissions are requested after backup import.
 */
object PermissionChecker {
    data class MissingFeatureAccess(
        val runtimePermissions: List<String> = emptyList(),
        val specialAccesses: List<SpecialAccess> = emptyList()
    ) {
        val isEmpty: Boolean
            get() = runtimePermissions.isEmpty() && specialAccesses.isEmpty()
    }

    enum class SpecialAccess(val description: String) {
        NotificationListener("Read device notifications (for notification-reading tools)")
    }

    /**
     * Permission requirements for different features
     */
    enum class FeaturePermission(val permissions: List<String>, val description: String) {
        NOTIFICATIONS(
            buildList {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            "Notifications for notification tools"
        ),
        LOCATION(
            listOf(Manifest.permission.ACCESS_COARSE_LOCATION),
            "Location for {{location}} placeholder"
        ),
        FINE_LOCATION(
            listOf(Manifest.permission.ACCESS_FINE_LOCATION),
            "Precise location"
        )
    }

    /**
     * Check which runtime permissions and special accesses are missing for the given assistants.
     */
    fun getMissingFeatureAccess(context: Context, assistants: List<Assistant>): MissingFeatureAccess {
        val requiredPermissions = mutableSetOf<String>()
        val specialAccesses = mutableSetOf<SpecialAccess>()

        for (assistant in assistants) {
            if (assistant.localTools.contains(LocalToolOption.Notifications)) {
                requiredPermissions.addAll(FeaturePermission.NOTIFICATIONS.permissions)
                if (!hasNotificationListenerAccess(context)) {
                    specialAccesses.add(SpecialAccess.NotificationListener)
                }
            }

            val locationPlaceholderPattern = "\\{\\{?location\\}?\\}".toRegex(RegexOption.IGNORE_CASE)
            val textsToCheck = buildList {
                add(assistant.systemPrompt)
                add(assistant.messageTemplate)
                addAll(assistant.quickMessages.map { it.content })
            }

            if (textsToCheck.any { locationPlaceholderPattern.containsMatchIn(it) }) {
                requiredPermissions.addAll(FeaturePermission.LOCATION.permissions)
            }
        }

        val missingPermissions = requiredPermissions.filter { permission ->
            ActivityCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }

        return MissingFeatureAccess(
            runtimePermissions = missingPermissions,
            specialAccesses = specialAccesses.toList()
        )
    }

    /**
     * Check missing access specifically for notification tool onboarding.
     */
    fun getMissingNotificationAccess(context: Context): MissingFeatureAccess {
        val runtimePermissions = FeaturePermission.NOTIFICATIONS.permissions.filter { permission ->
            ActivityCompat.checkSelfPermission(context, permission) != PackageManager.PERMISSION_GRANTED
        }
        val specialAccesses = buildList {
            if (!hasNotificationListenerAccess(context)) {
                add(SpecialAccess.NotificationListener)
            }
        }

        return MissingFeatureAccess(
            runtimePermissions = runtimePermissions,
            specialAccesses = specialAccesses
        )
    }

    /**
     * Check which permissions are missing for the given assistants.
     * @return List of permission strings that need to be requested
     */
    fun getMissingPermissions(context: Context, assistants: List<Assistant>): List<String> {
        return getMissingFeatureAccess(context, assistants).runtimePermissions
    }

    /**
     * Check if a specific permission is granted.
     */
    fun isPermissionGranted(context: Context, permission: String): Boolean {
        return ActivityCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Check if location permission is granted (either coarse or fine).
     */
    fun hasLocationPermission(context: Context): Boolean {
        return isPermissionGranted(context, Manifest.permission.ACCESS_COARSE_LOCATION) ||
               isPermissionGranted(context, Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasNotificationListenerAccess(context: Context): Boolean {
        return NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }

    fun createSpecialAccessIntent(access: SpecialAccess): Intent {
        return when (access) {
            SpecialAccess.NotificationListener -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        }
    }

    /**
     * Get human-readable descriptions for a list of permissions.
     */
    fun getPermissionDescriptions(permissions: List<String>): List<String> {
        return permissions.mapNotNull { permission ->
            when (permission) {
                Manifest.permission.POST_NOTIFICATIONS -> "Send notifications (for notification tools)"
                Manifest.permission.ACCESS_COARSE_LOCATION -> "Approximate location (for {{location}} placeholder)"
                Manifest.permission.ACCESS_FINE_LOCATION -> "Precise location"
                Manifest.permission.CAMERA -> "Camera access"
                else -> null
            }
        }
    }

    fun getFeatureAccessDescriptions(access: MissingFeatureAccess): List<String> {
        return buildList {
            addAll(getPermissionDescriptions(access.runtimePermissions))
            addAll(access.specialAccesses.map { it.description })
        }
    }
}



/**
 * Embedded attachment for export - contains base64 encoded file content.
 */
@Serializable
data class EmbeddedAttachment(
    val type: ModeAttachmentType,
    val fileName: String,
    val mime: String,
    val content: String  // Base64 encoded file content
)

/**
 * Lorebook entry with embedded attachments for export.
 */
@Serializable  
data class LorebookEntryExport(
    val entry: LorebookEntry,
    val embeddedAttachments: List<EmbeddedAttachment> = emptyList()
)

/**
 * LastChat export format with embedded attachments.
 */
@Serializable
data class LorebookExportV2(
    val version: Int = 2,
    val format: String = "lastchat",
    val lorebook: Lorebook,
    val entryAttachments: Map<String, List<EmbeddedAttachment>> = emptyMap()  // entry id -> attachments
)

/**
 * Utility for importing and exporting lorebooks.
 * Supports LastChat format, Tavern CharacterBook format, and SillyTavern World Info format.
 */
object LorebookExportImport {
    
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }
    
    /**
     * Export a lorebook to LastChat JSON format with embedded attachments.
     */
    fun exportToLastChatFormat(lorebook: Lorebook, context: Context? = null): String {
        // If context is provided, embed attachments as base64
        val entryAttachments = if (context != null) {
            lorebook.entries.associate { entry ->
                entry.id.toString() to entry.attachments.mapNotNull { attachment ->
                    embedAttachment(context, attachment)
                }
            }.filterValues { it.isNotEmpty() }
        } else {
            emptyMap()
        }
        
        if (entryAttachments.isNotEmpty()) {
            // Use V2 format with embedded attachments
            val export = LorebookExportV2(
                version = 2,
                format = "lastchat",
                lorebook = lorebook,
                entryAttachments = entryAttachments
            )
            return json.encodeToString(LorebookExportV2.serializer(), export)
        }
        
        // Fallback to V1 format (no attachments or no context)
        val export = LorebookExport(
            version = 1,
            format = "lastchat",
            lorebook = lorebook
        )
        return json.encodeToString(LorebookExport.serializer(), export)
    }
    
    /**
     * Embed an attachment as base64.
     */
    private fun embedAttachment(context: Context, attachment: ModeAttachment): EmbeddedAttachment? {
        return try {
            val uri = Uri.parse(attachment.url)
            val bytes = when {
                attachment.url.startsWith("file://") -> {
                    val file = File(uri.path ?: return null)
                    if (file.exists()) {
                        file.source().buffer().use { source ->
                            source.readByteArray()
                        }
                    } else {
                        return null
                    }
                }
                attachment.url.startsWith("content://") -> {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.source().buffer().use { source ->
                            source.readByteArray()
                        }
                    } ?: return null
                }
                else -> return null
            }
            
            EmbeddedAttachment(
                type = attachment.type,
                fileName = attachment.fileName,
                mime = attachment.mime,
                content = base64Encode(bytes)
            )
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Export a lorebook to Tavern CharacterBook format.
     * Note: Attachments are not supported in Tavern format.
     */
    fun exportToTavernFormat(lorebook: Lorebook): String {
        val tavernBook = lorebook.toTavernCharacterBook()
        return json.encodeToString(TavernCharacterBook.serializer(), tavernBook)
    }
    
    /**
     * Export a lorebook to SillyTavern World Info format.
     * Note: Attachments are not supported in SillyTavern format.
     */
    fun exportToSillyTavernFormat(lorebook: Lorebook): String {
        val worldInfo = lorebook.toSillyTavernWorldInfo()
        return json.encodeToString(SillyTavernWorldInfo.serializer(), worldInfo)
    }
    
    /**
     * Result of importing a lorebook.
     */
    sealed class ImportResult {
        data class Success(val lorebook: Lorebook, val format: String) : ImportResult()
        data class Error(val message: String) : ImportResult()
    }
    
    /**
     * Import a lorebook from a JSON string.
     * Auto-detects format (LastChat V1/V2, Tavern, or SillyTavern).
     */
    fun importFromJson(jsonString: String, context: Context? = null): ImportResult {
        return try {
            // Try LastChat V2 format first (with embedded attachments)
            try {
                val export = json.decodeFromString(LorebookExportV2.serializer(), jsonString)
                if (export.format == "lastchat" && export.version >= 2) {
                    val lorebook = if (context != null && export.entryAttachments.isNotEmpty()) {
                        restoreAttachments(context, export.lorebook, export.entryAttachments)
                    } else {
                        export.lorebook
                    }
                    return ImportResult.Success(lorebook, "lastchat")
                }
            } catch (e: Exception) {
                // Not V2 format
            }
            
            // Try LastChat V1 format
            try {
                val export = json.decodeFromString(LorebookExport.serializer(), jsonString)
                return ImportResult.Success(export.lorebook, "lastchat")
            } catch (e: Exception) {
                // Not LastChat format, try others
            }
            
            // Try SillyTavern World Info format (entries is an object/map)
            try {
                val worldInfo = json.decodeFromString(SillyTavernWorldInfo.serializer(), jsonString)
                // Check if it has entries (map format indicates SillyTavern)
                if (worldInfo.entries.isNotEmpty()) {
                    return ImportResult.Success(worldInfo.toLorebook(), "sillytavern")
                }
            } catch (e: Exception) {
                // Not SillyTavern format
            }
            
            // Try Tavern CharacterBook format (entries is an array)
            try {
                val tavernBook = json.decodeFromString(TavernCharacterBook.serializer(), jsonString)
                // Ensure it has entries or a name to be considered valid
                if (tavernBook.entries.isNotEmpty() || tavernBook.name.isNotEmpty()) {
                    return ImportResult.Success(tavernBook.toLorebook(), "tavern")
                }
            } catch (e: Exception) {
                // Not Tavern format either
            }
            
            // Try Chub.ai / Tavern V2 character format (may have nested character_book)
            try {
                val chubChar = json.decodeFromString(ChubCharacterV2.serializer(), jsonString)
                // Check for character_book in data (V2) or directly (V1)
                val characterBook = chubChar.data?.character_book ?: chubChar.character_book
                if (characterBook != null && (characterBook.entries.isNotEmpty() || characterBook.name.isNotEmpty())) {
                    val lorebook = characterBook.toLorebook().copy(
                        name = characterBook.name.ifEmpty { chubChar.data?.name ?: chubChar.name },
                        description = characterBook.description.ifEmpty { chubChar.data?.description ?: chubChar.description }
                    )
                    return ImportResult.Success(lorebook, "chub")
                }
            } catch (e: Exception) {
                // Not Chub format
            }
            
            ImportResult.Error("Unsupported lorebook format")
        } catch (e: Exception) {
            ImportResult.Error("Failed to parse lorebook: ${e.message}")
        }
    }
    
    /**
     * Restore embedded attachments to local files.
     */
    private fun restoreAttachments(
        context: Context,
        lorebook: Lorebook,
        entryAttachments: Map<String, List<EmbeddedAttachment>>
    ): Lorebook {
        val updatedEntries = lorebook.entries.map { entry ->
            val embeddedList = entryAttachments[entry.id.toString()] ?: emptyList()
            if (embeddedList.isEmpty()) {
                entry
            } else {
                val restoredAttachments = embeddedList.mapNotNull { embedded ->
                    restoreEmbeddedAttachment(context, embedded)
                }
                entry.copy(attachments = entry.attachments + restoredAttachments)
            }
        }
        return lorebook.copy(entries = updatedEntries)
    }
    
    /**
     * Restore a single embedded attachment to a local file.
     */
    private fun restoreEmbeddedAttachment(context: Context, embedded: EmbeddedAttachment): ModeAttachment? {
        return try {
            val bytes = base64Decode(embedded.content)
            val extension = embedded.fileName.substringAfterLast('.', "bin")
            val file = File(context.filesDir, "chat_files/${System.currentTimeMillis()}_${embedded.fileName}")
            file.parentFile?.mkdirs()
            file.sink().buffer().use { output ->
                output.write(bytes)
            }
            
            ModeAttachment(
                url = "file://${file.absolutePath}",
                type = embedded.type,
                fileName = embedded.fileName,
                mime = embedded.mime
            )
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Import a lorebook from a URI.
     */
    fun importFromUri(context: Context, uri: Uri): ImportResult {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Error("Could not open file")

            val content = inputStream.use { input ->
                input.source().buffer().use { source ->
                    source.readUtf8()
                }
            }
            
            importFromJson(content, context)
        } catch (e: Exception) {
            ImportResult.Error("Failed to read file: ${e.message}")
        }
    }
    
    /**
     * Get file name suggestion based on lorebook name.
     */
    fun getSuggestedFileName(lorebook: Lorebook, format: String = "lastchat"): String {
        val baseName = lorebook.name.ifEmpty { "lorebook" }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(50)
        return when (format) {
            "tavern" -> "${baseName}_tavern.json"
            "sillytavern" -> "${baseName}_sillytavern.json"
            else -> "${baseName}.json"
        }
    }
}




/**
 * Utility for importing and exporting Claude Skills.
 * Supports SKILL.md format (YAML frontmatter + markdown) and app-native JSON.
 */
object SkillExportImport {

    private const val MAX_PACKAGE_FILES = 256
    private const val MAX_PACKAGE_BYTES = 32 * 1024 * 1024
    private const val MAX_SINGLE_FILE_BYTES = 8 * 1024 * 1024
    private const val MAX_EDITABLE_FILE_BYTES = 1024 * 1024

    data class PackageEntry(
        val relativePath: String,
        val name: String,
        val isDirectory: Boolean,
        val sizeBytes: Long,
        val isTextEditable: Boolean,
    )

    private val editableTextExtensions = setOf(
        "", "md", "txt", "json", "yaml", "yml", "xml", "csv", "tsv",
        "py", "sh", "bash", "js", "mjs", "cjs", "ts", "tsx", "jsx",
        "kt", "kts", "java", "c", "cc", "cpp", "h", "hpp", "rs", "go",
        "rb", "php", "swift", "toml", "ini", "cfg", "conf", "sql", "html", "css",
    )

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }

    /**
     * Export a skill to SKILL.md format (YAML frontmatter + markdown body).
     * This is the standard Claude Skills format.
     */
    fun exportToSkillMd(skill: Skill): String {
        return buildString {
            appendLine("---")
            appendLine("name: ${skill.name}")
            appendLine("description: ${yamlEscapeString(skill.description)}")
            skill.license?.takeIf { it.isNotBlank() }?.let { appendLine("license: ${yamlEscapeString(it)}") }
            skill.compatibility?.takeIf { it.isNotBlank() }?.let { appendLine("compatibility: ${yamlEscapeString(it)}") }
            skill.allowedTools?.takeIf { it.isNotBlank() }?.let { appendLine("allowed-tools: ${yamlEscapeString(it)}") }
            if (skill.metadata.isNotEmpty()) {
                appendLine("metadata:")
                skill.metadata.toSortedMap().forEach { (key, value) ->
                    appendLine("  $key: ${yamlEscapeString(value)}")
                }
            }
            appendLine("---")
            appendLine()
            append(skill.instructions)
        }
    }

    /**
     * Export a skill to app-native JSON format.
     */
    fun exportToJson(skill: Skill): String {
        val export = SkillExport(skill = skill)
        return json.encodeToString(SkillExport.serializer(), export)
    }

    /**
     * Result of importing a skill.
     */
    sealed class ImportResult {
        data class Success(
            val skill: Skill,
            val format: String,
            /** Files relative to the skill root, including SKILL.md. */
            val packageFiles: Map<String, ByteArray> = emptyMap(),
        ) : ImportResult()
        data class Error(val message: String) : ImportResult()
    }

    /**
     * Import a skill from a string. Auto-detects format (SKILL.md or JSON).
     */
    fun importFromString(content: String): ImportResult {
        val trimmed = content.trim()

        // Try JSON first
        if (trimmed.startsWith("{")) {
            return tryImportJson(trimmed)
        }

        // Try SKILL.md format (starts with YAML frontmatter ---)
        if (trimmed.startsWith("---")) {
            return tryImportSkillMd(trimmed)
        }

        // Try JSON as fallback anyway
        val jsonResult = tryImportJson(trimmed)
        if (jsonResult is ImportResult.Success) return jsonResult

        // Try SKILL.md as final fallback
        return tryImportSkillMd(trimmed)
    }

    /**
     * Import a skill from a URI.
     */
    fun importFromUri(context: Context, uri: Uri): ImportResult {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return ImportResult.Error("Could not open file")

            val bytes = inputStream.use { input ->
                input.source().buffer().use { source ->
                    source.readByteArray()
                }
            }
            importFromBytes(bytes)
        } catch (e: Exception) {
            ImportResult.Error("Failed to read file: ${e.message}")
        }
    }

    private fun tryImportJson(content: String): ImportResult {
        return try {
            val export = json.decodeFromString(SkillExport.serializer(), content)
            if (export.format == "lastchat_skill") {
                ImportResult.Success(export.skill, "json")
            } else {
                ImportResult.Error("Unsupported JSON format")
            }
        } catch (e: Exception) {
            ImportResult.Error("Invalid JSON: ${e.message}")
        }
    }

    private fun tryImportSkillMd(content: String): ImportResult {
        return try {
            val result = parseSkillMd(content)
            if (result != null) {
                ImportResult.Success(result, "skill_md", mapOf("SKILL.md" to content.toByteArray()))
            } else {
                ImportResult.Error("Could not parse SKILL.md format")
            }
        } catch (e: Exception) {
            ImportResult.Error("Failed to parse SKILL.md: ${e.message}")
        }
    }

    /**
     * Parse a SKILL.md file: YAML frontmatter between --- delimiters, then markdown body.
     */
    private fun parseSkillMd(content: String): Skill? {
        val trimmed = content.trim()
        if (!trimmed.startsWith("---")) return null

        // Find the closing --- delimiter
        val closingIndex = trimmed.indexOf("---", startIndex = 3)
        if (closingIndex < 0) return null

        val frontmatter = trimmed.substring(3, closingIndex).trim()
        val body = trimmed.substring(closingIndex + 3).trim()

        // Parse YAML frontmatter (simple key: value pairs)
        val yamlMap = mutableMapOf<String, String>()
        val metadata = mutableMapOf<String, String>()
        var inMetadata = false
        for (line in frontmatter.lines()) {
            if (line.isBlank() || line.trimStart().startsWith("#")) continue
            if (line.trim() == "metadata:") {
                inMetadata = true
                continue
            }
            if (!line.startsWith(' ') && !line.startsWith('\t')) inMetadata = false
            val colonIndex = line.indexOf(':')
            if (colonIndex > 0) {
                val key = line.substring(0, colonIndex).trim()
                val value = yamlValue(line.substring(colonIndex + 1))
                if (inMetadata && (line.startsWith(' ') || line.startsWith('\t'))) {
                    metadata[key] = value
                } else {
                    yamlMap[key] = value
                }
            }
        }

        val name = yamlMap["name"] ?: return null
        val description = yamlMap["description"] ?: ""

        return Skill(
            name = name,
            description = description,
            instructions = body,
            disableModelInvocation = yamlMap["disable-model-invocation"]?.lowercase() == "true",
            userInvocable = yamlMap["user-invocable"]?.lowercase() != "false",
            argumentHint = yamlMap["argument-hint"]?.takeIf { it.isNotBlank() },
            license = yamlMap["license"]?.takeIf { it.isNotBlank() },
            compatibility = yamlMap["compatibility"]?.takeIf { it.isNotBlank() },
            metadata = metadata,
            allowedTools = yamlMap["allowed-tools"]?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * Installs imported files under a private, stable directory and returns the
     * persisted skill. Archive paths are already validated by [tryImportZip].
     */
    fun installPackage(context: Context, imported: ImportResult.Success): Skill {
        val rootName = "skill-${imported.skill.id}"
        val root = File(context.filesDir, "skills/$rootName")
        val staging = File(context.filesDir, "skills/.$rootName-staging")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            val files = imported.packageFiles.ifEmpty {
                mapOf("SKILL.md" to exportToSkillMd(imported.skill).toByteArray())
            }
            files.forEach { (relativePath, bytes) ->
                val target = File(staging, relativePath)
                require(target.canonicalPath.startsWith(staging.canonicalPath + File.separator))
                target.parentFile?.mkdirs()
                target.writeBytes(bytes)
            }
            root.deleteRecursively()
            require(staging.renameTo(root)) { "Could not install skill package" }
            return imported.skill.copy(packageRoot = rootName, updatedAt = System.currentTimeMillis())
        } catch (error: Exception) {
            staging.deleteRecursively()
            throw error
        }
    }

    fun importFromBytes(bytes: ByteArray): ImportResult =
        if (bytes.isZipArchive()) tryImportZip(bytes) else importFromString(bytes.toString(Charsets.UTF_8))

    /** Keeps hand-authored skills executable from the workspace as real packages. */
    fun syncManagedSkill(context: Context, skill: Skill): Skill {
        val rootName = skill.safePackageRoot()
        val root = File(context.filesDir, "skills/$rootName").apply { mkdirs() }
        File(root, "SKILL.md").writeText(exportToSkillMd(skill))
        return skill.copy(packageRoot = rootName)
    }

    fun ensureManagedSkillPackage(context: Context, skill: Skill): Skill {
        val rootName = skill.safePackageRoot()
        val skillFile = File(context.filesDir, "skills/$rootName/SKILL.md")
        if (!skillFile.isFile) {
            skillFile.parentFile?.mkdirs()
            skillFile.writeText(exportToSkillMd(skill))
        }
        return skill.copy(packageRoot = rootName)
    }

    fun deletePackage(context: Context, skill: Skill) {
        skill.packageRoot
            ?.takeIf { it.matches(Regex("skill-[0-9a-f-]+")) }
            ?.let { File(context.filesDir, "skills/$it").deleteRecursively() }
    }

    fun listPackageEntries(context: Context, skill: Skill): List<PackageEntry> {
        val root = packageRoot(context, skill)
        if (!root.isDirectory) return emptyList()
        return root.walkTopDown()
            .drop(1)
            .filterNot { it.name.startsWith(".") }
            .map { file ->
                PackageEntry(
                    relativePath = file.relativeTo(root).invariantSeparatorsPath,
                    name = file.name,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    isTextEditable = file.isFile &&
                        file.length() <= MAX_EDITABLE_FILE_BYTES &&
                        file.extension.lowercase() in editableTextExtensions,
                )
            }
            .sortedWith(
                compareBy<PackageEntry>(
                    { it.relativePath.substringBeforeLast('/', "") },
                    { !it.isDirectory },
                    { it.name != "SKILL.md" },
                    { it.name.lowercase() },
                )
            )
            .toList()
    }

    fun readPackageTextFile(context: Context, skill: Skill, relativePath: String): String {
        val target = resolvePackageFile(packageRoot(context, skill), relativePath)
            ?: error("Invalid skill file path")
        require(target.isFile) { "Skill file does not exist" }
        require(target.length() <= MAX_EDITABLE_FILE_BYTES) { "File is too large to edit" }
        val bytes = target.readBytes()
        require(bytes.none { it == 0.toByte() }) { "Binary files cannot be edited as text" }
        return bytes.toString(Charsets.UTF_8)
    }

    fun savePackageTextFile(
        context: Context,
        skill: Skill,
        relativePath: String,
        content: String,
    ) {
        require(content.toByteArray().size <= MAX_EDITABLE_FILE_BYTES) { "File is too large to edit" }
        val root = packageRoot(context, skill).apply { mkdirs() }
        val target = resolvePackageFile(root, relativePath) ?: error("Invalid skill file path")
        require(target != root) { "A file name is required" }
        target.parentFile?.mkdirs()
        target.writeText(content)
    }

    fun deletePackageFile(context: Context, skill: Skill, relativePath: String): Boolean {
        require(relativePath != "SKILL.md") { "SKILL.md cannot be deleted" }
        val target = resolvePackageFile(packageRoot(context, skill), relativePath) ?: return false
        return target.isFile && target.delete()
    }

    fun exportPackage(context: Context, skill: Skill): ByteArray {
        val root = skill.packageRoot?.let { File(context.filesDir, "skills/$it") }
        val files = if (root?.isDirectory == true) {
            root.walkTopDown().filter { it.isFile }.associate { file ->
                file.relativeTo(root).invariantSeparatorsPath to file.readBytes()
            }
        } else emptyMap()
        val normalizedFiles = if (files.containsKey("SKILL.md")) {
            files
        } else {
            files + mapOf("SKILL.md" to exportToSkillMd(skill).toByteArray())
        }
        return ByteArrayOutputStream().use { output ->
            ZipOutputStream(output).use { zip ->
                normalizedFiles.toSortedMap().forEach { (path, bytes) ->
                    zip.putNextEntry(ZipEntry("${skill.name.ifBlank { "skill" }}/$path"))
                    zip.write(bytes)
                    zip.closeEntry()
                }
            }
            output.toByteArray()
        }
    }

    private fun tryImportZip(bytes: ByteArray): ImportResult {
        return try {
            val entries = linkedMapOf<String, ByteArray>()
            var totalBytes = 0
            ZipInputStream(bytes.inputStream()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    require(entries.size < MAX_PACKAGE_FILES) { "Skill package contains too many files" }
                    val path = entry.name.normalizeArchivePath()
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        totalBytes += read
                        require(totalBytes <= MAX_PACKAGE_BYTES) { "Skill package is too large" }
                        require(output.size() + read <= MAX_SINGLE_FILE_BYTES) { "$path is too large" }
                        output.write(buffer, 0, read)
                    }
                    entries[path] = output.toByteArray()
                }
            }
            val skillEntries = entries.filterKeys { it == "SKILL.md" || it.endsWith("/SKILL.md") }
            require(skillEntries.size == 1) { "A skill package must contain exactly one SKILL.md" }
            val rawSkillPath = skillEntries.keys.single()
            val prefix = rawSkillPath.removeSuffix("SKILL.md")
            // A package may contain either SKILL.md at the archive root or one skill root.
            require(entries.keys.all { it.startsWith(prefix) }) { "Skill package must contain one skill root" }
            val packageFiles = entries.mapKeys { (path, _) -> path.removePrefix(prefix) }
            when (val parsed = importFromString(packageFiles.getValue("SKILL.md").toString(Charsets.UTF_8))) {
                is ImportResult.Success -> parsed.copy(format = "skill_package", packageFiles = packageFiles)
                is ImportResult.Error -> parsed
            }
        } catch (error: Exception) {
            ImportResult.Error("Invalid skill package: ${error.message ?: "unknown error"}")
        }
    }

    private fun ByteArray.isZipArchive(): Boolean = size >= 4 && this[0] == 0x50.toByte() && this[1] == 0x4b.toByte()

    private fun String.normalizeArchivePath(): String {
        val normalized = replace('\\', '/').trimStart('/')
        require(normalized.isNotBlank() && !normalized.split('/').any { it == ".." || it.isBlank() }) { "Unsafe archive path" }
        return normalized
    }

    internal fun resolvePackageFile(root: File, relativePath: String): File? {
        val normalized = relativePath.replace('\\', '/').trim()
        if (normalized.isBlank() || normalized.startsWith('/') || normalized.split('/').any { it.isBlank() || it == "." || it == ".." }) {
            return null
        }
        val canonicalRoot = root.canonicalFile
        val target = canonicalRoot.resolve(normalized).canonicalFile
        return target.takeIf {
            it.path.startsWith(canonicalRoot.path + File.separator)
        }
    }

    private fun packageRoot(context: Context, skill: Skill): File =
        File(context.filesDir, "skills/${skill.safePackageRoot()}")

    private fun yamlValue(raw: String): String = raw.trim()
        .removeSurrounding("\"")
        .removeSurrounding("'")
        .replace("\\n", "\n")

    /**
     * Escape a string for YAML output. Wraps in quotes if it contains special chars.
     */
    private fun yamlEscapeString(value: String): String {
        return if (value.contains(':') || value.contains('#') || value.contains('\n') ||
            value.contains('"') || value.contains('\'') || value.startsWith(' ') ||
            value.endsWith(' ')
        ) {
            "\"${value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")}\""
        } else {
            value
        }
    }

    /**
     * Get file name suggestion based on skill name.
     */
    fun getSuggestedFileName(skill: Skill, format: String = "skill_md"): String {
        val baseName = skill.name.ifEmpty { "skill" }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(50)
        return when (format) {
            "json" -> "${baseName}.json"
            else -> "${baseName}_SKILL.md"
        }
    }
}



@Serializable
data class AssistantExportV1(
    val version: Int = 1,
    val format: String = "lastchat_assistant",
    val assistant: Assistant,
    // Bundled assets
    val avatarContent: String? = null, // Base64 encoded avatar image
    val avatarMimeType: String? = null,
    val backgroundContent: String? = null, // Base64 encoded chat background image
    val backgroundMimeType: String? = null,
    // Bundled Lorebooks
    val lorebooks: List<LorebookExportV2> = emptyList(),
    // Bundled Memories
    val memories: List<AssistantMemory> = emptyList(),
)

object AssistantExportImport : KoinComponent {
    private val settingsStore: SettingsStore by inject()
    private val memoryRepository: MemoryRepository by inject()
    private val chatEpisodeDAO: ChatEpisodeDAO by inject()

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
        encodeDefaults = true
    }

    /**
     * Export an Assistant to LastChat Bundle JSON format.
     * Includes all settings, avatar image, and enabled lorebooks.
     */
    suspend fun exportToLastChatBundle(
        assistant: Assistant, 
        context: Context,
        includeMemories: Boolean,
        includeLorebooks: Boolean
    ): String {
        // 1. Process Avatar
        var avatarContent: String? = null
        var avatarMime: String? = null
        if (assistant.avatar is Avatar.Image) {
            val url = (assistant.avatar as Avatar.Image).url
            try {
                val bytes = readUriBytes(context, url)
                if (bytes != null) {
                    avatarContent = base64Encode(bytes)
                    avatarMime = "image/*" // Simplified, can detect if needed
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 2. Process chat background. The Assistant field itself only contains a
        // local URI, so bundle the bytes as well to keep the background portable.
        var backgroundContent: String? = null
        var backgroundMime: String? = null
        assistant.background?.let { url ->
            try {
                val bytes = readUriBytes(context, url)
                if (bytes != null) {
                    backgroundContent = base64Encode(bytes)
                    backgroundMime = context.getFileMimeType(Uri.parse(url)) ?: "image/*"
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 3. Process Lorebooks
        val bundledLorebooks = if (includeLorebooks) {
            val allLorebooks = settingsStore.settingsFlow.value.lorebooks
            assistant.enabledLorebookIds.mapNotNull { id ->
                allLorebooks.find { it.id == id }
            }.map { lorebook ->
                val entryAttachments = lorebook.entries.associate { entry ->
                    entry.id.toString() to entry.attachments.mapNotNull { attachment ->
                        embedAttachment(context, attachment.url, attachment.type.name, attachment.fileName, attachment.mime)
                    }
                }.filterValues { it.isNotEmpty() }

                LorebookExportV2(
                    version = 2,
                    format = "lastchat",
                    lorebook = lorebook,
                    entryAttachments = entryAttachments
                )
            }
        } else {
            emptyList()
        }

        // 4. Process Memories
        val bundledMemories: List<AssistantMemory> = if (includeMemories) {
            // Fetch Core Memories (already returns AssistantMemory list)
            val coreConfigured = memoryRepository.getMemoriesOfAssistant(assistant.id.toString())
            
            // Fetch Episodic Memories
            val episodes = memoryRepository.getEpisodeEntitiesOfAssistant(assistant.id.toString())
            val episodicConfigured = episodes.map {
                AssistantMemory(
                    id = -it.id, // Negative to distinguish
                    content = it.content,
                    type = 1, // EPISODIC
                    hasEmbedding = !it.embedding.isNullOrBlank() || it.embeddingBlob != null,
                    embeddingModelId = it.embeddingModelId,
                    timestamp = it.startTime,
                    significance = it.significance
                )
            }
            
            coreConfigured + episodicConfigured
        } else {
            emptyList()
        }

        val export = AssistantExportV1(
            assistant = assistant,
            avatarContent = avatarContent,
            avatarMimeType = avatarMime,
            backgroundContent = backgroundContent,
            backgroundMimeType = backgroundMime,
            lorebooks = bundledLorebooks,
            memories = bundledMemories,
        )

        return json.encodeToString(AssistantExportV1.serializer(), export)
    }

    /**
     * Import an Assistant from LastChat Bundle JSON format.
     */
    suspend fun importFromLastChatBundle(jsonContent: String, context: Context): Assistant {
        val export = json.decodeFromString<AssistantExportV1>(jsonContent)
        return finalizeLastChatImport(export, context, true, true)
    }

    /**
     * Finalize the import from a parsed ExportV1 object.
     * Restores files, memories, and lorebooks based on flags.
     */
    suspend fun finalizeLastChatImport(
        export: AssistantExportV1, 
        context: Context,
        importMemories: Boolean,
        importLorebooks: Boolean
    ): Assistant {
        var assistant = export.assistant.copy(id = Uuid.random()) // New Import = New ID

        // 1. Restore Avatar
        if (export.avatarContent != null && assistant.avatar is Avatar.Image) {
            val fileName = "avatar_${assistant.id}_${System.currentTimeMillis()}.png" // assume png or use mime
            val file = File(context.filesDir, "avatars/$fileName") 
            file.parentFile?.mkdirs()
            try {
                val bytes = base64Decode(export.avatarContent)
                file.writeBytes(bytes)
                assistant = assistant.copy(avatar = Avatar.Image(url = Uri.fromFile(file).toString()))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }


        // 2. Restore chat background to an app-owned file. Older bundles do not
        // contain backgroundContent and continue to import without modification.
        if (export.backgroundContent != null) {
            val extension = export.backgroundMimeType
                ?.substringBefore(';')
                ?.trim()
                ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
                ?.takeIf { it.isNotBlank() }
                ?: "img"
            val fileName = "background_${assistant.id}_${System.currentTimeMillis()}.$extension"
            val file = context.getOwnedDirectory(OwnedFileDirectory.ASSISTANT_BACKGROUND)
                .resolve(fileName)
            try {
                file.writeBytes(base64Decode(export.backgroundContent))
                assistant = assistant.copy(background = Uri.fromFile(file).toString())
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // 3. Restore Lorebooks
        val newLorebookIds = mutableSetOf<Uuid>()
        val importedLorebooks = mutableListOf<Lorebook>()
        
        if (importLorebooks) {
            export.lorebooks.forEach { lbExport ->
                var lorebook = lbExport.lorebook.copy(id = Uuid.random()) // New ID
                val entryAttachments = lbExport.entryAttachments
                
                // Restore attachments for entries
                val newEntries = lorebook.entries.map { entry ->
                    val attachments = entryAttachments[entry.id.toString()] ?: emptyList()
                    val restoredAttachments = attachments.map { att ->
                        try {
                            val fileName = "lb_${lorebook.id}_${System.currentTimeMillis()}_${att.fileName}"
                            val file = File(context.filesDir, "lorebook_attachments/$fileName")
                            file.parentFile?.mkdirs()
                            file.writeBytes(base64Decode(att.content))
                            ModeAttachment(
                                url = Uri.fromFile(file).toString(),
                                type = att.type,
                                fileName = att.fileName,
                                mime = att.mime
                            )
                        } catch (e: Exception) {
                            null
                        }
                    }.filterNotNull()
                    entry.copy(attachments = restoredAttachments)
                }
                lorebook = lorebook.copy(entries = newEntries)
                
                importedLorebooks.add(lorebook)
                newLorebookIds.add(lorebook.id)
            }
            
            // Update Settings with new lorebooks
            if (importedLorebooks.isNotEmpty()) {
                 settingsStore.update { current ->
                     current.copy(lorebooks = current.lorebooks + importedLorebooks)
                 }
            }
            
            if (newLorebookIds.isNotEmpty()) {
                 assistant = assistant.copy(enabledLorebookIds = newLorebookIds)
            }
        } else {
             assistant = assistant.copy(enabledLorebookIds = emptySet())
        }

        // 4. Restore Memories
        if (importMemories) {
            export.memories.forEach { memory ->
                if (memory.type == 0) { // Core
                     memoryRepository.addMemory(
                         assistantId = assistant.id.toString(),
                         content = memory.content
                     )
                } else if (memory.type == 1) { // Episodic
                     val entity = com.grexlabs.ai.data.db.entity.ChatEpisodeEntity(
                         id = 0, // Auto-generate
                         assistantId = assistant.id.toString(),
                         startTime = memory.timestamp,
                         endTime = memory.timestamp, // approximate
                         content = memory.content,
                         lastAccessedAt = System.currentTimeMillis(),
                         significance = memory.significance ?: 5,
                         embedding = null, // Needs regeneration
                         embeddingModelId = null
                     )
                     chatEpisodeDAO.insertEpisode(entity)
                }
            }
        }

        return assistant
    }

    /**
     * Export an Assistant to Character Card V2 JSON format.
     */
    suspend fun exportToCharacterCardV2(assistant: Assistant, context: Context): String {
        // Collect Lorebooks into a single CharacterBook
        val allLorebooks = settingsStore.settingsFlow.value.lorebooks
        val enabledLorebooks = assistant.enabledLorebookIds.mapNotNull { id ->
            allLorebooks.find { it.id == id }
        }
        
        val mergedTavernEntries = mutableListOf<TavernCharacterBookEntry>()
        enabledLorebooks.forEach { lb ->
            mergedTavernEntries.addAll(lb.toTavernCharacterBook().entries)
        }
        
        val characterBook = if (mergedTavernEntries.isNotEmpty()) {
            TavernCharacterBook(
                name = "Bundled Lore",
                description = "Merged lorebooks from LastChat",
                entries = mergedTavernEntries
            )
        } else {
            null
        }

        val card = CharacterCardV2(
            data = CharacterCardV2Data(
                name = assistant.name,
                description = "", 
                personality = assistant.systemPrompt, 
                firstMes = assistant.presetMessages.firstOrNull()?.toContentText() ?: "",
                mesExample = "", 
                systemPrompt = assistant.systemPrompt, 
                characterBook = characterBook,
                tags = assistant.tags.map { it.toString() },
                alternateGreetings = assistant.alternateGreetings
            )
        )

        return json.encodeToString(CharacterCardV2.serializer(), card)
    }
    
    // -- Private Helpers (Duplicated from LorebookExportImport roughly, should refactor later) --

    private fun readUriBytes(context: Context, url: String): ByteArray? {
        val uri = Uri.parse(url)
        return when {
            url.startsWith("file://") -> {
                val file = File(uri.path ?: return null)
                if (file.exists()) file.readBytes() else null
            }
            url.startsWith("content://") -> {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }
            url.startsWith("/") -> {
                // Plain file path without scheme
                val file = File(url)
                if (file.exists()) file.readBytes() else null
            }
            url.startsWith("http://") || url.startsWith("https://") -> {
                // Network URL - skip for now (would need async loading)
                null
            }
            else -> null
        }
    }
    
    private fun embedAttachment(context: Context, url: String, typeName: String, fileName: String, mime: String): EmbeddedAttachment? {
         val bytes = readUriBytes(context, url) ?: return null
         return EmbeddedAttachment(
             type = com.grexlabs.ai.data.model.ModeAttachmentType.valueOf(typeName),
             fileName = fileName,
             mime = mime,
             content = base64Encode(bytes)
         )
    }
    
    fun getSuggestedFileName(assistant: Assistant, format: String): String {
        val baseName = assistant.name.ifEmpty { "character" }
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(50)
        return when (format) {
            "card_v2" -> "${baseName}_card_v2.json"
            "card_v2_png" -> "${baseName}_card.png"
            else -> "${baseName}_bundle.json" // LastChat format
        }
    }
    
    /**
     * Export an Assistant to Character Card V2 PNG format.
     * The character data is embedded in a tEXt chunk with keyword "chara".
     * This format is compatible with SillyTavern, Agnai, and other chat frontends.
     */
    suspend fun exportToCharacterCardPng(assistant: Assistant, context: Context): ByteArray? {
        // Get the avatar image based on avatar type
        val avatarBytes: ByteArray = when (val avatar = assistant.avatar) {
            is Avatar.Image -> {
                val url = avatar.url
                readUriBytes(context, url) ?: createPlaceholderPng(assistant.name)
            }
            is Avatar.Resource -> {
                // Render Android resource to PNG
                renderResourceToPng(context, avatar.id, assistant.name)
            }
            is Avatar.Emoji -> {
                // Create placeholder with emoji text
                createEmojiPng(avatar.content)
            }
            Avatar.Dummy -> {
                createPlaceholderPng(assistant.name)
            }
        }
        
        // Generate the Character Card V2 JSON
        val cardJson = exportToCharacterCardV2(assistant, context)
        
        // Base64 encode the JSON (as per spec)
        val base64Data = base64Encode(cardJson.toByteArray(Charsets.UTF_8))
        
        // Embed the data into the PNG
        return embedTextChunkInPng(avatarBytes, "chara", base64Data)
    }
    
    /**
     * Create a simple placeholder PNG image with the character's initial.
     */
    private fun createPlaceholderPng(name: String): ByteArray {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        
        // Draw background with a gradient-like effect
        val bgPaint = android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.rgb(100, 100, 150) // Soft purple-gray
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
        
        // Draw initial letter
        val initial = name.firstOrNull()?.uppercaseChar() ?: 'C'
        val textPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = size * 0.5f
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        }
        
        val textBounds = android.graphics.Rect()
        textPaint.getTextBounds(initial.toString(), 0, 1, textBounds)
        val yPos = (size / 2f) + (textBounds.height() / 2f)
        canvas.drawText(initial.toString(), size / 2f, yPos, textPaint)
        
        // Compress to PNG
        val bytes = bitmap.toPngBytes()
        bitmap.recycle()
        
        return bytes
    }
    
    /**
     * Render an Android resource drawable to PNG.
     */
    private fun renderResourceToPng(context: Context, resourceId: Int, fallbackName: String): ByteArray {
        try {
            val drawable = androidx.core.content.ContextCompat.getDrawable(context, resourceId)
            if (drawable != null) {
                val size = 512
                val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = android.graphics.Canvas(bitmap)
                drawable.setBounds(0, 0, size, size)
                drawable.draw(canvas)
                
                val bytes = bitmap.toPngBytes()
                bitmap.recycle()
                
                return bytes
            }
        } catch (e: Exception) {
            // Resource not found or other error
            e.printStackTrace()
        }
        // Fallback to placeholder if resource can't be rendered
        return createPlaceholderPng(fallbackName)
    }
    
    /**
     * Create a PNG with an emoji as the content.
     */
    private fun createEmojiPng(emoji: String): ByteArray {
        val size = 512
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        
        // Draw background
        val bgPaint = android.graphics.Paint().apply {
            style = android.graphics.Paint.Style.FILL
            color = android.graphics.Color.rgb(60, 60, 80) // Dark background
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)
        
        // Draw emoji
        val textPaint = android.graphics.Paint().apply {
            textSize = size * 0.6f
            textAlign = android.graphics.Paint.Align.CENTER
            isAntiAlias = true
        }
        
        val textBounds = android.graphics.Rect()
        textPaint.getTextBounds(emoji, 0, emoji.length, textBounds)
        val yPos = (size / 2f) + (textBounds.height() / 2f)
        canvas.drawText(emoji, size / 2f, yPos, textPaint)
        
        val bytes = bitmap.toPngBytes()
        bitmap.recycle()
        
        return bytes
    }

    private fun Bitmap.toPngBytes(): ByteArray {
        val buffer = Buffer()
        buffer.outputStream().use { output ->
            compress(Bitmap.CompressFormat.PNG, 100, output)
        }
        return buffer.readByteArray()
    }
    
    /**
     * Embed a tEXt chunk with the given keyword and text into a PNG image.
     * The chunk is inserted before the IEND chunk.
     */
    private fun embedTextChunkInPng(pngBytes: ByteArray, keyword: String, text: String): ByteArray? {
        // Validate PNG header
        if (pngBytes.size < 8 || !pngBytes.take(8).toByteArray().contentEquals(PNG_HEADER)) {
            return null
        }
        
        // Find IEND chunk position
        var offset = 8
        var iendPosition = -1
        
        while (offset < pngBytes.size) {
            if (offset + 8 > pngBytes.size) break
            
            val length = ((pngBytes[offset].toInt() and 0xFF) shl 24) or
                         ((pngBytes[offset + 1].toInt() and 0xFF) shl 16) or
                         ((pngBytes[offset + 2].toInt() and 0xFF) shl 8) or
                         (pngBytes[offset + 3].toInt() and 0xFF)
            
            val type = String(pngBytes, offset + 4, 4)
            
            if (type == "IEND") {
                iendPosition = offset
                break
            }
            
            offset += 4 + 4 + length + 4 // length + type + data + crc
        }
        
        if (iendPosition == -1) return null
        
        // Build tEXt chunk
        val keywordBytes = keyword.toByteArray(Charsets.ISO_8859_1)
        val textBytes = text.toByteArray(Charsets.ISO_8859_1)
        val chunkData = keywordBytes + byteArrayOf(0) + textBytes
        val chunkLength = chunkData.size
        
        // Calculate CRC32 (of type + data)
        val typeBytes = "tEXt".toByteArray(Charsets.ISO_8859_1)
        val crc = java.util.zip.CRC32()
        crc.update(typeBytes)
        crc.update(chunkData)
        val crcValue = crc.value.toInt()
        
        // Build the complete chunk
        val chunk = ByteArray(4 + 4 + chunkData.size + 4)
        // Length (big-endian)
        chunk[0] = ((chunkLength shr 24) and 0xFF).toByte()
        chunk[1] = ((chunkLength shr 16) and 0xFF).toByte()
        chunk[2] = ((chunkLength shr 8) and 0xFF).toByte()
        chunk[3] = (chunkLength and 0xFF).toByte()
        // Type
        System.arraycopy(typeBytes, 0, chunk, 4, 4)
        // Data
        System.arraycopy(chunkData, 0, chunk, 8, chunkData.size)
        // CRC (big-endian)
        chunk[chunk.size - 4] = ((crcValue shr 24) and 0xFF).toByte()
        chunk[chunk.size - 3] = ((crcValue shr 16) and 0xFF).toByte()
        chunk[chunk.size - 2] = ((crcValue shr 8) and 0xFF).toByte()
        chunk[chunk.size - 1] = (crcValue and 0xFF).toByte()
        
        // Assemble final PNG: [before IEND] + [tEXt chunk] + [IEND chunk]
        val beforeIend = pngBytes.copyOfRange(0, iendPosition)
        val iendChunk = pngBytes.copyOfRange(iendPosition, pngBytes.size)
        
        return beforeIend + chunk + iendChunk
    }

    // -- Import Logic with Config --

    @Serializable
    sealed class ImportResult {
        data class Success(val assistant: Assistant) : ImportResult()
        
        data class Configurable(
            val assistant: Assistant,
            val exportV1: AssistantExportV1?, // Null if not LastChat Bundle
            val hasMemories: Boolean,
            val hasLorebooks: Boolean,
            val missingModels: List<String> // List of missing model IDs (names for display)
        ) : ImportResult()
        
        data class Error(val message: String) : ImportResult()
    }

    /**
     * Smart Import: Parser for JSON (Bundle/Card) or PNG (Tavern).
     * Returns a Configurable result if options are available, or Success/Error.
     */
    suspend fun parseImport(uri: Uri, context: Context): ImportResult {
        return try {
            val contentBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return ImportResult.Error("Failed to read file")
            
            var jsonContent: String? = null
            var avatarBytes: ByteArray? = null

            // Determine type by magic bytes
            val isPng = contentBytes.size >= 8 && contentBytes.take(8).toByteArray().contentEquals(PNG_HEADER)
            val isWebp = contentBytes.size >= 12 && String(contentBytes, 0, 4) == "RIFF" && String(contentBytes, 8, 4) == "WEBP"
            val isZip = contentBytes.size >= 4 && contentBytes[0] == 0x50.toByte() && contentBytes[1] == 0x4B.toByte() && contentBytes[2] == 0x03.toByte() && contentBytes[3] == 0x04.toByte()

            if (isPng) {
                val chunks = extractPngChunks(contentBytes)
                val preferredKeys = listOf("chara", "ccv3", "character", "card", "ccv2", "card_data", "tavern", "sillytavern", "character_card")
                var characterData: String? = null
                for (k in preferredKeys) {
                    val found = chunks.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }?.value
                    if (found != null) {
                        characterData = found
                        break
                    }
                }
                
                // Fallback: search any chunk for base64 JSON or direct JSON containing name/data/spec
                if (characterData == null) {
                    for ((_, value) in chunks) {
                        val decodedBytes = decodeBase64OrNull(value)
                        val candidateStr = if (decodedBytes != null) {
                            try { String(decodedBytes, Charsets.UTF_8) } catch (e: Exception) { null }
                        } else {
                            value
                        }
                        if (candidateStr != null && (candidateStr.contains("\"name\"") || candidateStr.contains("\"data\"") || candidateStr.contains("\"spec\""))) {
                            characterData = value
                            break
                        }
                    }
                }

                if (characterData != null) {
                    val decodedBytes = decodeBase64OrNull(characterData)
                    jsonContent = if (decodedBytes != null) {
                        try { String(decodedBytes, Charsets.UTF_8) } catch (e: Exception) { characterData }
                    } else {
                        characterData
                    }
                    avatarBytes = contentBytes
                } else {
                    return ImportResult.Error("No character data found in PNG")
                }
            } else if (isWebp) {
                val characterData = extractWebpData(contentBytes)
                if (characterData != null) {
                    jsonContent = characterData
                    avatarBytes = contentBytes
                } else {
                    return ImportResult.Error("No character data found in WebP")
                }
            } else if (isZip) {
                val extracted = extractZipData(contentBytes)
                if (extracted.first != null) {
                    jsonContent = extracted.first
                    avatarBytes = extracted.second
                } else {
                    return ImportResult.Error("No character data found in ZIP/CharX")
                }
            } else {
                var text = String(contentBytes, Charsets.UTF_8)
                if (text.startsWith("\uFEFF")) {
                    text = text.substring(1)
                }
                text = text.trim()
                if (text.startsWith("ey") && !text.startsWith("{") && !text.startsWith("[")) {
                    val decoded = decodeBase64OrNull(text)
                    if (decoded != null) {
                        try { text = String(decoded, Charsets.UTF_8) } catch (e: Exception) {}
                    }
                }
                jsonContent = text
            }

            if (jsonContent == null) return ImportResult.Error("Unknown file format")

            try {
                if (jsonContent.contains("\"format\": \"lastchat_assistant\"") || jsonContent.contains("\"format\":\"lastchat_assistant\"")) {
                    val export = json.decodeFromString<AssistantExportV1>(jsonContent)
                    return ImportResult.Configurable(
                        assistant = export.assistant,
                        exportV1 = export,
                        hasMemories = export.memories.isNotEmpty(),
                        hasLorebooks = export.lorebooks.isNotEmpty(),
                        missingModels = checkMissingModels(export.assistant)
                    )
                } else {
                    val parseRes = parseCharacterCard(jsonContent, avatarBytes, context)
                    if (parseRes != null) {
                        return ImportResult.Configurable(
                            assistant = parseRes.first,
                            exportV1 = parseRes.second,
                            hasMemories = false,
                            hasLorebooks = parseRes.second?.lorebooks?.isNotEmpty() == true,
                            missingModels = checkMissingModels(parseRes.first)
                        )
                    } else {
                        return ImportResult.Error("Unsupported character card or JSON format")
                    }
                }
            } catch (e: Exception) {
                return ImportResult.Error("JSON Parse Error: ${e.message ?: ""}")
            }
            
        } catch (e: Exception) {
            e.printStackTrace()
            ImportResult.Error(e.message ?: "Unknown Parsing Error")
        }
    }

    private fun extractWebpData(bytes: ByteArray): String? {
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val type = String(bytes, offset, 4)
            val size = (bytes[offset + 4].toInt() and 0xFF) or
                       ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                       ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                       ((bytes[offset + 7].toInt() and 0xFF) shl 24)
            offset += 8
            if (offset + size > bytes.size) break

            val data = bytes.copyOfRange(offset, offset + size)
            
            if (type == "EXIF" || type == "XMP ") {
                val contentStr = String(data, Charsets.UTF_8)
                val ccv3Match = Regex("(?i)(chara|ccv3|character|card|ccv2)\\0(.*)").find(contentStr)
                if (ccv3Match != null) {
                    try { return String(base64Decode(ccv3Match.groupValues[2].trim())) } catch(e: Exception) {}
                }
                val base64Match = Regex("(ey[a-zA-Z0-9\\+/\\r\\n\\s]+={0,2})").find(contentStr)
                if (base64Match != null) {
                    try { 
                        val b64clean = base64Match.groupValues[1].replace("\\s+".toRegex(), "")
                        val decoded = String(base64Decode(b64clean))
                        if (decoded.contains("name") || decoded.contains("data")) return decoded
                    } catch(e: Exception) {}
                }
            }
            // Add custom chunks (chara, ccv3)
            if (type.lowercase() in listOf("chara", "ccv3", "character", "card", "ccv2")) {
                try { return String(base64Decode(String(data))) } catch(e: Exception) { return String(data) }
            }
            
            offset += size + (size % 2) // padding
        }
        
        // Brute force base64 search as last resort
        val contentStr = String(bytes, Charsets.UTF_8)
        val base64Match = Regex("(ey[a-zA-Z0-9\\+/\\r\\n\\s]{20,}={0,2})").findAll(contentStr)
        for (match in base64Match) {
            try { 
                val b64clean = match.groupValues[1].replace("\\s+".toRegex(), "")
                val decoded = String(base64Decode(b64clean))
                if ((decoded.contains("\"name\"") || decoded.contains("\"char_name\"")) && 
                    (decoded.contains("\"description\"") || decoded.contains("\"personality\"") || decoded.contains("\"data\""))) {
                    return decoded
                }
            } catch(e: Exception) {}
        }
        return null
    }

    private fun extractZipData(bytes: ByteArray): Pair<String?, ByteArray?> {
        try {
            val zis = java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes))
            var entry = zis.nextEntry
            var jsonStr: String? = null
            var imageBytes: ByteArray? = null
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.lowercase()
                    if (name.endsWith(".json")) {
                        val content = zis.readBytes().toString(Charsets.UTF_8)
                        if (jsonStr == null || name.endsWith("card.json") || name.endsWith("character.json") || name.endsWith("data.json")) {
                            jsonStr = content
                        }
                    } else if (name.endsWith(".png") || name.endsWith(".webp") || name.endsWith(".jpg") || name.endsWith(".jpeg")) {
                        if (imageBytes == null || name.contains("card") || name.contains("avatar") || name.contains("chara")) {
                            imageBytes = zis.readBytes()
                        }
                    }
                }
                entry = zis.nextEntry
            }
            zis.close()
            return Pair(jsonStr, imageBytes)
        } catch (e: Exception) {
            return Pair(null, null)
        }
    }

    private fun checkMissingModels(assistant: Assistant): List<String> {
        val settings = settingsStore.settingsFlow.value
        val missing = mutableListOf<String>()
        
        fun check(id: Uuid?, name: String) {
            if (id != null) {
                 val exists = settings.findModelById(id) != null
                 if (!exists) {
                     missing.add(name)
                 }
            }
        }
        
        check(assistant.chatModelId, "Chat Model")
        check(assistant.backgroundModelId, "Background Model")
        check(assistant.embeddingModelId, "Embedding Model")
        return missing
    }
    
    // Function to clear missing models from assistant
    fun clearMissingModels(assistant: Assistant): Assistant {
        val settings = settingsStore.settingsFlow.value
        
        fun checkAndClear(id: Uuid?): Uuid? {
             if (id != null) {
                 val exists = settings.findModelById(id) != null
                 return if (exists) id else null
             }
             return null
        }
        
        return assistant.copy(
            chatModelId = checkAndClear(assistant.chatModelId),
            backgroundModelId = checkAndClear(assistant.backgroundModelId),
            embeddingModelId = checkAndClear(assistant.embeddingModelId),
            summarizerModelId = null
        )
    }

    // Helper for PNG Chunks
    private val PNG_HEADER = byteArrayOf(0x89.toByte(), 0x50.toByte(), 0x4E.toByte(), 0x47.toByte(), 0x0D.toByte(), 0x0A.toByte(), 0x1A.toByte(), 0x0A.toByte())

    /**
     * Extract text data from PNG chunks (tEXt, zTXt, iTXt).
     * Supports all common PNG text chunk types for maximum compatibility.
     */
    private fun extractPngChunks(bytes: ByteArray): Map<String, String> {
        val result = mutableMapOf<String, String>()
        var offset = 8 // Skip PNG header
        
        while (offset < bytes.size) {
            if (offset + 8 > bytes.size) break
            
            // Read Length (4 bytes, big endian)
            val length = ((bytes[offset].toInt() and 0xFF) shl 24) or
                         ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
                         ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
                         (bytes[offset + 3].toInt() and 0xFF)
            offset += 4
            
            // Read Type (4 bytes)
            val type = String(bytes, offset, 4)
            offset += 4
            
            // Read Data
            if (offset + length > bytes.size) break
            val data = bytes.copyOfRange(offset, offset + length)
            offset += length
            
            // Skip CRC (4 bytes)
            offset += 4
            
            when (type) {
                "tEXt" -> {
                    // tEXt: Keyword + Null + Text (uncompressed)
                    val separator = data.indexOf(0.toByte())
                    if (separator > 0) {
                        val keyword = String(data, 0, separator, Charsets.ISO_8859_1)
                        val text = String(data, separator + 1, data.size - separator - 1, Charsets.ISO_8859_1)
                        result[keyword] = text
                    }
                }
                "zTXt" -> {
                    // zTXt: Keyword + Null + CompressionMethod (1 byte) + CompressedText
                    val separator = data.indexOf(0.toByte())
                    if (separator > 0 && separator + 1 < data.size) {
                        val keyword = String(data, 0, separator, Charsets.ISO_8859_1)
                        val compressionMethod = data[separator + 1].toInt() and 0xFF
                        if (compressionMethod == 0) { // Only deflate is standard
                            try {
                                val compressedData = data.copyOfRange(separator + 2, data.size)
                                val inflater = Inflater()
                                inflater.setInput(compressedData)
                                val outputBuffer = Buffer()
                                val buffer = ByteArray(1024)
                                while (!inflater.finished()) {
                                    val count = inflater.inflate(buffer)
                                    if (count == 0 && inflater.needsInput()) break
                                    outputBuffer.write(buffer, 0, count)
                                }
                                inflater.end()
                                result[keyword] = outputBuffer.readString(Charsets.ISO_8859_1)
                            } catch (e: Exception) {
                                // Skip malformed zTXt chunks
                            }
                        }
                    }
                }
                "iTXt" -> {
                    // iTXt: Keyword + Null + CompressionFlag + CompressionMethod + LanguageTag + Null + TranslatedKeyword + Null + Text
                    val separator = data.indexOf(0.toByte())
                    if (separator > 0 && separator + 3 < data.size) {
                        val keyword = String(data, 0, separator, Charsets.UTF_8)
                        val compressionFlag = data[separator + 1].toInt() and 0xFF
                        val compressionMethod = data[separator + 2].toInt() and 0xFF
                        
                        // Find text start (skip language tag and translated keyword)
                        var textStart = separator + 3
                        // Skip language tag
                        while (textStart < data.size && data[textStart] != 0.toByte()) textStart++
                        textStart++ // Skip null
                        // Skip translated keyword
                        while (textStart < data.size && data[textStart] != 0.toByte()) textStart++
                        textStart++ // Skip null
                        
                        if (textStart < data.size) {
                            val textData = data.copyOfRange(textStart, data.size)
                            val text = if (compressionFlag == 1 && compressionMethod == 0) {
                                try {
                                    val inflater = Inflater()
                                    inflater.setInput(textData)
                                    val outputBuffer = Buffer()
                                    val buffer = ByteArray(1024)
                                    while (!inflater.finished()) {
                                        val count = inflater.inflate(buffer)
                                        if (count == 0 && inflater.needsInput()) break
                                        outputBuffer.write(buffer, 0, count)
                                    }
                                    inflater.end()
                                    outputBuffer.readString(Charsets.UTF_8)
                                } catch (e: Exception) {
                                    null
                                }
                            } else {
                                String(textData, Charsets.UTF_8)
                            }
                            if (text != null) {
                                result[keyword] = text
                            }
                        }
                    }
                }
            }
        }
        return result
    }
    
    /**
     * Parse character card JSON (V1, V2, or V3 format, Chub wrappers, CharX, etc.).
     * Returns null if parsing fails.
     */
    private fun parseCharacterCard(jsonContent: String, avatarBytes: ByteArray?, context: Context? = null): Pair<Assistant, AssistantExportV1?>? {
        return try {
            val trimmed = jsonContent.trim().removePrefix("\uFEFF")
            val rawJson = if (trimmed.startsWith("ey") && !trimmed.startsWith("{") && !trimmed.startsWith("[")) {
                decodeBase64OrNull(trimmed)?.let {
                    try { String(it, Charsets.UTF_8) } catch (e: Exception) { null }
                } ?: trimmed
            } else {
                trimmed
            }

            val jsonElement = try {
                json.parseToJsonElement(rawJson)
            } catch (e: Exception) {
                decodeBase64OrNull(rawJson)?.let {
                    try { json.parseToJsonElement(String(it, Charsets.UTF_8)) } catch(ex: Exception) { null }
                } ?: return null
            }

            var currentObj: JsonObject = if (jsonElement is kotlinx.serialization.json.JsonArray) {
                jsonElement.firstOrNull { it is JsonObject } as? JsonObject ?: return null
            } else if (jsonElement is JsonObject) {
                jsonElement
            } else {
                return null
            }

            // Check if there's a base64 "chara" field
            val charaB64 = currentObj["chara"].asStringOrNull()
            if (charaB64 != null && charaB64.startsWith("ey")) {
                decodeBase64OrNull(charaB64)?.let {
                    try {
                        val parsed = json.parseToJsonElement(String(it, Charsets.UTF_8))
                        if (parsed is JsonObject) currentObj = parsed
                    } catch (e: Exception) {}
                }
            }

            // Descend into common container wrappers
            val wrapperKeys = listOf("character", "definition", "card", "bot", "chara", "character_data", "char")
            var unwrapped = true
            while (unwrapped) {
                unwrapped = false
                for (key in wrapperKeys) {
                    val child = currentObj[key]
                    if (child is JsonObject && (
                        child.containsKey("data") || 
                        child.containsKey("name") || 
                        child.containsKey("char_name") || 
                        child.containsKey("first_mes") || 
                        child.containsKey("spec") || 
                        child.containsKey("definition") ||
                        child.containsKey("description")
                    )) {
                        currentObj = child
                        unwrapped = true
                        break
                    }
                }
            }

            // Handle stringified "data"
            val dataChild = currentObj["data"]
            if (dataChild is kotlinx.serialization.json.JsonPrimitive && dataChild.isString) {
                try {
                    val parsed = json.parseToJsonElement(dataChild.content)
                    if (parsed is JsonObject) {
                        val mutable = currentObj.toMutableMap()
                        mutable["data"] = parsed
                        currentObj = JsonObject(mutable)
                    }
                } catch (e: Exception) {}
            }

            val dataObj = (currentObj["data"] as? JsonObject) ?: currentObj

            val name = dataObj["name"].asStringOrNull()
                ?: dataObj["char_name"].asStringOrNull()
                ?: dataObj["character_name"].asStringOrNull()
                ?: dataObj["title"].asStringOrNull()
                ?: dataObj["bot_name"].asStringOrNull()
                ?: currentObj["name"].asStringOrNull()
                ?: currentObj["char_name"].asStringOrNull()
                ?: "Imported Character"

            val description = dataObj["description"].asStringOrNull()
                ?: dataObj["char_persona"].asStringOrNull()
                ?: dataObj["persona"].asStringOrNull()
                ?: dataObj["character_persona"].asStringOrNull()
                ?: dataObj["char_description"].asStringOrNull()
                ?: dataObj["about"].asStringOrNull()
                ?: currentObj["description"].asStringOrNull()
                ?: currentObj["char_persona"].asStringOrNull()
                ?: ""

            val personality = dataObj["personality"].asStringOrNull()
                ?: dataObj["char_personality"].asStringOrNull()
                ?: currentObj["personality"].asStringOrNull()
                ?: ""

            val scenario = dataObj["scenario"].asStringOrNull()
                ?: dataObj["world_scenario"].asStringOrNull()
                ?: dataObj["char_scenario"].asStringOrNull()
                ?: currentObj["scenario"].asStringOrNull()
                ?: currentObj["world_scenario"].asStringOrNull()
                ?: ""

            val systemPrompt = dataObj["system_prompt"].asStringOrNull()
                ?: dataObj["main_prompt"].asStringOrNull()
                ?: dataObj["custom_system_prompt"].asStringOrNull()
                ?: dataObj["prompt"].asStringOrNull()
                ?: currentObj["system_prompt"].asStringOrNull()
                ?: ""

            val mesExample = dataObj["mes_example"].asStringOrNull()
                ?: dataObj["example_dialogs"].asStringOrNull()
                ?: dataObj["example_dialogue"].asStringOrNull()
                ?: dataObj["examples"].asStringOrNull()
                ?: currentObj["mes_example"].asStringOrNull()
                ?: currentObj["example_dialogs"].asStringOrNull()
                ?: ""

            val firstMes = dataObj["first_mes"].asStringOrNull()
                ?: dataObj["first_message"].asStringOrNull()
                ?: dataObj["char_greeting"].asStringOrNull()
                ?: dataObj["greeting"].asStringOrNull()
                ?: dataObj["initial_message"].asStringOrNull()
                ?: currentObj["first_mes"].asStringOrNull()
                ?: currentObj["first_message"].asStringOrNull()
                ?: currentObj["greeting"].asStringOrNull()
                ?: ""

            val postHistory = dataObj["post_history_instructions"].asStringOrNull()
                ?: dataObj["post_history"].asStringOrNull()
                ?: dataObj["jailbreak"].asStringOrNull()
                ?: currentObj["post_history_instructions"].asStringOrNull()
                ?: ""

            val altGreetingsRaw = dataObj["alternate_greetings"]
                ?: dataObj["alt_greetings"]
                ?: dataObj["group_only_greetings"]
                ?: currentObj["alternate_greetings"]

            val alternateGreetings = when (altGreetingsRaw) {
                is kotlinx.serialization.json.JsonArray -> altGreetingsRaw.mapNotNull { elem ->
                    elem.asStringOrNull() ?: (elem as? JsonObject)?.let { obj ->
                        obj["content"].asStringOrNull()
                            ?: obj["message"].asStringOrNull()
                            ?: obj["text"].asStringOrNull()
                            ?: obj["greeting"].asStringOrNull()
                    }
                }.filter { it.isNotBlank() }
                is kotlinx.serialization.json.JsonPrimitive -> altGreetingsRaw.contentOrNull?.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList()
                else -> emptyList()
            }

            val systemPromptBuilder = StringBuilder()
            if (systemPrompt.isNotBlank()) {
                systemPromptBuilder.append(systemPrompt.trim()).append("\n\n")
            }
            if (description.isNotBlank()) {
                systemPromptBuilder.append("Description:\n").append(description.trim()).append("\n\n")
            }
            if (personality.isNotBlank()) {
                systemPromptBuilder.append("Personality:\n").append(personality.trim()).append("\n\n")
            }
            if (scenario.isNotBlank()) {
                systemPromptBuilder.append("Scenario:\n").append(scenario.trim()).append("\n\n")
            }
            if (mesExample.isNotBlank()) {
                systemPromptBuilder.append("Examples:\n").append(mesExample.trim()).append("\n\n")
            }
            if (postHistory.isNotBlank()) {
                systemPromptBuilder.append("Instructions:\n").append(postHistory.trim()).append("\n\n")
            }

            val presetMessages = if (firstMes.isNotBlank()) {
                listOf(me.rerere.ai.ui.UIMessage(
                    role = me.rerere.ai.core.MessageRole.ASSISTANT,
                    parts = listOf(me.rerere.ai.ui.UIMessagePart.Text(text = firstMes))
                ))
            } else {
                emptyList()
            }

            var assistant = Assistant(
                name = name.ifBlank { "Imported Character" },
                systemPrompt = systemPromptBuilder.toString().trim(),
                presetMessages = presetMessages,
                alternateGreetings = alternateGreetings
            )

            // Avatar handling
            if (avatarBytes != null && context != null) {
                val fileName = "avatar_${assistant.id}_${System.currentTimeMillis()}.png"
                val file = File(context.filesDir, "avatars/$fileName")
                file.parentFile?.mkdirs()
                file.writeBytes(avatarBytes)
                assistant = assistant.copy(
                    avatar = Avatar.Image(url = Uri.fromFile(file).toString()),
                    useAssistantAvatar = true
                )
            } else {
                val avatarUrl = dataObj["avatar"].asStringOrNull() ?: currentObj["avatar"].asStringOrNull()
                if (avatarUrl != null && (avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://"))) {
                    assistant = assistant.copy(
                        avatar = Avatar.Image(url = avatarUrl),
                        useAssistantAvatar = true
                    )
                }
            }

            // Lorebook handling
            val charBookObj = (dataObj["character_book"] as? JsonObject)
                ?: (currentObj["character_book"] as? JsonObject)

            val lorebooks = if (charBookObj != null) {
                parseTavernCharacterBookSafely(charBookObj)?.let { lb ->
                    if (lb.entries.isNotEmpty()) {
                        listOf(LorebookExportV2(version = 2, format = "lastchat", lorebook = lb, entryAttachments = emptyMap()))
                    } else null
                } ?: emptyList()
            } else {
                emptyList()
            }

            if (lorebooks.isNotEmpty()) {
                assistant = assistant.copy(enabledLorebookIds = lorebooks.map { it.lorebook.id }.toSet())
            }

            val exportV1 = if (lorebooks.isNotEmpty()) {
                AssistantExportV1(assistant = assistant, lorebooks = lorebooks)
            } else {
                null
            }

            Pair(assistant, exportV1)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun parseTavernCharacterBookSafely(charBookObj: JsonObject): Lorebook? {
        // 1. Try standard decodeFromJsonElement
        try {
            val book = json.decodeFromJsonElement(com.grexlabs.ai.data.model.TavernCharacterBook.serializer(), charBookObj)
            val lorebook = book.toLorebook()
            if (lorebook.entries.isNotEmpty()) return lorebook
        } catch (e: Exception) {}

        // 2. Fallback manual extraction
        try {
            val name = charBookObj["name"].asStringOrNull() ?: "Imported Lorebook"
            val desc = charBookObj["description"].asStringOrNull() ?: ""
            val entriesArray = charBookObj["entries"] as? kotlinx.serialization.json.JsonArray ?: return null
            val entries = entriesArray.mapNotNull { elem ->
                val entryObj = elem as? JsonObject ?: return@mapNotNull null
                val content = entryObj["content"].asStringOrNull() 
                    ?: entryObj["prompt"].asStringOrNull() 
                    ?: ""
                if (content.isBlank()) return@mapNotNull null
                
                val keys = when (val k = entryObj["keys"]) {
                    is kotlinx.serialization.json.JsonArray -> k.mapNotNull { it.asStringOrNull() }
                    is kotlinx.serialization.json.JsonPrimitive -> k.contentOrNull?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
                    else -> emptyList()
                }
                
                val enabled = (entryObj["enabled"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: true
                val caseSensitive = (entryObj["case_sensitive"] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull?.toBooleanStrictOrNull() ?: false
                val position = entryObj["position"].asStringOrNull() ?: "after_char"
                
                com.grexlabs.ai.data.model.LorebookEntry(
                    name = entryObj["name"].asStringOrNull() ?: keys.firstOrNull() ?: "Entry",
                    prompt = content,
                    enabled = enabled,
                    injectionPosition = if (position == "before_char") com.grexlabs.ai.data.model.InjectionPosition.BEFORE_SYSTEM else com.grexlabs.ai.data.model.InjectionPosition.AFTER_SYSTEM,
                    activationType = com.grexlabs.ai.data.model.LorebookActivationType.KEYWORDS,
                    keywords = keys,
                    caseSensitive = caseSensitive
                )
            }
            if (entries.isEmpty()) return null
            return com.grexlabs.ai.data.model.Lorebook(
                name = name.ifBlank { "Imported Lorebook" },
                description = desc,
                entries = entries
            )
        } catch (e: Exception) {
            return null
        }
    }

    private fun kotlinx.serialization.json.JsonElement?.asStringOrNull(): String? {
        return try {
            if (this is kotlinx.serialization.json.JsonPrimitive) this.contentOrNull else null
        } catch (e: Exception) {
            null
        }
    }
}

@OptIn(ExperimentalEncodingApi::class)
private fun base64Encode(bytes: ByteArray): String = Base64.encode(bytes)

@OptIn(ExperimentalEncodingApi::class)
private fun base64Decode(value: String): ByteArray {
    return decodeBase64OrNull(value) ?: Base64.decode(value)
}

@OptIn(ExperimentalEncodingApi::class)
internal fun decodeBase64OrNull(value: String): ByteArray? {
    try {
        val result = android.util.Base64.decode(value, android.util.Base64.DEFAULT)
        if (result != null && result.isNotEmpty()) return result
    } catch (e: Throwable) {}

    val cleaned = value.replace("\r", "").replace("\n", "").replace(" ", "").trim()
    val missingPadding = (4 - (cleaned.length % 4)) % 4
    val padded = if (missingPadding in 1..3) cleaned + "=".repeat(missingPadding) else cleaned

    try {
        return Base64.Mime.decode(padded)
    } catch (e: Throwable) {}

    try {
        return Base64.Default.decode(padded)
    } catch (e: Throwable) {}

    return null
}





/**
 * Manages custom font files for the app.
 * Handles importing fonts from content URIs, storing them internally,
 * and detecting font features/axes.
 */
class FontFileManager(private val context: Context) {
    
    private val fontsDir: File = context.filesDir.resolve("custom_fonts").also { it.mkdirs() }
    
    /**
     * Import a font file from a content URI to internal storage.
     * @param uri The content URI of the font file
     * @param displayName The display name for the font
     * @return The internal file path, or null on failure
     */
    suspend fun importFont(uri: Uri, displayName: String): String? = withContext(Dispatchers.IO) {
        try {
            val sanitizedName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val extension = getExtension(displayName).ifEmpty { "ttf" }
            val fileName = "${System.currentTimeMillis()}_$sanitizedName.$extension"
            val destFile = File(fontsDir, fileName)
            
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.sink().buffer().outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: run {
                Log.e(TAG, "Failed to open input stream for font")
                return@withContext null
            }
            
            // Verify the font is valid by trying to create a Typeface
            try {
                val typeface = Typeface.createFromFile(destFile)
                if (typeface == null) {
                    Log.e(TAG, "Failed to create typeface from font file")
                    destFile.delete()
                    return@withContext null
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to validate font file", e)
                destFile.delete()
                return@withContext null
            }
            
            Log.d(TAG, "Imported font: ${destFile.absolutePath}")
            destFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import font", e)
            null
        }
    }
    
    /**
     * Delete a custom font file.
     */
    fun deleteFont(internalPath: String): Boolean {
        return try {
            File(internalPath).delete()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete font: $internalPath", e)
            false
        }
    }
    
    /**
     * List all custom fonts stored in internal storage.
     */
    fun listFonts(): List<CustomFontInfo> {
        return fontsDir.listFiles()?.mapNotNull { file ->
            try {
                val typeface = Typeface.createFromFile(file)
                if (typeface != null) {
                    CustomFontInfo(
                        path = file.absolutePath,
                        displayName = extractFontName(file.name),
                        size = file.length(),
                        isVariable = isVariableFont(file),
                        supportedAxes = detectAxesTags(file)
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        } ?: emptyList()
    }
    
    /**
     * Detect variable font axes from a font file.
     * Uses font table parsing for Android 8.0+ or falls back to common axes.
     */
    fun detectFontAxes(fontPath: String): List<FontAxis> {
        val file = File(fontPath)
        if (!file.exists()) return emptyList()
        
        return try {
            // Try to detect axes from font file
            val axes = mutableListOf<FontAxis>()
            
            // Read the font file and parse fvar table for variable fonts
            val axisInfo = parseFvarTable(file)
            if (axisInfo.isNotEmpty()) {
                axes.addAll(axisInfo)
            }
            
            axes
        } catch (e: Exception) {
            Log.e(TAG, "Failed to detect axes for $fontPath", e)
            emptyList()
        }
    }
    
    /**
     * Detect OpenType features from a font file.
     */
    fun detectFontFeatures(fontPath: String): List<FontFeature> {
        val file = File(fontPath)
        if (!file.exists()) return emptyList()
        
        return try {
            // Parse GPOS/GSUB tables for OpenType features
            val features = parseOpenTypeFeatures(file)
            features
        } catch (e: Exception) {
            Log.e(TAG, "Failed to detect features for $fontPath", e)
            emptyList()
        }
    }
    
    /**
     * Get the file bytes for backup/export purposes.
     */
    fun getFontBytes(fontPath: String): ByteArray? {
        return try {
            File(fontPath).readBytes()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read font bytes: $fontPath", e)
            null
        }
    }
    
    /**
     * Restore a font from backup bytes.
     */
    suspend fun restoreFontFromBytes(bytes: ByteArray, displayName: String): String? = withContext(Dispatchers.IO) {
        try {
            val sanitizedName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val fileName = "${System.currentTimeMillis()}_$sanitizedName"
            val destFile = File(fontsDir, fileName)
            
            destFile.sink().buffer().use { output ->
                output.write(bytes)
            }
            
            // Verify the font is valid
            val typeface = Typeface.createFromFile(destFile)
            if (typeface == null) {
                destFile.delete()
                return@withContext null
            }
            
            destFile.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to restore font", e)
            null
        }
    }
    
    // ---- Private helpers ----
    
    private fun getExtension(fileName: String): String {
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex > 0) fileName.substring(dotIndex + 1).lowercase() else ""
    }
    
    private fun extractFontName(fileName: String): String {
        // Remove timestamp prefix and extension
        return fileName
            .substringAfter("_")
            .substringBeforeLast(".")
            .replace("_", " ")
    }
    
    private fun isVariableFont(file: File): Boolean {
        // Check if font has fvar table (variable font indicator)
        return try {
            val bytes = file.inputStream().use { it.readBytes() }
            findTable(bytes, "fvar") != null
        } catch (e: Exception) {
            false
        }
    }
    
    private fun detectAxesTags(file: File): List<String> {
        return try {
            parseFvarTable(file).map { it.tag }
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    /**
     * Parse the 'fvar' table from a font file to extract variable font axes.
     * Reference: https://docs.microsoft.com/en-us/typography/opentype/spec/fvar
     */
    private fun parseFvarTable(file: File): List<FontAxis> {
        val bytes = file.inputStream().use { it.readBytes() }
        val fvarOffset = findTable(bytes, "fvar") ?: return emptyList()
        
        try {
            // fvar table structure:
            // uint16 majorVersion
            // uint16 minorVersion  
            // uint16 axesArrayOffset
            // uint16 reserved
            // uint16 axisCount
            // uint16 axisSize
            // ... axes data
            
            var offset = fvarOffset
            val majorVersion = readUInt16(bytes, offset)
            offset += 2
            val minorVersion = readUInt16(bytes, offset)
            offset += 2
            val axesArrayOffset = readUInt16(bytes, offset)
            offset += 2
            offset += 2 // reserved
            val axisCount = readUInt16(bytes, offset)
            offset += 2
            val axisSize = readUInt16(bytes, offset)
            
            val axes = mutableListOf<FontAxis>()
            var axisOffset = fvarOffset + axesArrayOffset
            
            repeat(axisCount) {
                // Each axis record:
                // Tag axisTag (4 bytes)
                // Fixed minValue (4 bytes)
                // Fixed defaultValue (4 bytes)
                // Fixed maxValue (4 bytes)
                // uint16 flags
                // uint16 axisNameID
                
                val tag = readTag(bytes, axisOffset)
                val minValue = readFixed(bytes, axisOffset + 4)
                val defaultValue = readFixed(bytes, axisOffset + 8)
                val maxValue = readFixed(bytes, axisOffset + 12)
                
                axes.add(FontAxis(
                    tag = tag,
                    name = getAxisName(tag),
                    minValue = minValue,
                    maxValue = maxValue,
                    defaultValue = defaultValue,
                    currentValue = defaultValue
                ))
                
                axisOffset += axisSize
            }
            
            return axes
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse fvar table", e)
            return emptyList()
        }
    }
    
    /**
     * Parse OpenType features from GSUB and GPOS tables.
     */
    private fun parseOpenTypeFeatures(file: File): List<FontFeature> {
        val bytes = file.inputStream().use { it.readBytes() }
        val features = mutableSetOf<String>()
        
        // Check GSUB table (substitution features)
        findTable(bytes, "GSUB")?.let { gsubOffset ->
            features.addAll(parseFeatureList(bytes, gsubOffset))
        }
        
        // Check GPOS table (positioning features)
        findTable(bytes, "GPOS")?.let { gposOffset ->
            features.addAll(parseFeatureList(bytes, gposOffset))
        }
        
        return features.map { tag ->
            FontFeature(
                tag = tag,
                name = getFeatureName(tag),
                enabled = isFeatureEnabledByDefault(tag)
            )
        }
    }
    
    private fun parseFeatureList(bytes: ByteArray, tableOffset: Int): List<String> {
        try {
            // Table header structure (GSUB/GPOS):
            // uint16 majorVersion
            // uint16 minorVersion
            // Offset16 scriptListOffset
            // Offset16 featureListOffset
            // ...
            
            val featureListOffset = readUInt16(bytes, tableOffset + 6)
            val absFeatureListOffset = tableOffset + featureListOffset
            
            val featureCount = readUInt16(bytes, absFeatureListOffset)
            val features = mutableListOf<String>()
            
            repeat(featureCount) { i ->
                // FeatureRecord: Tag featureTag + Offset16 featureOffset
                val recordOffset = absFeatureListOffset + 2 + (i * 6)
                val tag = readTag(bytes, recordOffset)
                features.add(tag)
            }
            
            return features.distinct()
        } catch (e: Exception) {
            return emptyList()
        }
    }
    
    private fun findTable(bytes: ByteArray, tableTag: String): Int? {
        if (bytes.size < 12) return null
        
        val numTables = readUInt16(bytes, 4)
        var offset = 12
        
        repeat(numTables) {
            if (offset + 16 > bytes.size) return null
            val tag = readTag(bytes, offset)
            if (tag == tableTag) {
                return readUInt32(bytes, offset + 8).toInt()
            }
            offset += 16
        }
        return null
    }
    
    private fun readUInt16(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 2 > bytes.size) return 0
        return ((bytes[offset].toInt() and 0xFF) shl 8) or
               (bytes[offset + 1].toInt() and 0xFF)
    }
    
    private fun readUInt32(bytes: ByteArray, offset: Int): Long {
        if (offset < 0 || offset + 4 > bytes.size) return 0L
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
               ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
               ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
               (bytes[offset + 3].toLong() and 0xFF)
    }
    
    private fun readFixed(bytes: ByteArray, offset: Int): Float {
        if (offset < 0 || offset + 4 > bytes.size) return 0f
        // Handle signed integer properly for the integer part
        val intPart = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
        val signedIntPart = if (intPart >= 32768) intPart - 65536 else intPart
        val fracPart = readUInt16(bytes, offset + 2)
        return signedIntPart + (fracPart / 65536f)
    }
    
    private fun readTag(bytes: ByteArray, offset: Int): String {
        if (offset < 0 || offset + 4 > bytes.size) return ""
        return try {
            String(bytes, offset, 4, Charsets.US_ASCII).trim()
        } catch (e: Exception) {
            ""
        }
    }
    
    private fun getAxisName(tag: String): String = when (tag.lowercase()) {
        "wght" -> "Weight"
        "wdth" -> "Width"
        "ital" -> "Italic"
        "slnt" -> "Slant"
        "opsz" -> "Optical Size"
        "grad" -> "Grade"
        "rond" -> "Roundness"
        "ytas" -> "Ascender Height"
        "ytde" -> "Descender Depth"
        "ytuc" -> "Uppercase Height"
        "ytlc" -> "Lowercase Height"
        "xhgt" -> "x-Height"
        "fill" -> "Fill"
        "wonk" -> "Wonky"
        else -> tag.uppercase()
    }
    
    private fun getFeatureName(tag: String): String = when (tag.lowercase()) {
        "liga" -> "Standard Ligatures"
        "dlig" -> "Discretionary Ligatures"
        "hlig" -> "Historical Ligatures"
        "calt" -> "Contextual Alternates"
        "kern" -> "Kerning"
        "smcp" -> "Small Capitals"
        "c2sc" -> "Capitals to Small Caps"
        "swsh" -> "Swash"
        "salt" -> "Stylistic Alternates"
        "ss01" -> "Stylistic Set 1"
        "ss02" -> "Stylistic Set 2"
        "ss03" -> "Stylistic Set 3"
        "ss04" -> "Stylistic Set 4"
        "ss05" -> "Stylistic Set 5"
        "ss06" -> "Stylistic Set 6"
        "ss07" -> "Stylistic Set 7"
        "ss08" -> "Stylistic Set 8"
        "ss09" -> "Stylistic Set 9"
        "ss10" -> "Stylistic Set 10"
        "frac" -> "Fractions"
        "numr" -> "Numerators"
        "dnom" -> "Denominators"
        "sups" -> "Superscript"
        "subs" -> "Subscript"
        "ordn" -> "Ordinals"
        "zero" -> "Slashed Zero"
        "onum" -> "Oldstyle Figures"
        "lnum" -> "Lining Figures"
        "tnum" -> "Tabular Figures"
        "pnum" -> "Proportional Figures"
        "case" -> "Case-Sensitive Forms"
        "cpsp" -> "Capital Spacing"
        "locl" -> "Localized Forms"
        "rlig" -> "Required Ligatures"
        "ccmp" -> "Glyph Composition"
        "aalt" -> "Access All Alternates"
        "titl" -> "Titling"
        else -> tag.uppercase()
    }
    
    private fun isFeatureEnabledByDefault(tag: String): Boolean = when (tag.lowercase()) {
        // These features are typically enabled by default
        "liga", "kern", "calt", "ccmp", "locl", "rlig" -> true
        // These are typically opt-in
        else -> false
    }
}

/**
 * Information about a custom font stored in internal storage.
 */
data class CustomFontInfo(
    val path: String,
    val displayName: String,
    val size: Long,
    val isVariable: Boolean,
    val supportedAxes: List<String>
)



/**
 * Manages persistent storage for auto-fetched model/provider icons.
 * Icons are downloaded once and stored locally for instant loading.
 * 
 * Storage location: filesDir/auto_icons/
 * This is separate from user-chosen icons (filesDir/avatars/) to allow
 * automatic cleanup of unused auto-fetched icons without affecting user choices.
 */
class IconStorageManager private constructor(
    private val context: Context,
    private val httpClient: PlatformHttpClient
) {
    private val iconsDir = File(context.filesDir, "auto_icons")
    private val downloadMutex = Mutex()
    private val activeDownloads = mutableSetOf<String>()
    
    init {
        if (!iconsDir.exists()) {
            iconsDir.mkdirs()
        }
    }
    
    companion object {
        @Volatile
        private var instance: IconStorageManager? = null
        
        fun getInstance(context: Context, httpClient: PlatformHttpClient): IconStorageManager {
            return instance ?: synchronized(this) {
                instance ?: IconStorageManager(context.applicationContext, httpClient).also {
                    instance = it
                }
            }
        }
        
        /**
         * Generate a stable, filesystem-safe key from provider slug and model info.
         * @param providerSlug The provider slug (e.g., "openai", "anthropic")
         * @param modelId The model ID for model-specific icons, null for provider icons
         * @param darkMode Whether this is for dark mode (affects which CDN URL is used)
         */
        fun generateIconKey(providerSlug: String?, modelId: String? = null, darkMode: Boolean = false): String {
            val base = when {
                modelId != null && providerSlug != null -> "${providerSlug}_${modelId.hashCode()}"
                providerSlug != null -> "provider_$providerSlug"
                modelId != null -> "model_${modelId.hashCode()}"
                else -> "unknown"
            }
            // Include dark mode in key since LobeHub has different icons per theme
            return if (darkMode) "${base}_dark" else "${base}_light"
        }
    }
    
    /**
     * Check if a local icon exists for the given key.
     */
    fun hasLocalIcon(iconKey: String): Boolean {
        return getIconFile(iconKey).exists()
    }
    
    /**
     * Get the local file URI for an icon if it exists.
     * Returns a file:// URI that can be used directly with AsyncImage.
     */
    fun getLocalIconUri(iconKey: String): String? {
        val file = getIconFile(iconKey)
        return if (file.exists()) {
            Uri.fromFile(file).toString()
        } else {
            null
        }
    }
    
    /**
     * Get the local File for an icon.
     */
    private fun getIconFile(iconKey: String): File {
        // Sanitize the key for filesystem
        val safeKey = iconKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(iconsDir, "$safeKey.png")
    }
    
    /**
     * Download an icon from URL and save it locally.
     * Returns the local file URI if successful, null otherwise.
     * 
     * This method is thread-safe and prevents duplicate downloads of the same icon.
     */
    suspend fun downloadAndSaveIcon(iconKey: String, url: String): String? {
        // Check if already exists
        getLocalIconUri(iconKey)?.let { return it }
        
        // Prevent concurrent downloads of the same icon
        val shouldDownload = downloadMutex.withLock {
            if (activeDownloads.contains(iconKey)) {
                false
            } else {
                activeDownloads.add(iconKey)
                true
            }
        }
        
        if (!shouldDownload) {
            // Wait for the other download to complete and return the result
            while (downloadMutex.withLock { activeDownloads.contains(iconKey) }) {
                kotlinx.coroutines.delay(50)
            }
            return getLocalIconUri(iconKey)
        }
        
        return try {
            withContext(Dispatchers.IO) {
                val response = httpClient.execute(
                    PlatformHttpRequest(
                        method = "GET",
                        url = url,
                    )
                )
                if (response.statusCode !in 200..299) {
                    null
                } else {
                    val urlPath = Uri.parse(url).encodedPath.orEmpty()
                    val contentType = response.headers.entries
                        .firstOrNull { (name, _) -> name.equals("Content-Type", ignoreCase = true) }
                        ?.value
                        ?.firstOrNull()
                        .orEmpty()
                    val isSvg = urlPath.endsWith(".svg", ignoreCase = true) ||
                            contentType.contains("image/svg", ignoreCase = true) ||
                            contentType.contains("svg+xml", ignoreCase = true)
                    
                    if (isSvg) {
                        val file = getIconFile(iconKey)
                        file.sink().buffer().use { output ->
                            output.write(response.body)
                        }
                        Uri.fromFile(file).toString()
                    } else {
                        val body = response.body
                        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(body, 0, body.size, options)
                        options.inJustDecodeBounds = false
                        options.inSampleSize = calculateInSampleSize(options.outWidth, options.outHeight, 256, 256)
                        val bitmap = BitmapFactory.decodeByteArray(body, 0, body.size, options)
                        if (bitmap != null) {
                            // Resize if too large (max 256x256 for icons)
                            val resized = resizeIfNeeded(bitmap, 256)

                            val file = getIconFile(iconKey)
                            file.sink().buffer().outputStream().use { output ->
                                resized.compress(Bitmap.CompressFormat.PNG, 100, output)
                            }

                            // Recycle bitmaps if we created a new one
                            if (resized != bitmap) {
                                bitmap.recycle()
                            }
                            resized.recycle()

                            Uri.fromFile(file).toString()
                        } else {
                            null
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            downloadMutex.withLock {
                activeDownloads.remove(iconKey)
            }
        }
    }
    
    /**
     * Resize bitmap if larger than maxSize while maintaining aspect ratio.
     */
    private fun resizeIfNeeded(bitmap: Bitmap, maxSize: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        
        if (width <= maxSize && height <= maxSize) {
            return bitmap
        }
        
        val ratio = width.toFloat() / height.toFloat()
        val newWidth: Int
        val newHeight: Int
        
        if (width > height) {
            newWidth = maxSize
            newHeight = (maxSize / ratio).toInt()
        } else {
            newHeight = maxSize
            newWidth = (maxSize * ratio).toInt()
        }
        
        return Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
    }
    
    /**
     * Remove icons that are no longer used.
     * Call this when models/providers are deleted.
     * 
     * @param usedIconKeys Set of icon keys that are still in use
     */
    fun cleanupUnusedIcons(usedIconKeys: Set<String>) {
        try {
            iconsDir.listFiles()?.forEach { file ->
                // Extract key from filename (remove .png extension)
                val fileKey = file.nameWithoutExtension
                if (!usedIconKeys.any { key ->
                    val safeKey = key.replace(Regex("[^a-zA-Z0-9_-]"), "_")
                    safeKey == fileKey
                }) {
                    file.delete()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
    
    /**
     * Get the total size of stored icons in bytes.
     */
    fun getStorageSize(): Long {
        return try {
            iconsDir.listFiles()?.sumOf { it.length() } ?: 0L
        } catch (e: Exception) {
            0L
        }
    }
    
    /**
     * Get the count of stored icons.
     */
    fun getIconCount(): Int {
        return try {
            iconsDir.listFiles()?.size ?: 0
        } catch (e: Exception) {
            0
        }
    }
    
    /**
     * Clear all auto-fetched icons.
     */
    fun clearAllIcons() {
        try {
            iconsDir.listFiles()?.forEach { it.delete() }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (srcHeight > reqHeight || srcWidth > reqWidth) {
            var halfHeight = srcHeight / 2
            var halfWidth = srcWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}

fun Context.openAttachmentUri(uri: Uri, mimeType: String? = null): Boolean {
    val normalizedUri = normalizeAttachmentUriForViewing(uri)
    val resolvedMimeType = mimeType?.takeIf { it.isNotBlank() } ?: getFileMimeType(uri)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (normalizedUri.scheme in listOf("http", "https")) {
            data = normalizedUri
        } else if (resolvedMimeType != null) {
            setDataAndType(normalizedUri, resolvedMimeType)
        } else {
            data = normalizedUri
        }
    }

    return runCatching {
        startActivity(intent)
        true
    }.onFailure { error ->
        Log.e(TAG, "Failed to open attachment: $normalizedUri", error)
        Toast.makeText(this, getString(R.string.open_attachment_failed), Toast.LENGTH_SHORT).show()
    }.getOrDefault(false)
}

private fun Context.normalizeAttachmentUriForViewing(uri: Uri): Uri {
    if (uri.scheme != "file") return uri

    val file = runCatching { uri.toFile() }.getOrNull() ?: return uri
    return runCatching {
        FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
    }.getOrElse {
        uri
    }
}

internal fun resolveAppOwnedFileProviderFile(
    authority: String?,
    encodedPath: String?,
    expectedAuthority: String,
    cacheDir: File,
    filesDir: File,
    externalFilesDir: File?,
): File? {
    if (authority != expectedAuthority || encodedPath.isNullOrBlank()) return null

    val normalizedPath = encodedPath.removePrefix("/")
    val separatorIndex = normalizedPath.indexOf('/')
    if (separatorIndex <= 0) return null

    val rootName = normalizedPath.substring(0, separatorIndex)
    val encodedRelativePath = normalizedPath.substring(separatorIndex + 1)
    val rootDir = when (rootName) {
        "cache" -> cacheDir
        "upload" -> filesDir
        "external_files" -> externalFilesDir ?: return null
        else -> return null
    }
    val relativePath = encodedRelativePath.urlDecode(plusAsSpace = true)
    val candidate = if (relativePath.isBlank()) rootDir else File(rootDir, relativePath)
    val canonicalRoot = rootDir.canonicalFile
    val canonicalCandidate = candidate.canonicalFile

    return canonicalCandidate.takeIf { file ->
        file.path == canonicalRoot.path || file.path.startsWith(canonicalRoot.path + File.separator)
    }
}

fun Context.openOwnedUriInputStream(uri: Uri): InputStream? {
    return when (uri.scheme) {
        "file" -> runCatching { uri.toFile().inputStream() }.getOrNull()
        "content" -> {
            runCatching { contentResolver.openInputStream(uri) }.getOrNull()
                ?: resolveAppOwnedFileProviderFile(
                    authority = uri.authority,
                    encodedPath = uri.encodedPath,
                    expectedAuthority = "${packageName}.fileprovider",
                    cacheDir = cacheDir,
                    filesDir = filesDir,
                    externalFilesDir = getExternalFilesDir(null),
                )?.inputStream()
        }

        "data" -> runCatching {
            val schemeSpecific = uri.schemeSpecificPart
            val meta = schemeSpecific.substringBefore(',').lowercase()
            val payload = schemeSpecific.substringAfter(',', "")
            val bytes = if (meta.contains("base64")) {
                kotlin.io.encoding.Base64.decode(payload)
            } else {
                URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            ByteArrayInputStream(bytes)
        }.getOrNull()

        else -> null
    }
}

/** Characters that are not valid in a file name on the public Downloads folder. */
private fun sanitizeDownloadFileName(raw: String): String {
    val cleaned = raw
        .substringAfterLast('/')
        .substringBefore('?')
        .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
        .trim()
        .trim('.')
        .take(120)
    return cleaned.ifBlank { "lastchat_file" }
}

/**
 * Saves [url] to the device's public Downloads folder.
 *
 * HTTP(S) links are handed to the system [DownloadManager] (visible notification,
 * resumable, survives activity restarts). Local app files (`file://`, `content://`,
 * `android.resource://`, `data:`) cannot be fetched by DownloadManager, so they are
 * copied into the system Downloads collection with [MediaStore] instead.
 */
fun Context.downloadFileToSystem(url: String, fileName: String, mimeType: String? = null) {
    if (url.isBlank()) return
    val fallbackName = url.substringAfterLast('/').substringBefore('?')
    val rawName = fileName.ifBlank { fallbackName }
    // Keep the extension of the source when a display label without one is used.
    val fallbackExtension = fallbackName.substringAfterLast('.', "")
    val nameWithExtension = if (
        !rawName.contains('.') &&
        fallbackExtension.isNotBlank() &&
        !fallbackExtension.contains('/')
    ) {
        "$rawName.$fallbackExtension"
    } else {
        rawName
    }
    val name = sanitizeDownloadFileName(nameWithExtension)
    val uri = runCatching { Uri.parse(url) }.getOrNull()
    when (uri?.scheme?.lowercase()) {
        "http", "https" -> enqueueSystemDownload(uri, name, mimeType)
        null -> Unit
        else -> CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            saveToDownloads(uri, name, mimeType)
        }
    }
}

private fun Context.enqueueSystemDownload(uri: Uri, fileName: String, mimeType: String?) {
    runCatching {
        val request = DownloadManager.Request(uri).apply {
            setTitle(fileName)
            setDescription(getString(R.string.chat_download_started))
            setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            mimeType?.takeIf { it.isNotBlank() }?.let(::setMimeType)
            setAllowedNetworkTypes(
                DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
            )
            setAllowedOverMetered(true)
            setAllowedOverRoaming(true)
            addRequestHeader("User-Agent", "LastChat")
        }
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        manager.enqueue(request)
        Toast.makeText(
            this,
            getString(R.string.chat_download_started),
            Toast.LENGTH_SHORT
        ).show()
    }.onFailure {
        Log.e(TAG, "enqueueSystemDownload failed for $uri", it)
        Toast.makeText(
            this,
            getString(R.string.chat_file_download_failed),
            Toast.LENGTH_SHORT
        ).show()
    }
}

suspend fun Context.saveToDownloads(uri: Uri, fileName: String, mimeType: String? = null) {
    // Check permissions for legacy Android
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            val activity = this.getActivity()
            if (activity != null) {
                withContext(Dispatchers.Main) {
                    ActivityCompat.requestPermissions(
                        activity,
                        arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE),
                        112 // Request code for downloads
                    )
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@saveToDownloads,
                        getString(R.string.downloads_permission_required),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            return
        }
    }

    val safeFileName = sanitizeDownloadFileName(fileName)
    withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolvedMimeType = resolveDownloadMimeType(uri, safeFileName, mimeType)
                var saved = false
                // Some OEMs reject "Download" but accept "Download/"; try both.
                for (relativePath in listOf(
                    Environment.DIRECTORY_DOWNLOADS,
                    Environment.DIRECTORY_DOWNLOADS + "/",
                )) {
                    val contentValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, safeFileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, resolvedMimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val dstUri = runCatching {
                        contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                    }.getOrNull() ?: continue
                    try {
                        val source = openOwnedUriInputStream(uri)
                            ?: error("Could not read the source file")
                        source.use { input ->
                            contentResolver.openOutputStream(dstUri)?.use { output ->
                                input.copyTo(output)
                            } ?: error("Could not open the download entry")
                        }
                        contentValues.clear()
                        contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                        contentResolver.update(dstUri, contentValues, null, null)
                        saved = true
                        break
                    } catch (e: Exception) {
                        Log.w(TAG, "MediaStore download failed (path=$relativePath), retrying", e)
                        runCatching { contentResolver.delete(dstUri, null, null) }
                    }
                }
                if (saved) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@saveToDownloads,
                            getString(R.string.downloads_saved, safeFileName),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@saveToDownloads,
                            getString(R.string.downloads_create_entry_failed),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                downloadsDir.mkdirs()
                val destFile = File(downloadsDir, safeFileName)
                val input = openOwnedUriInputStream(uri)
                    ?: error("Could not read the source file")
                input.use { source ->
                    destFile.outputStream().use { output -> source.copyTo(output) }
                }

                // Notify media scanner
                @Suppress("DEPRECATION")
                val mediaScanIntent = Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
                mediaScanIntent.data = Uri.fromFile(destFile)
                sendBroadcast(mediaScanIntent)

                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@saveToDownloads,
                        getString(R.string.downloads_saved, safeFileName),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save file to downloads", e)
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@saveToDownloads,
                    getString(R.string.downloads_save_failed, e.message ?: ""),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

private fun Context.resolveDownloadMimeType(uri: Uri, fileName: String, requested: String?): String {
    requested?.takeIf { it.isNotBlank() }?.let { return it }
    contentResolver.getType(uri)?.takeIf { it.isNotBlank() }?.let { return it }
    val extension = fileName.substringAfterLast('.', "").lowercase()
    if (extension.isNotBlank()) {
        android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(extension)
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
    }
    return "application/octet-stream"
}

@OptIn(ExperimentalEncodingApi::class)
suspend fun Context.saveMessageImage(image: String) = withContext(Dispatchers.IO) {
    val activity = getActivity()
    if (activity == null) {
        Log.e(TAG, "saveMessageImage: no Activity attached; cannot save to gallery")
        return@withContext
    }
    when {
        image.startsWith("data:image") -> {
            val byteArray = Base64.decode(image.substringAfter("base64,").toByteArray())
            val bitmap = decodeBitmapWithBounds(byteArray, 2048, 2048)
            bitmap?.let { exportImage(activity, it) }
        }

        image.startsWith("file:") -> {
            val file = image.toUri().toFile()
            exportImageFile(activity, file)
        }

        image.startsWith("content:") -> {
            // Handle content:// URIs (used by FileProvider for Python sandbox files)
            // Copy bytes directly to gallery to preserve original format
            val uri = image.toUri()
            openOwnedUriInputStream(uri)?.use { inputStream ->
                val fileName = "LastChat_${System.currentTimeMillis()}.png"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    // Android 10+ use MediaStore API
                    val contentValues = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES)
                    }
                    val destUri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    if (destUri != null) {
                        contentResolver.openOutputStream(destUri)?.use { outputStream ->
                            inputStream.copyTo(outputStream)
                        } ?: throw IllegalStateException("Failed to open output stream for MediaStore")
                    } else {
                        throw IllegalStateException("Failed to create MediaStore entry")
                    }
                } else {
                    // Android 9 and below: write to Pictures directory
                    @Suppress("DEPRECATION")
                    val imagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                    val destFile = java.io.File(imagesDir, fileName)
                    destFile.sink().buffer().outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    // Notify media scanner
                    @Suppress("DEPRECATION")
                    val mediaScanIntent = android.content.Intent(android.content.Intent.ACTION_MEDIA_SCANNER_SCAN_FILE)
                    mediaScanIntent.data = android.net.Uri.fromFile(destFile)
                    sendBroadcast(mediaScanIntent)
                }
                Log.i(TAG, "saveMessageImage: Saved content:// image to gallery: $fileName")
            } ?: throw IllegalStateException("Failed to open input stream from content URI: $image")
        }

        image.startsWith("http") -> {
            kotlin.runCatching { // Use runCatching to handle potential network exceptions
                val client = GlobalContext.get().get<PlatformHttpClient>()
                val response = client.execute(
                    PlatformHttpRequest(
                        method = "GET",
                        url = image,
                    )
                )

                if (response.statusCode == 200) {
                    val bitmap = decodeBitmapWithBounds(response.body, 2048, 2048)
                    bitmap?.let { exportImage(activity, it) }
                } else {
                    Log.e(
                        TAG,
                        "saveMessageImage: Failed to download image from $image, response code: ${response.statusCode}"
                    )
                    null // Return null on failure
                }
            }.getOrNull() // Return null if any exception occurs during download
        }

        else -> error("Invalid image format")
    }
}

fun Context.createChatFilesByContents(uris: List<Uri>): List<Uri> {
    val newUris = mutableListOf<Uri>()
    val dir = this.filesDir.resolve("upload")
    if (!dir.exists()) {
        dir.mkdirs()
    }
    uris.forEach { uri ->
        val fileName = buildUploadFileName(
            originalName = getFileNameFromUri(uri),
            mimeType = getFileMimeType(uri)
        )
        val file = dir.resolve(fileName)
        if (!file.exists()) {
            file.createNewFile()
        }
        val newUri = file.toUri()
        runCatching {
            openUriInputStream(uri)?.use { inputStream ->
                file.sink().buffer().outputStream().use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
            } ?: error("Unable to open input stream for $uri")
            newUris.add(newUri)
        }.onFailure {
            it.printStackTrace()
            Log.e(TAG, "createChatFilesByContents: Failed to save image from $uri", it)
        }
    }
    return newUris
}

fun Context.getFileNameFromUri(uri: Uri): String? {
    if (uri.scheme == "file") {
        return runCatching { uri.toFile().name }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')
    }
    var fileName: String? = null
    val projection = arrayOf(
        OpenableColumns.DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME // 优先尝试 DocumentProvider 标准列
    )
    contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        // 移动到第一行结果
        if (cursor.moveToFirst()) {
            // 尝试获取 DocumentsContract.Document.COLUMN_DISPLAY_NAME 的索引
            val documentDisplayNameIndex =
                cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            if (documentDisplayNameIndex != -1) {
                fileName = cursor.getString(documentDisplayNameIndex)
            } else {
                // 如果 DocumentProvider 标准列不存在，尝试 OpenableColumns.DISPLAY_NAME
                val openableDisplayNameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (openableDisplayNameIndex != -1) {
                    fileName = cursor.getString(openableDisplayNameIndex)
                }
            }
        }
    }
    // 如果查询失败或没有获取到名称，fileName 会保持 null
    return fileName ?: uri.lastPathSegment?.substringAfterLast('/')
}

fun Context.getFileMimeType(uri: Uri): String? {
    val contentType = when (uri.scheme) {
        "content" -> contentResolver.getType(uri)
        "file" -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(
            uri.toFile().extension.lowercase().takeIf { it.isNotBlank() }
        )

        else -> null
    }
    if (contentType != null) {
        return contentType
    }
    val extension = getFileNameFromUri(uri)
        ?.substringAfterLast('.', "")
        ?.lowercase()
        ?.takeIf { it.isNotBlank() }
    return extension?.let { MimeTypeMap.getSingleton().getMimeTypeFromExtension(it) }
}

fun Context.getImagesDir(): File {
    val dir = this.filesDir.resolve("images")
    if (!dir.exists()) {
        dir.mkdirs()
    }
    return dir
}

fun Context.createImageFileFromBase64(base64Data: String, filePath: String): File {
    val data = if (base64Data.startsWith("data:image")) {
        base64Data.substringAfter("base64,")
    } else {
        base64Data
    }

    val byteArray = Base64.decode(data.toByteArray())
    val file = File(filePath)
    file.parentFile?.mkdirs()
    file.sink().buffer().use { output ->
        output.write(byteArray)
    }
    return file
}

private fun Context.openUriInputStream(uri: Uri): InputStream? {
    return when (uri.scheme) {
        "file", "content" -> openOwnedUriInputStream(uri)
        else -> null
    }
}

private fun buildUploadFileName(originalName: String?, mimeType: String?): String {
    val extension = originalName
        ?.substringAfterLast('.', "")
        ?.takeIf { it.isNotBlank() && it != originalName }
        ?.lowercase()
        ?: mimeType
            ?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
            ?.takeIf { it.isNotBlank() }
            ?.lowercase()
    val safeBaseName = sanitizeUploadBaseName(originalName?.substringBeforeLast('.', originalName))
    return buildString {
        append(safeBaseName)
        append('-')
        append(Uuid.random())
        extension?.let {
            append('.')
            append(it)
        }
    }
}

private fun sanitizeUploadBaseName(rawName: String?): String {
    val cleaned = rawName
        ?.replace(Regex("[^A-Za-z0-9._-]+"), "-")
        ?.trim('-', '.', '_')
        ?.take(48)
    return cleaned?.takeIf { it.isNotBlank() } ?: "upload"
}

private fun decodeBitmapWithBounds(data: ByteArray, maxWidth: Int, maxHeight: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(data, 0, data.size, options)
    options.inJustDecodeBounds = false
    options.inSampleSize = calculateInSampleSize(options.outWidth, options.outHeight, maxWidth, maxHeight)
    return BitmapFactory.decodeByteArray(data, 0, data.size, options)
}

private fun calculateInSampleSize(srcWidth: Int, srcHeight: Int, reqWidth: Int, reqHeight: Int): Int {
    var inSampleSize = 1
    if (srcHeight > reqHeight || srcWidth > reqWidth) {
        var halfHeight = srcHeight / 2
        var halfWidth = srcWidth / 2
        while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
            inSampleSize *= 2
        }
    }
    return inSampleSize
}

data class DownloadProgress(
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val status: Int = -1,
    val localUri: String? = null
) {
    val progress: Float
        get() = if (totalBytes > 0) bytesDownloaded.toFloat() / totalBytes.toFloat() else 0f
}

