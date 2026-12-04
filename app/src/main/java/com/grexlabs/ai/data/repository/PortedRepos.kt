package com.grexlabs.ai.data.repository

import android.app.usage.StorageStatsManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Process
import android.os.storage.StorageManager
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.net.toFile
import androidx.core.net.toUri
import com.grexlabs.ai.AppScope
import com.grexlabs.ai.data.ai.transformers.OcrStatus
import com.grexlabs.ai.data.ai.transformers.OcrTransformer
import com.grexlabs.ai.data.datastore.Settings
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.db.dao.ChatAttachmentDao
import com.grexlabs.ai.data.db.dao.ConversationAttachmentRefDao
import com.grexlabs.ai.data.db.dao.ConversationDAO
import com.grexlabs.ai.data.db.entity.ChatAttachmentEntity
import com.grexlabs.ai.data.db.entity.ConversationAttachmentRefEntity
import com.grexlabs.ai.data.db.entity.ConversationEntity
import com.grexlabs.ai.data.model.AppStorageSnapshot
import com.grexlabs.ai.data.model.Avatar
import com.grexlabs.ai.data.model.ChatAttachmentKind
import com.grexlabs.ai.data.model.ChatAttachmentOcrStatus
import com.grexlabs.ai.data.model.ChatAttachmentState
import com.grexlabs.ai.data.model.ChatStorageSettings
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.model.OtherUploadFile
import com.grexlabs.ai.data.model.StorageCategoryUsage
import com.grexlabs.ai.data.model.buildChatAttachmentMetadata
import com.grexlabs.ai.data.model.chatAttachmentDisplayName
import com.grexlabs.ai.data.model.chatAttachmentId
import com.grexlabs.ai.data.model.chatAttachmentKind
import com.grexlabs.ai.data.model.chatAttachmentMimeHint
import com.grexlabs.ai.data.model.chatAttachmentOcrText
import com.grexlabs.ai.data.model.chatAttachmentState
import com.grexlabs.ai.data.model.chatAttachmentUrl
import com.grexlabs.ai.utils.ImageUtils
import com.grexlabs.ai.utils.JsonInstant
import com.grexlabs.ai.utils.OwnedFileDirectory
import com.grexlabs.ai.utils.getFileMimeType
import com.grexlabs.ai.utils.getFileNameFromUri
import com.grexlabs.ai.utils.getOwnedDirectory
import com.grexlabs.ai.utils.importOwnedFile
import com.grexlabs.ai.utils.jsonPrimitiveOrNull
import com.grexlabs.ai.utils.resolveOwnedFile
import com.grexlabs.ai.web.WebUploadRegistry
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.time.Instant
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import com.grexlabs.ai.data.model.MessageNode
import me.rerere.ai.ui.UIMessagePart
import me.rerere.common.android.appTempFolder
import okio.Buffer
import okio.buffer
import okio.sink
import okio.source
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

// ---- AppStorageRepository.kt ----
private const val TAG_AppStorageRe = "AppStorageRepo"

private const val CATEGORY_CHAT = "chat_attachments"
private const val CATEGORY_ASSISTANT_MEDIA = "assistant_media"
private const val CATEGORY_LOREBOOK_MEDIA = "lorebook_media"
private const val CATEGORY_GENERATED_MEDIA = "generated_media"
private const val CATEGORY_WORKSPACES = "workspaces"
private const val CATEGORY_ICONS_AND_FONTS = "icons_and_fonts"
private const val CATEGORY_DATABASES = "databases"
private const val CATEGORY_ICON_CACHE = "icon_cache"
private const val CATEGORY_OCR_CACHE = "ocr_cache"
private const val CATEGORY_TEMP_FILES = "temp_files"
private const val CATEGORY_APP_CACHE = "app_cache"
private const val CATEGORY_CODE_CACHE = "code_cache"
private const val CATEGORY_OTHER_UPLOADS = "other_uploads"
private const val CATEGORY_OTHER_APP_DATA = "other_app_data"

private data class AppPackageStorageStats(
    val appBytes: Long = 0L,
    val dataBytes: Long = 0L,
    val cacheBytes: Long = 0L,
)

private data class AppStorageAuditState(
    val packageStats: AppPackageStorageStats = AppPackageStorageStats(),
    val categoriesExcludingChat: List<StorageCategoryUsage> = emptyList(),
    val isScanning: Boolean = true,
)

@OptIn(ExperimentalAtomicApi::class)
class AppStorageRepository(
    private val context: Context,
    private val settingsStore: SettingsStore,
    private val chatAttachmentRepository: ChatAttachmentRepository,
    private val appScope: AppScope,
) {
    private val auditState = MutableStateFlow(AppStorageAuditState())
    private val initialScanStarted = AtomicBoolean(false)

    fun observeSnapshot(): Flow<AppStorageSnapshot> {
        ensureInitialScan()
        return combine(
            chatAttachmentRepository.observeStorageSummary(),
            auditState,
        ) { chatSummary, audit ->
            val dataAndCacheBudget = (audit.packageStats.dataBytes + audit.packageStats.cacheBytes)
                .coerceAtLeast(0L)
            val knownBytes = chatSummary.overview.totalSizeBytes + audit.categoriesExcludingChat.sumOf { it.bytes }
            val remainderBytes = (dataAndCacheBudget - knownBytes).coerceAtLeast(0L)
            val categories = buildList {
                add(
                    StorageCategoryUsage(
                        id = CATEGORY_CHAT,
                        label = "Chat attachments",
                        bytes = chatSummary.overview.totalSizeBytes,
                    )
                )
                addAll(audit.categoriesExcludingChat.filter { it.bytes > 0L })
                if (remainderBytes > 0L) {
                    add(
                        StorageCategoryUsage(
                            id = CATEGORY_OTHER_APP_DATA,
                            label = "Other app data",
                            bytes = remainderBytes,
                        )
                    )
                }
            }
            AppStorageSnapshot(
                totalBytes = audit.packageStats.appBytes + audit.packageStats.dataBytes + audit.packageStats.cacheBytes,
                appBytes = audit.packageStats.appBytes,
                dataBytes = audit.packageStats.dataBytes,
                cacheBytes = audit.packageStats.cacheBytes,
                chatBytes = chatSummary.overview.totalSizeBytes,
                chatCount = chatSummary.overview.totalCount,
                categories = categories,
                isScanning = audit.isScanning || chatSummary.isSyncing,
            )
        }
    }

    suspend fun refreshNow() = withContext(Dispatchers.IO) {
        scanStorage()
    }

    suspend fun clearCategory(categoryId: String) = withContext(Dispatchers.IO) {
        when (categoryId) {
            CATEGORY_TEMP_FILES -> context.appTempFolder.deleteRecursively()
            CATEGORY_OCR_CACHE -> {
                context.cacheDir.resolve("pdf_ocr").deleteRecursively()
                context.cacheDir.resolve("ocr_cache.json").delete()
            }

            CATEGORY_ICON_CACHE -> context.filesDir.resolve("icon_cache").deleteRecursively()
            else -> return@withContext
        }
        scanStorage()
    }

    suspend fun listOtherUploadFiles(): List<OtherUploadFile> = withContext(Dispatchers.IO) {
        val uploadDir = context.filesDir.resolve("upload")
        if (!uploadDir.exists()) {
            return@withContext emptyList()
        }
        val protectedPaths = collectProtectedUploadPaths()
        runCatching {
            uploadDir.walkTopDown()
                .filter { it.isFile }
                .mapNotNull { file ->
                    val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return@mapNotNull null
                    val canonicalPath = runCatching { canonicalFile.canonicalPath }.getOrNull() ?: return@mapNotNull null
                    if (canonicalPath in protectedPaths) {
                        return@mapNotNull null
                    }
                    val fileUri = Uri.fromFile(canonicalFile)
                    val mime = context.getFileMimeType(fileUri)
                    OtherUploadFile(
                        path = canonicalPath,
                        uri = fileUri.toString(),
                        displayName = canonicalFile.name,
                        mime = mime,
                        sizeBytes = canonicalFile.length(),
                        modifiedAt = canonicalFile.lastModified(),
                        isImage = mime?.startsWith("image/") == true,
                    )
                }
                .sortedWith(
                    compareByDescending<OtherUploadFile> { it.modifiedAt }
                        .thenByDescending { it.sizeBytes }
                        .thenBy { it.displayName.lowercase() }
                )
                .toList()
        }.getOrElse { error ->
            Log.e(TAG_AppStorageRe, "Failed to inspect other uploads", error)
            emptyList()
        }
    }

    suspend fun deleteOtherUploadFile(path: String): Boolean = withContext(Dispatchers.IO) {
        val uploadDir = context.filesDir.resolve("upload")
        val targetFile = runCatching { File(path).canonicalFile }.getOrNull() ?: return@withContext false
        val targetPath = runCatching { targetFile.canonicalPath }.getOrNull() ?: return@withContext false
        if (!targetFile.exists() || !targetFile.isFile || !targetFile.isInside(uploadDir)) {
            return@withContext false
        }
        if (targetPath in collectProtectedUploadPaths()) {
            return@withContext false
        }
        val deleted = runCatching { targetFile.delete() }.getOrDefault(false)
        if (deleted) {
            scanStorage()
        }
        deleted
    }

    suspend fun deleteAllOtherUploadFiles(): Int = withContext(Dispatchers.IO) {
        val orphanFiles = listOtherUploadFiles()
        var deletedCount = 0
        orphanFiles.forEach { file ->
            val deleted = runCatching { File(file.path).delete() }.getOrDefault(false)
            if (deleted) {
                deletedCount += 1
            }
        }
        if (deletedCount > 0) {
            scanStorage()
        }
        deletedCount
    }

    suspend fun deleteFilesIfUnreferenced(
        fileRefs: Collection<String>,
    ): Int = withContext(Dispatchers.IO) {
        if (fileRefs.isEmpty()) {
            return@withContext 0
        }
        val protectedPaths = collectProtectedFilePaths(root = context.filesDir)
        val targets = fileRefs.mapNotNull { fileRef -> resolveManagedFileRef(fileRef, context) }
            .mapNotNull { file -> runCatching { file.canonicalFile }.getOrNull() }
            .filter { file -> file.exists() && file.isFile && file.isInside(context.filesDir) }
            .distinctBy { file -> runCatching { file.canonicalPath }.getOrNull().orEmpty() }

        var deletedCount = 0
        targets.forEach { file ->
            val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return@forEach
            if (canonicalPath in protectedPaths) {
                return@forEach
            }
            val deleted = runCatching { file.delete() }.getOrDefault(false)
            if (deleted) {
                deletedCount += 1
            }
        }
        if (deletedCount > 0) {
            scanStorage()
        }
        deletedCount
    }

    private fun ensureInitialScan() {
        if (!initialScanStarted.compareAndSet(false, true)) {
            return
        }
        appScope.launch(Dispatchers.IO) {
            scanStorage()
        }
    }

    private suspend fun scanStorage() {
        auditState.update { it.copy(isScanning = true) }
        try {
            migrateLegacyOwnedUploadFiles()
            chatAttachmentRepository.indexAllConversationAttachments()
            val trackedAttachmentPaths = chatAttachmentRepository.getTrackedAttachmentFilePaths()
            val chatUsageBytes = chatAttachmentRepository.getUsageSnapshot().sumOf { it.sizeBytes }
            val categories = buildCategoryBreakdown(trackedAttachmentPaths)
            val packageStats = queryPackageStats().withFallbackDataBytes(
                fallbackDataAndCacheBytes = chatUsageBytes + categories.sumOf { it.bytes }
            )
            auditState.value = AppStorageAuditState(
                packageStats = packageStats,
                categoriesExcludingChat = categories,
                isScanning = false,
            )
        } catch (error: Exception) {
            Log.e(TAG_AppStorageRe, "Failed to scan app storage", error)
            auditState.update { it.copy(isScanning = false) }
        }
    }

    private suspend fun migrateLegacyOwnedUploadFiles() {
        val settings = settingsStore.settingsFlow.value
        if (settings.init) {
            return
        }

        val migrationCache = mutableMapOf<Pair<OwnedFileDirectory, String>, String>()
        val migratedSourceUrls = linkedSetOf<String>()
        var hasChanges = false

        val migratedAssistants = settings.assistants.map { assistant ->
            val migratedAvatar = when (val avatar = assistant.avatar) {
                is Avatar.Image -> migrateUploadUrlIfNeeded(
                    sourceUrl = avatar.url,
                    directory = OwnedFileDirectory.AVATAR,
                    migrationCache = migrationCache,
                    migratedSourceUrls = migratedSourceUrls,
                )?.let { Avatar.Image(url = it) } ?: avatar

                else -> avatar
            }
            val migratedBackground = migrateUploadUrlIfNeeded(
                sourceUrl = assistant.background,
                directory = OwnedFileDirectory.ASSISTANT_BACKGROUND,
                migrationCache = migrationCache,
                migratedSourceUrls = migratedSourceUrls,
            )
            if (migratedAvatar != assistant.avatar || (migratedBackground != null && migratedBackground != assistant.background)) {
                hasChanges = true
                assistant.copy(
                    avatar = migratedAvatar,
                    background = migratedBackground ?: assistant.background,
                )
            } else {
                assistant
            }
        }

        val migratedLorebooks = settings.lorebooks.map { lorebook ->
            val migratedCover = when (val cover = lorebook.cover) {
                is Avatar.Image -> migrateUploadUrlIfNeeded(
                    sourceUrl = cover.url,
                    directory = OwnedFileDirectory.LOREBOOK_COVER,
                    migrationCache = migrationCache,
                    migratedSourceUrls = migratedSourceUrls,
                )?.let { Avatar.Image(url = it) } ?: cover

                else -> cover
            }
            val migratedEntries = lorebook.entries.map { entry ->
                val migratedAttachments = entry.attachments.map { attachment ->
                    val migratedUrl = migrateUploadUrlIfNeeded(
                        sourceUrl = attachment.url,
                        directory = OwnedFileDirectory.LOREBOOK_ATTACHMENT,
                        migrationCache = migrationCache,
                        migratedSourceUrls = migratedSourceUrls,
                    )
                    if (migratedUrl != null && migratedUrl != attachment.url) {
                        hasChanges = true
                        attachment.copy(url = migratedUrl)
                    } else {
                        attachment
                    }
                }
                if (migratedAttachments != entry.attachments) {
                    hasChanges = true
                    entry.copy(attachments = migratedAttachments)
                } else {
                    entry
                }
            }
            if (migratedCover != lorebook.cover || migratedEntries != lorebook.entries) {
                hasChanges = true
                lorebook.copy(
                    cover = migratedCover,
                    entries = migratedEntries,
                    updatedAt = System.currentTimeMillis(),
                )
            } else {
                lorebook
            }
        }

        if (!hasChanges) {
            return
        }

        val updatedSettings = settings.copy(
            assistants = migratedAssistants,
            lorebooks = migratedLorebooks,
        )
        settingsStore.update { updatedSettings }

        val stillReferencedUploadUrls = collectLegacyUploadUrls(updatedSettings)
        migratedSourceUrls.forEach { sourceUrl ->
            if (sourceUrl in stillReferencedUploadUrls) {
                return@forEach
            }
            val sourceFile = sourceUrl.toOwnedFileOrNull(context) ?: return@forEach
            if (!sourceFile.exists() || chatAttachmentRepository.hasTrackedAttachmentFile(sourceFile)) {
                return@forEach
            }
            sourceFile.delete()
        }
    }

    private suspend fun migrateUploadUrlIfNeeded(
        sourceUrl: String?,
        directory: OwnedFileDirectory,
        migrationCache: MutableMap<Pair<OwnedFileDirectory, String>, String>,
        migratedSourceUrls: MutableSet<String>,
    ): String? {
        val normalizedUrl = sourceUrl?.takeIf { it.isNotBlank() } ?: return null
        val sourceFile = normalizedUrl.toOwnedFileOrNull(context) ?: return null
        if (!sourceFile.exists() || !sourceFile.isInside(context.filesDir.resolve("upload"))) {
            return null
        }
        val cacheKey = directory to normalizedUrl
        migrationCache[cacheKey]?.let { return it }
        val migratedUri = context.importOwnedFile(
            sourceUri = Uri.fromFile(sourceFile),
            directory = directory,
            fileNameHint = sourceFile.name,
            mimeHint = context.getFileMimeType(Uri.fromFile(sourceFile)),
        ) ?: return null
        migratedSourceUrls += normalizedUrl
        return migratedUri.toString().also { migrationCache[cacheKey] = it }
    }

    private fun collectLegacyUploadUrls(settings: Settings): Set<String> {
        return buildSet {
            settings.assistants.forEach { assistant ->
                (assistant.avatar as? Avatar.Image)
                    ?.url
                    ?.takeIf { it.toOwnedFileOrNull(context)?.isInside(context.filesDir.resolve("upload")) == true }
                    ?.let(::add)
                assistant.background
                    ?.takeIf { it.toOwnedFileOrNull(context)?.isInside(context.filesDir.resolve("upload")) == true }
                    ?.let(::add)
            }
            settings.lorebooks.forEach { lorebook ->
                (lorebook.cover as? Avatar.Image)
                    ?.url
                    ?.takeIf { it.toOwnedFileOrNull(context)?.isInside(context.filesDir.resolve("upload")) == true }
                    ?.let(::add)
                lorebook.entries.forEach { entry ->
                    entry.attachments.forEach { attachment ->
                        attachment.url
                            .takeIf { it.toOwnedFileOrNull(context)?.isInside(context.filesDir.resolve("upload")) == true }
                            ?.let(::add)
                    }
                }
            }
        }
    }

    private suspend fun buildCategoryBreakdown(
        trackedAttachmentPaths: Set<String>,
    ): List<StorageCategoryUsage> = withContext(Dispatchers.IO) {
        val uploadDir = context.filesDir.resolve("upload")
        val protectedUploadPaths = trackedAttachmentPaths + collectProtectedUploadPaths(excludeTrackedChatPaths = true)
        val assistantMediaBytes = safeDirectoryBytes(context.getOwnedDirectory(OwnedFileDirectory.AVATAR)) +
            safeDirectoryBytes(context.getOwnedDirectory(OwnedFileDirectory.ASSISTANT_BACKGROUND))
        val lorebookMediaBytes = safeDirectoryBytes(context.getOwnedDirectory(OwnedFileDirectory.LOREBOOK_COVER)) +
            safeDirectoryBytes(context.getOwnedDirectory(OwnedFileDirectory.LOREBOOK_ATTACHMENT))
        val generatedMediaBytes = safeDirectoryBytes(context.filesDir.resolve("images")) +
            safeDirectoryBytes(context.filesDir.resolve("chat_files"))
        val workspacesBytes = safeDirectoryBytes(context.filesDir.resolve("workspaces"))
        val iconsAndFontsBytes = safeDirectoryBytes(context.filesDir.resolve("auto_icons")) +
            safeDirectoryBytes(context.filesDir.resolve("custom_icons")) +
            safeDirectoryBytes(context.filesDir.resolve("custom_fonts"))
        val databaseBytes = safeDirectoryBytes(context.getDatabasePath("rikka_hub").parentFile) +
            safeDirectoryBytes(context.filesDir.parentFile?.resolve("shared_prefs")) +
            safeDirectoryBytes(context.noBackupFilesDir)
        val iconCacheBytes = safeDirectoryBytes(context.filesDir.resolve("icon_cache"))
        val ocrCacheBytes = safeDirectoryBytes(context.cacheDir.resolve("pdf_ocr")) +
            safeFileBytes(context.cacheDir.resolve("ocr_cache.json"))
        val tempBytes = safeDirectoryBytes(context.appTempFolder)
        val cacheBytes = safeDirectoryBytes(
            context.cacheDir,
            excludedRoots = setOf(
                context.cacheDir.resolve("pdf_ocr"),
                context.appTempFolder,
            ),
            excludedFiles = setOf(context.cacheDir.resolve("ocr_cache.json")),
        )
        val codeCacheBytes = safeDirectoryBytes(context.codeCacheDir)
        val otherUploadBytes = safeDirectoryBytes(uploadDir, excludedCanonicalPaths = protectedUploadPaths)

        listOf(
            StorageCategoryUsage(CATEGORY_ASSISTANT_MEDIA, "Assistant media", assistantMediaBytes),
            StorageCategoryUsage(CATEGORY_LOREBOOK_MEDIA, "Lorebook media", lorebookMediaBytes),
            StorageCategoryUsage(CATEGORY_GENERATED_MEDIA, "Generated media", generatedMediaBytes),
            StorageCategoryUsage(CATEGORY_WORKSPACES, "Workspaces", workspacesBytes),
            StorageCategoryUsage(CATEGORY_ICONS_AND_FONTS, "Icons and fonts", iconsAndFontsBytes),
            StorageCategoryUsage(CATEGORY_DATABASES, "Settings and database", databaseBytes),
            StorageCategoryUsage(CATEGORY_ICON_CACHE, "Icon disk cache", iconCacheBytes, clearable = true),
            StorageCategoryUsage(CATEGORY_OCR_CACHE, "OCR and PDF cache", ocrCacheBytes, clearable = true),
            StorageCategoryUsage(CATEGORY_TEMP_FILES, "Temporary files", tempBytes, clearable = true),
            StorageCategoryUsage(CATEGORY_APP_CACHE, "App cache", cacheBytes),
            StorageCategoryUsage(CATEGORY_CODE_CACHE, "Code cache", codeCacheBytes),
            StorageCategoryUsage(CATEGORY_OTHER_UPLOADS, "Other uploads", otherUploadBytes),
        ).filter { it.bytes > 0L }
    }

    private fun queryPackageStats(): AppPackageStorageStats {
        return runCatching {
            val storageManager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            val statsManager = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
            if (storageManager == null || statsManager == null) {
                return@runCatching AppPackageStorageStats()
            }
            val uuid = storageManager.getUuidForPath(context.filesDir)
            val stats = statsManager.queryStatsForPackage(uuid, context.packageName, Process.myUserHandle())
            AppPackageStorageStats(
                appBytes = stats.appBytes,
                dataBytes = stats.dataBytes,
                cacheBytes = stats.cacheBytes,
            )
        }.getOrElse { error ->
            Log.w(TAG_AppStorageRe, "Falling back to scanned storage totals", error)
            AppPackageStorageStats()
        }
    }

    private suspend fun collectProtectedUploadPaths(
        excludeTrackedChatPaths: Boolean = false,
    ): Set<String> = withContext(Dispatchers.IO) {
        collectProtectedFilePaths(
            root = context.filesDir.resolve("upload"),
            excludeTrackedChatPaths = excludeTrackedChatPaths,
        )
    }

    private suspend fun collectProtectedFilePaths(
        root: File? = null,
        excludeTrackedChatPaths: Boolean = false,
    ): Set<String> = withContext(Dispatchers.IO) {
        val protectedPaths = mutableSetOf<String>()
        if (!excludeTrackedChatPaths) {
            protectedPaths += chatAttachmentRepository.getTrackedAttachmentFilePaths().filterToRoot(root)
        }
        protectedPaths += collectSettingsReferencedFilePaths(
            settings = settingsStore.settingsFlow.value,
            root = root ?: context.filesDir,
        )
        protectedPaths += collectActiveWebUploadPaths(root = root)
        protectedPaths
    }

    private fun collectSettingsReferencedFilePaths(
        settings: Settings,
        root: File,
    ): Set<String> {
        if (settings.init) {
            return emptySet()
        }
        val element = JsonInstant.encodeToJsonElement(Settings.serializer(), settings)
        return buildSet {
            collectFilePathsFromJson(
                element = element,
                root = root,
                collector = this,
            )
        }
    }

    private fun collectFilePathsFromJson(
        element: JsonElement,
        root: File,
        collector: MutableSet<String>,
    ) {
        when (element) {
            is JsonObject -> element.values.forEach { value ->
                collectFilePathsFromJson(
                    element = value,
                    root = root,
                    collector = collector,
                )
            }

            is JsonArray -> element.forEach { value ->
                collectFilePathsFromJson(
                    element = value,
                    root = root,
                    collector = collector,
                )
            }

            else -> {
                val value = element.jsonPrimitiveOrNull
                    ?.takeIf { it.isString }
                    ?.content
                    ?.takeIf { it.isNotBlank() }
                    ?: return
                val file = value.toOwnedFileOrNull(context) ?: return
                val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return
                if (!canonicalFile.exists() || !canonicalFile.isInside(root)) {
                    return
                }
                collector += runCatching { canonicalFile.canonicalPath }.getOrNull() ?: return
            }
        }
    }

    private fun collectActiveWebUploadPaths(
        root: File? = null,
    ): Set<String> {
        val uploadDir = root ?: context.filesDir.resolve("upload")
        return WebUploadRegistry.listRelativePaths().mapNotNullTo(mutableSetOf()) { relativePath ->
            val file = context.filesDir.resolve(relativePath)
            val canonicalFile = runCatching { file.canonicalFile }.getOrNull() ?: return@mapNotNullTo null
            if (!canonicalFile.exists() || !canonicalFile.isInside(uploadDir)) {
                return@mapNotNullTo null
            }
            runCatching { canonicalFile.canonicalPath }.getOrNull()
        }
    }
}

private fun resolveManagedFileRef(
    value: String,
    context: Context,
): File? {
    val trimmed = value.trim()
    if (trimmed.isBlank()) {
        return null
    }
    return trimmed.toOwnedFileOrNull(context)
        ?: runCatching { File(trimmed) }.getOrNull()
}

private fun Set<String>.filterToRoot(
    root: File?,
): Set<String> {
    if (root == null) {
        return this
    }
    val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: return emptySet()
    return filterTo(mutableSetOf()) { path ->
        val file = runCatching { File(path).canonicalFile }.getOrNull() ?: return@filterTo false
        file.isInside(canonicalRoot)
    }
}

private fun String.toOwnedFileOrNull(context: Context): File? {
    return runCatching { Uri.parse(this) }.getOrNull()?.let(context::resolveStorageFile)
}

private fun Context.resolveStorageFile(uri: Uri): File? {
    return when (uri.scheme) {
        "file" -> runCatching { uri.toFile() }.getOrNull()
        "content" -> resolveOwnedFile(uri)
        else -> null
    }
}

private fun AppPackageStorageStats.withFallbackDataBytes(
    fallbackDataAndCacheBytes: Long,
): AppPackageStorageStats {
    if (appBytes != 0L || dataBytes != 0L || cacheBytes != 0L) {
        return this
    }
    return copy(dataBytes = fallbackDataAndCacheBytes.coerceAtLeast(0L))
}

private fun File.isInside(root: File): Boolean {
    val canonicalRoot = runCatching { root.canonicalFile }.getOrNull() ?: return false
    val canonicalFile = runCatching { canonicalFile }.getOrNull() ?: return false
    val rootPath = canonicalRoot.path
    val filePath = canonicalFile.path
    return filePath == rootPath || filePath.startsWith(rootPath + File.separator)
}

private fun safeDirectoryBytes(
    directory: File?,
    excludedRoots: Set<File> = emptySet(),
    excludedFiles: Set<File> = emptySet(),
    excludedCanonicalPaths: Set<String> = emptySet(),
): Long {
    if (directory == null || !directory.exists()) {
        return 0L
    }
    val normalizedExcludedRoots = excludedRoots.mapNotNullTo(mutableSetOf()) { root ->
        runCatching { root.canonicalPath }.getOrNull()
    }
    val normalizedExcludedFiles = excludedFiles.mapNotNullTo(mutableSetOf()) { file ->
        runCatching { file.canonicalPath }.getOrNull()
    }
    return runCatching {
        directory.walkTopDown()
            .onEnter { candidate ->
                val candidatePath = runCatching { candidate.canonicalPath }.getOrNull() ?: return@onEnter true
                normalizedExcludedRoots.none { excludedRoot ->
                    candidatePath == excludedRoot || candidatePath.startsWith(excludedRoot + File.separator)
                }
            }
            .filter { it.isFile }
            .sumOf { file ->
                val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return@sumOf 0L
                if (canonicalPath in normalizedExcludedFiles || canonicalPath in excludedCanonicalPaths) {
                    0L
                } else {
                    file.length()
                }
            }
    }.getOrDefault(0L)
}

private fun safeFileBytes(file: File?): Long {
    if (file == null || !file.exists() || !file.isFile) {
        return 0L
    }
    return file.length()
}

// ---- ChatAttachmentManager.kt ----
object ChatAttachmentManager : KoinComponent {
    private val repository: ChatAttachmentRepository by inject()

    suspend fun importChatFiles(uris: List<Uri>): List<Uri> = repository.importChatFiles(uris)

    suspend fun importChatFile(
        uri: Uri,
        fileNameHint: String? = null,
        mimeHint: String? = null,
    ): ImportedChatFile? = repository.importChatFile(
        sourceUri = uri,
        fileNameHint = fileNameHint,
        mimeHint = mimeHint,
    )

    suspend fun copyOrReuseUrl(url: String): String = repository.copyOrReuseUrl(url)
}

// ---- ChatAttachmentRepository.kt ----
private const val CHAT_UPLOAD_PREFIX = "chat-"
private const val TAG_ChatAttachme = "ChatAttachmentRepo"

data class ImportedChatFile(
    val uri: Uri,
    val fileName: String,
    val mime: String?,
)

data class ChatAttachmentUsage(
    val id: String,
    val uri: String,
    val displayName: String,
    val mime: String,
    val kind: ChatAttachmentKind,
    val sha256: String,
    val sizeBytes: Long,
    val width: Int?,
    val height: Int?,
    val referenceCount: Int,
    val lastUsedAt: Long?,
    val deleted: Boolean,
    val ocrStatus: ChatAttachmentOcrStatus,
)

data class ChatStorageOverview(
    val totalCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val duplicateSizeBytes: Long = 0L,
)

data class ChatStorageSummary(
    val overview: ChatStorageOverview = ChatStorageOverview(),
    val isSyncing: Boolean = true,
)

@OptIn(ExperimentalAtomicApi::class)
class ChatAttachmentRepository(
    private val context: Context,
    private val chatAttachmentDao: ChatAttachmentDao,
    private val conversationAttachmentRefDao: ConversationAttachmentRefDao,
    private val conversationDao: ConversationDAO,
    private val settingsStore: SettingsStore,
    private val appScope: AppScope,
) {
    private val storageSyncCount = MutableStateFlow(0)
    private val initialStorageSyncStarted = AtomicBoolean(false)

    fun observeAttachmentUsage(): Flow<List<ChatAttachmentUsage>> {
        return combine(
            chatAttachmentDao.observeAll(),
            conversationAttachmentRefDao.observeAll(),
            conversationDao.getAllLight(),
        ) { attachments, refs, conversations ->
            val lastUsedByConversationId = conversations.associateBy({ it.id }, { it.updateAt })
            val refsByAttachment = refs.groupBy { it.attachmentId }
            attachments
                .filter { !it.deleted }
                .map { attachment ->
                    val attachmentRefs = refsByAttachment[attachment.id].orEmpty()
                    ChatAttachmentUsage(
                        id = attachment.id,
                        uri = attachment.toUriString(),
                        displayName = attachment.displayName.ifBlank { attachment.toDefaultDisplayName() },
                        mime = attachment.mime,
                        kind = attachment.kindAsEnum(),
                        sha256 = attachment.sha256,
                        sizeBytes = attachment.sizeBytes,
                        width = attachment.width,
                        height = attachment.height,
                        referenceCount = attachmentRefs.size,
                        lastUsedAt = attachmentRefs.maxOfOrNull { ref ->
                            lastUsedByConversationId[ref.conversationId] ?: 0L
                        }?.takeIf { it > 0L },
                        deleted = attachment.deleted,
                        ocrStatus = attachment.ocrStatusAsEnum(),
                    )
                }
                .sortedWith(compareByDescending<ChatAttachmentUsage> { it.lastUsedAt ?: 0L }.thenByDescending { it.sizeBytes })
        }
    }

    fun observeOverview(): Flow<ChatStorageOverview> {
        return observeAttachmentUsage().map { usage ->
            val duplicateBytes = usage
                .groupBy { attachment -> attachment.sha256 }
                .values
                .sumOf { duplicates -> duplicates.drop(1).sumOf { it.sizeBytes } }
            ChatStorageOverview(
                totalCount = usage.size,
                totalSizeBytes = usage.sumOf { it.sizeBytes },
                duplicateSizeBytes = duplicateBytes,
            )
        }
    }

    fun observeStorageSummary(): Flow<ChatStorageSummary> {
        ensureStorageSummarySync()
        return combine(
            observeOverview(),
            storageSyncCount,
        ) { overview, syncCount ->
            ChatStorageSummary(
                overview = overview,
                isSyncing = syncCount > 0,
            )
        }
    }

    suspend fun getUsageSnapshot(): List<ChatAttachmentUsage> = withContext(Dispatchers.IO) {
        val attachments = chatAttachmentDao.getAll()
        val refs = conversationAttachmentRefDao.getAll()
        val conversations = conversationDao.getAllLight().first()
        val lastUsedByConversationId = conversations.associateBy({ it.id }, { it.updateAt })
        val refsByAttachment = refs.groupBy { it.attachmentId }
        attachments
            .filter { !it.deleted }
            .map { attachment ->
                val attachmentRefs = refsByAttachment[attachment.id].orEmpty()
                ChatAttachmentUsage(
                    id = attachment.id,
                    uri = attachment.toUriString(),
                    displayName = attachment.displayName.ifBlank { attachment.toDefaultDisplayName() },
                    mime = attachment.mime,
                    kind = attachment.kindAsEnum(),
                    sha256 = attachment.sha256,
                    sizeBytes = attachment.sizeBytes,
                    width = attachment.width,
                    height = attachment.height,
                    referenceCount = attachmentRefs.size,
                    lastUsedAt = attachmentRefs.maxOfOrNull { ref ->
                        lastUsedByConversationId[ref.conversationId] ?: 0L
                    }?.takeIf { it > 0L },
                    deleted = attachment.deleted,
                    ocrStatus = attachment.ocrStatusAsEnum(),
                )
            }
            .sortedWith(compareByDescending<ChatAttachmentUsage> { it.lastUsedAt ?: 0L }.thenByDescending { it.sizeBytes })
    }

    suspend fun getTrackedAttachmentFilePaths(): Set<String> = withContext(Dispatchers.IO) {
        chatAttachmentDao.getAll()
            .filter { !it.deleted && it.filePath.isNotBlank() }
            .map { attachment -> File(attachment.filePath).canonicalPath }
            .toSet()
    }

    suspend fun hasTrackedAttachmentFile(file: File): Boolean = withContext(Dispatchers.IO) {
        val canonicalPath = runCatching { file.canonicalPath }.getOrNull() ?: return@withContext false
        chatAttachmentDao.getAll().any { attachment ->
            val attachmentPath = attachment.filePath.takeIf { it.isNotBlank() } ?: return@any false
            runCatching { File(attachmentPath).canonicalPath }.getOrNull() == canonicalPath
        }
    }

    suspend fun importChatFiles(uris: List<Uri>): List<Uri> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            runCatching {
                importChatFile(uri)?.uri
            }.onFailure { error ->
                android.util.Log.w("ChatAttachmentRepository", "Failed to import chat attachment: $uri", error)
            }.getOrNull()
        }
    }

    suspend fun importChatFile(
        sourceUri: Uri,
        fileNameHint: String? = null,
        mimeHint: String? = null,
    ): ImportedChatFile? = withContext(Dispatchers.IO) {
        val mime = mimeHint ?: context.getFileMimeType(sourceUri).orEmpty()
        val kind = resolveKind(mime)
        val displayName = fileNameHint ?: context.getFileNameFromUri(sourceUri) ?: "file"
        val settings = settingsStore.settingsFlow.value.chatStorage
        val storedEntity = when (kind) {
            ChatAttachmentKind.IMAGE -> storeImageAttachment(sourceUri, displayName, mime, settings)
            else -> storeBinaryAttachment(sourceUri, displayName, mime, kind)
        } ?: return@withContext null

        ImportedChatFile(
            uri = storedEntity.toUri(),
            fileName = displayName,
            mime = mime.ifBlank { storedEntity.mime },
        )
    }

    suspend fun copyOrReuseUrl(url: String): String = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return@withContext url
        if (uri.scheme == "file" && isInsideChatUploadDirectory(uri.toFile())) {
            return@withContext importChatFile(uri)?.uri?.toString() ?: url
        }
        importChatFile(uri)?.uri?.toString() ?: url
    }

    suspend fun syncConversationAttachments(conversation: Conversation): Conversation = withContext(Dispatchers.IO) {
        var hasChanges = false
        val attachmentIds = linkedSetOf<String>()
        val updatedNodes = conversation.messageNodes.map { node ->
            val updatedMessages = node.messages.map { message ->
                val updatedParts = message.parts.map { part ->
                    val synchronizedPart = synchronizePart(part)
                    synchronizedPart.chatAttachmentId()?.let { attachmentIds += it }
                    if (synchronizedPart != part) {
                        hasChanges = true
                    }
                    synchronizedPart
                }
                if (updatedParts != message.parts) {
                    message.copy(parts = updatedParts)
                } else {
                    message
                }
            }
            if (updatedMessages != node.messages) {
                node.copy(messages = updatedMessages)
            } else {
                node
            }
        }
        replaceConversationRefs(conversation.id.toString(), attachmentIds)
        if (hasChanges) {
            conversation.copy(messageNodes = updatedNodes)
        } else {
            conversation
        }
    }

    suspend fun removeConversationReferences(conversationId: Uuid) = withContext(Dispatchers.IO) {
        conversationAttachmentRefDao.deleteConversationRefs(conversationId.toString())
        cleanupOrphans()
    }

    suspend fun deleteAttachment(attachmentId: String) = withContext(Dispatchers.IO) {
        markAttachmentDeleted(attachmentId)
        cleanupOrphans()
    }

    suspend fun ensureAttachmentOcr(
        attachmentId: String,
        onBeforeProviderCall: (suspend () -> Unit)? = null,
    ): String? = withContext(Dispatchers.IO) {
        val attachment = chatAttachmentDao.getById(attachmentId) ?: return@withContext null
        if (attachment.deleted || attachment.kindAsEnum() != ChatAttachmentKind.IMAGE) {
            return@withContext null
        }
        if (!attachment.ocrText.isNullOrBlank()) {
            return@withContext attachment.ocrText
        }
        val file = attachment.filePath.takeIf { it.isNotBlank() }?.let(::File)
        if (file == null || !file.exists()) {
            chatAttachmentDao.update(
                attachment.copy(
                    ocrStatus = ChatAttachmentOcrStatus.FAILED.name,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            return@withContext null
        }
        chatAttachmentDao.update(
            attachment.copy(
                ocrStatus = ChatAttachmentOcrStatus.PENDING.name,
                updatedAt = System.currentTimeMillis(),
            )
        )
        val result = OcrTransformer.performOcrWithMetadata(
            part = UIMessagePart.Image(file.toUri().toString()),
            onBeforeProviderCall = onBeforeProviderCall,
        )
        val updatedAttachment = when (result.status) {
            OcrStatus.SUCCESS, OcrStatus.CACHE_HIT -> attachment.copy(
                ocrText = result.promptText,
                ocrStatus = ChatAttachmentOcrStatus.SUCCESS.name,
                updatedAt = System.currentTimeMillis(),
            )
            OcrStatus.UNAVAILABLE -> attachment.copy(
                ocrStatus = ChatAttachmentOcrStatus.UNAVAILABLE.name,
                updatedAt = System.currentTimeMillis(),
            )
            OcrStatus.FAILED -> attachment.copy(
                ocrStatus = ChatAttachmentOcrStatus.FAILED.name,
                updatedAt = System.currentTimeMillis(),
            )
            else -> attachment
        }
        chatAttachmentDao.update(updatedAttachment)
        if (!updatedAttachment.ocrText.isNullOrBlank()) {
            refreshAttachmentMetadataInConversations(updatedAttachment.id)
        }
        updatedAttachment.ocrText
    }

    suspend fun resolveAttachmentOcrText(
        part: UIMessagePart.Image,
        ensureAvailable: Boolean,
        onBeforeProviderCall: (suspend () -> Unit)? = null,
    ): String? = withContext(Dispatchers.IO) {
        part.chatAttachmentOcrText()?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val attachment = resolveAttachmentForPart(part) ?: return@withContext null
        if (!attachment.ocrText.isNullOrBlank()) {
            return@withContext attachment.ocrText
        }
        if (!ensureAvailable) {
            return@withContext null
        }
        ensureAttachmentOcr(
            attachmentId = attachment.id,
            onBeforeProviderCall = onBeforeProviderCall,
        )
    }

    suspend fun runMaintenance() = withContext(Dispatchers.IO) {
        runWithStorageSyncing {
            indexAllConversationAttachments()
            compactOversizedImages()
            canonicalizeDuplicateAttachments()
            autoDeleteOldImages()
            cleanupOrphans()
        }
    }

    suspend fun indexAllConversationAttachments() = withContext(Dispatchers.IO) {
        conversationDao.getAll().first().forEach { entity ->
            val conversation = entity.toConversation()
            val syncedConversation = syncConversationAttachments(conversation)
            if (syncedConversation != conversation) {
                conversationDao.update(syncedConversation.toEntity())
            }
        }
    }

    suspend fun discardImportedUri(uri: Uri) = withContext(Dispatchers.IO) {
        val file = runCatching { uri.toFile() }.getOrNull() ?: return@withContext
        if (!isInsideChatUploadDirectory(file)) {
            return@withContext
        }
        val attachment = chatAttachmentDao.getByFilePath(file.absolutePath)
        if (attachment == null) {
            file.delete()
            return@withContext
        }
        val references = conversationAttachmentRefDao.getConversationIdsForAttachment(attachment.id)
        if (references.isEmpty()) {
            file.takeIf { it.exists() && isInsideChatUploadDirectory(it) }?.delete()
            chatAttachmentDao.deleteById(attachment.id)
        }
    }

    private suspend fun synchronizePart(part: UIMessagePart): UIMessagePart {
        val kind = part.chatAttachmentKind() ?: return part
        val currentAttachment = resolveAttachmentForPart(part)
        val attachment = when {
            currentAttachment != null -> currentAttachment
            else -> {
                val rawUrl = part.chatAttachmentUrl() ?: return part
                val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return part
                val sourceDisplayName = part.chatAttachmentDisplayName()
                    ?: context.getFileNameFromUri(uri)
                    ?: when (kind) {
                        ChatAttachmentKind.IMAGE -> "Image"
                        ChatAttachmentKind.DOCUMENT -> "File"
                        ChatAttachmentKind.VIDEO -> "Video"
                        ChatAttachmentKind.AUDIO -> "Audio"
                    }
                if (uri.scheme == "file") {
                    val file = runCatching { uri.toFile() }.getOrNull()
                    if (file != null && isInsideChatUploadDirectory(file)) {
                        indexExistingAttachmentFile(
                            file = file,
                            displayName = sourceDisplayName,
                            mimeHint = part.chatAttachmentMimeHint() ?: context.getFileMimeType(uri),
                            kindHint = kind,
                        )
                    } else {
                        importChatFile(
                            sourceUri = uri,
                            fileNameHint = sourceDisplayName,
                            mimeHint = part.chatAttachmentMimeHint() ?: context.getFileMimeType(uri),
                        )?.uri?.let { importedUri ->
                            chatAttachmentDao.getByFilePath(importedUri.toFile().absolutePath)
                        }
                    }
                } else {
                    importChatFile(
                        sourceUri = uri,
                        fileNameHint = sourceDisplayName,
                        mimeHint = part.chatAttachmentMimeHint() ?: context.getFileMimeType(uri),
                    )?.uri?.let { importedUri ->
                        chatAttachmentDao.getByFilePath(importedUri.toFile().absolutePath)
                    }
                }
            }
        } ?: return part

        return part.withAttachmentEntity(attachment)
    }

    private suspend fun replaceConversationRefs(
        conversationId: String,
        attachmentIds: Set<String>,
    ) {
        conversationAttachmentRefDao.deleteConversationRefs(conversationId)
        if (attachmentIds.isNotEmpty()) {
            conversationAttachmentRefDao.insertAll(
                attachmentIds.map { attachmentId ->
                    ConversationAttachmentRefEntity(
                        conversationId = conversationId,
                        attachmentId = attachmentId,
                    )
                }
            )
        }
    }

    private suspend fun cleanupOrphans() {
        val referencedAttachmentIds = conversationAttachmentRefDao.getAll()
            .map { it.attachmentId }
            .toSet()

        chatAttachmentDao.getAll()
            .filter { it.id !in referencedAttachmentIds }
            .forEach { attachment ->
                attachment.filePath
                    .takeIf { it.isNotBlank() }
                    ?.let(::File)
                    ?.takeIf { it.exists() && isInsideChatUploadDirectory(it) }
                    ?.delete()
                chatAttachmentDao.deleteById(attachment.id)
            }
    }

    private suspend fun markAttachmentDeleted(attachmentId: String) {
        val attachment = chatAttachmentDao.getById(attachmentId) ?: return
        val newState = if (
            attachment.kindAsEnum() == ChatAttachmentKind.IMAGE &&
            !attachment.ocrText.isNullOrBlank()
        ) {
            ChatAttachmentState.ARCHIVED
        } else {
            ChatAttachmentState.DELETED
        }

        val conversationIds = conversationAttachmentRefDao.getConversationIdsForAttachment(attachmentId)
        conversationIds.forEach { conversationId ->
            val entity = conversationDao.getConversationById(conversationId) ?: return@forEach
            val conversation = entity.toConversation()
            val rewritten = conversation.rewriteAttachmentParts(
                predicate = { part -> part.chatAttachmentId() == attachmentId },
                updatePart = { part ->
                    part.withAttachmentEntity(
                        attachment = attachment.copy(deleted = true),
                        state = newState,
                        overrideUrl = "",
                    )
                }
            )
            if (rewritten != conversation) {
                conversationDao.update(rewritten.toEntity())
            }
        }

        conversationAttachmentRefDao.deleteAttachmentRefs(attachmentId)
        chatAttachmentDao.update(
            attachment.copy(
                deleted = true,
                updatedAt = System.currentTimeMillis(),
            )
        )
    }

    private suspend fun refreshAttachmentMetadataInConversations(attachmentId: String) {
        val attachment = chatAttachmentDao.getById(attachmentId) ?: return
        val conversationIds = conversationAttachmentRefDao.getConversationIdsForAttachment(attachmentId)
        conversationIds.forEach { conversationId ->
            val entity = conversationDao.getConversationById(conversationId) ?: return@forEach
            val conversation = entity.toConversation()
            val updatedConversation = conversation.rewriteAttachmentParts(
                predicate = { part -> part.chatAttachmentId() == attachmentId },
                updatePart = { part ->
                    part.withAttachmentEntity(
                        attachment = attachment,
                        state = if (attachment.deleted) ChatAttachmentState.DELETED else part.chatAttachmentState(),
                        overrideUrl = if (attachment.deleted) "" else attachment.toUriString(),
                    )
                }
            )
            if (updatedConversation != conversation) {
                conversationDao.update(updatedConversation.toEntity())
            }
        }
    }

    private suspend fun resolveAttachmentForPart(part: UIMessagePart): ChatAttachmentEntity? {
        part.chatAttachmentId()?.let { attachmentId ->
            chatAttachmentDao.getById(attachmentId)?.let { return it }
        }
        val url = part.chatAttachmentUrl() ?: return null
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (uri.scheme != "file") {
            return null
        }
        val file = runCatching { uri.toFile() }.getOrNull() ?: return null
        return chatAttachmentDao.getByFilePath(file.absolutePath)
    }

    private fun resolveKind(mime: String): ChatAttachmentKind {
        return when {
            mime.startsWith("image/") -> ChatAttachmentKind.IMAGE
            mime.startsWith("video/") -> ChatAttachmentKind.VIDEO
            mime.startsWith("audio/") -> ChatAttachmentKind.AUDIO
            else -> ChatAttachmentKind.DOCUMENT
        }
    }

    private suspend fun storeImageAttachment(
        sourceUri: Uri,
        displayName: String,
        mime: String,
        settings: ChatStorageSettings,
    ): ChatAttachmentEntity? {
        val existingFile = if (sourceUri.scheme == "file") {
            runCatching { sourceUri.toFile() }.getOrNull()
        } else {
            null
        }
        if (existingFile != null && isInsideChatUploadDirectory(existingFile)) {
            chatAttachmentDao.getByFilePath(existingFile.absolutePath)?.let { return it }
        }

        val longEdgeLimit = settings.imageMaxLongEdgePx?.takeIf { it > 0 }
        val imageInfo = ImageUtils.getImageInfo(context, sourceUri)
        val effectiveMime = mime.ifBlank { imageInfo?.mimeType.orEmpty() }.ifBlank { "image/png" }

        if (longEdgeLimit == null) {
            val file = getUploadDirectory().resolve(
                buildStoredFileName(displayName, effectiveMime)
            )
            val input = openInputStream(sourceUri) ?: return null
            val copyResult = copyAndHash(input, file) ?: return null
            val existing = chatAttachmentDao.getActiveBySha256(copyResult.sha256)
            if (existing != null) {
                file.delete()
                return existing
            }
            val entity = ChatAttachmentEntity(
                id = Uuid.random().toString(),
                filePath = file.absolutePath,
                displayName = displayName,
                sha256 = copyResult.sha256,
                mime = effectiveMime,
                kind = ChatAttachmentKind.IMAGE.name,
                sizeBytes = file.length(),
                width = imageInfo?.width,
                height = imageInfo?.height,
                ocrStatus = ChatAttachmentOcrStatus.NONE.name,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            )
            chatAttachmentDao.insert(entity)
            return entity
        }

        val bitmap = ImageUtils.loadOptimizedBitmap(
            context = context,
            uri = sourceUri,
            maxSize = longEdgeLimit.coerceAtLeast(1024),
        ) ?: return storeBinaryAttachment(
            sourceUri = sourceUri,
            displayName = displayName,
            mime = effectiveMime,
            kind = ChatAttachmentKind.IMAGE,
        )?.copy(kind = ChatAttachmentKind.IMAGE.name)

        val scaledBitmap = scaleBitmapIfNeeded(bitmap, longEdgeLimit)
        val preserveAlpha = scaledBitmap.hasAlpha()
        val outputMime = if (preserveAlpha) "image/png" else "image/jpeg"
        val outputBuffer = Buffer()
        outputBuffer.outputStream().use { output ->
            scaledBitmap.compress(
                if (preserveAlpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,
                if (preserveAlpha) 100 else 90,
                output,
            )
        }
        val outputBytes = outputBuffer.readByteArray()
        if (scaledBitmap !== bitmap) {
            scaledBitmap.recycle()
        }
        bitmap.recycle()

        val sha = sha256(outputBytes)
        chatAttachmentDao.getActiveBySha256(sha)?.let { return it }

        val file = getUploadDirectory().resolve(
            buildStoredFileName(
                displayName = displayName,
                mime = outputMime,
            )
        )
        file.sink().buffer().use { output ->
            output.write(outputBytes)
        }
        // Use inJustDecodeBounds to get dimensions without allocating a full bitmap
        val outputBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(outputBytes, 0, outputBytes.size, outputBounds)
        val entity = ChatAttachmentEntity(
            id = Uuid.random().toString(),
            filePath = file.absolutePath,
            displayName = displayName,
            sha256 = sha,
            mime = outputMime,
            kind = ChatAttachmentKind.IMAGE.name,
            sizeBytes = file.length(),
            width = outputBounds.outWidth.takeIf { it > 0 } ?: imageInfo?.width,
            height = outputBounds.outHeight.takeIf { it > 0 } ?: imageInfo?.height,
            ocrStatus = ChatAttachmentOcrStatus.NONE.name,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        chatAttachmentDao.insert(entity)
        return entity
    }

    private suspend fun storeBinaryAttachment(
        sourceUri: Uri,
        displayName: String,
        mime: String,
        kind: ChatAttachmentKind,
    ): ChatAttachmentEntity? {
        val existingFile = if (sourceUri.scheme == "file") {
            runCatching { sourceUri.toFile() }.getOrNull()
        } else {
            null
        }
        if (existingFile != null && isInsideChatUploadDirectory(existingFile)) {
            chatAttachmentDao.getByFilePath(existingFile.absolutePath)?.let { return it }
        }

        val file = getUploadDirectory().resolve(
            buildStoredFileName(displayName, mime)
        )
        val input = openInputStream(sourceUri) ?: return null
        val copyResult = copyAndHash(input, file) ?: return null
        val existing = chatAttachmentDao.getActiveBySha256(copyResult.sha256)
        if (existing != null) {
            file.delete()
            return existing
        }

        val entity = ChatAttachmentEntity(
            id = Uuid.random().toString(),
            filePath = file.absolutePath,
            displayName = displayName,
            sha256 = copyResult.sha256,
            mime = mime.ifBlank { "application/octet-stream" },
            kind = kind.name,
            sizeBytes = file.length(),
            width = null,
            height = null,
            ocrStatus = ChatAttachmentOcrStatus.NONE.name,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        chatAttachmentDao.insert(entity)
        return entity
    }

    private suspend fun compactOversizedImages() {
        val maxLongEdge = settingsStore.settingsFlow.value.chatStorage.imageMaxLongEdgePx?.takeIf { it > 0 }
            ?: return
        chatAttachmentDao.getAll()
            .filter { !it.deleted && it.kindAsEnum() == ChatAttachmentKind.IMAGE }
            .forEach { attachment ->
                val currentLongEdge = maxOf(attachment.width ?: 0, attachment.height ?: 0)
                if (currentLongEdge in 1..maxLongEdge) {
                    return@forEach
                }
                val file = attachment.filePath.takeIf { it.isNotBlank() }?.let(::File)
                if (file == null || !file.exists()) {
                    return@forEach
                }
                val replacement = storeImageAttachment(
                    sourceUri = file.toUri(),
                    displayName = attachment.displayName.ifBlank { attachment.toDefaultDisplayName() },
                    mime = attachment.mime,
                    settings = settingsStore.settingsFlow.value.chatStorage,
                ) ?: return@forEach
                if (replacement.id != attachment.id) {
                    repointAttachmentReferences(attachment.id, replacement)
                }
            }
    }

    private suspend fun canonicalizeDuplicateAttachments() {
        val duplicates = chatAttachmentDao.getAll()
            .filter { !it.deleted }
            .groupBy { it.sha256 }
            .values
            .filter { it.size > 1 }

        duplicates.forEach { group ->
            val canonical = group.minByOrNull { it.createdAt } ?: return@forEach
            group.filter { it.id != canonical.id }.forEach { duplicate ->
                repointAttachmentReferences(duplicate.id, canonical)
            }
        }
    }

    private suspend fun autoDeleteOldImages() {
        val days = settingsStore.settingsFlow.value.chatStorage.autoDeleteChatImagesAfterDays?.takeIf { it > 0 }
            ?: return
        val cutoffTime = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        val conversationsById = conversationDao.getAllLight().first().associateBy { it.id }
        chatAttachmentDao.getAll()
            .filter { !it.deleted && it.kindAsEnum() == ChatAttachmentKind.IMAGE }
            .forEach { attachment ->
                val lastConversationUpdate = conversationAttachmentRefDao
                    .getConversationIdsForAttachment(attachment.id)
                    .mapNotNull { conversationId -> conversationsById[conversationId]?.updateAt }
                    .maxOrNull()
                    ?: return@forEach
                if (lastConversationUpdate >= cutoffTime) {
                    return@forEach
                }
                markAttachmentDeleted(attachment.id)
            }
    }

    private fun ensureStorageSummarySync() {
        if (!initialStorageSyncStarted.compareAndSet(false, true)) {
            return
        }

        storageSyncCount.update { it + 1 }
        appScope.launch(Dispatchers.IO) {
            try {
                indexAllConversationAttachments()
            } catch (error: Exception) {
                Log.e(TAG_ChatAttachme, "Failed to reconcile chat attachments for storage stats", error)
            } finally {
                storageSyncCount.update { (it - 1).coerceAtLeast(0) }
            }
        }
    }

    private suspend fun <T> runWithStorageSyncing(
        block: suspend () -> T,
    ): T {
        storageSyncCount.update { it + 1 }
        return try {
            block()
        } finally {
            storageSyncCount.update { (it - 1).coerceAtLeast(0) }
        }
    }

    private fun isInsideChatUploadDirectory(file: File): Boolean {
        val uploadDir = getUploadDirectory()
        return runCatching {
            file.canonicalPath.startsWith(uploadDir.canonicalPath)
        }.getOrDefault(false)
    }

    private suspend fun indexExistingAttachmentFile(
        file: File,
        displayName: String,
        mimeHint: String?,
        kindHint: ChatAttachmentKind?,
    ): ChatAttachmentEntity? {
        if (!file.exists()) {
            return null
        }
        chatAttachmentDao.getByFilePath(file.absolutePath)?.let { return it }

        val mime = mimeHint
            ?.takeIf { it.isNotBlank() }
            ?: context.getFileMimeType(file.toUri())
            ?: "application/octet-stream"
        val kind = kindHint ?: resolveKind(mime)
        val sha = sha256(file)
        chatAttachmentDao.getActiveBySha256(sha)?.let { existing ->
            if (existing.filePath != file.absolutePath && isInsideChatUploadDirectory(file)) {
                file.delete()
            }
            return existing
        }

        val imageInfo = if (kind == ChatAttachmentKind.IMAGE) {
            ImageUtils.getImageInfo(context, file.toUri())
        } else {
            null
        }
        val entity = ChatAttachmentEntity(
            id = Uuid.random().toString(),
            filePath = file.absolutePath,
            displayName = displayName,
            sha256 = sha,
            mime = mime,
            kind = kind.name,
            sizeBytes = file.length(),
            width = imageInfo?.width,
            height = imageInfo?.height,
            ocrStatus = ChatAttachmentOcrStatus.NONE.name,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
        )
        chatAttachmentDao.insert(entity)
        return entity
    }

    private suspend fun repointAttachmentReferences(
        sourceAttachmentId: String,
        targetAttachment: ChatAttachmentEntity,
    ) {
        if (sourceAttachmentId == targetAttachment.id) {
            return
        }
        val conversationIds = conversationAttachmentRefDao.getConversationIdsForAttachment(sourceAttachmentId)
        conversationIds.forEach { conversationId ->
            val entity = conversationDao.getConversationById(conversationId) ?: return@forEach
            val conversation = entity.toConversation()
            val rewritten = conversation.rewriteAttachmentParts(
                predicate = { part -> part.chatAttachmentId() == sourceAttachmentId },
                updatePart = { part ->
                    part.withAttachmentEntity(
                        attachment = targetAttachment,
                        overrideUrl = targetAttachment.toUriString(),
                    )
                }
            )
            val syncedConversation = syncConversationAttachments(rewritten)
            if (syncedConversation != conversation) {
                conversationDao.update(syncedConversation.toEntity())
            }
        }
    }

    private fun openInputStream(uri: Uri): InputStream? {
        return when (uri.scheme) {
            "content" -> context.contentResolver.openInputStream(uri)
            "file" -> runCatching { uri.toFile().inputStream() }.getOrNull()
            else -> null
        }
    }

    private fun copyAndHash(input: InputStream, outputFile: File): CopyAndHashResult? {
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            outputFile.parentFile?.mkdirs()
            outputFile.sink().buffer().outputStream().use { output ->
                input.use { inputStream ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        val read = inputStream.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }
            CopyAndHashResult(
                sha256 = digest.digest().toHex(),
                sizeBytes = outputFile.length(),
            )
        }.getOrNull()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.source().buffer().inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().toHex()
    }

    private fun sha256(bytes: ByteArray): String {
        return MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
    }

    private fun scaleBitmapIfNeeded(
        source: Bitmap,
        maxLongEdge: Int,
    ): Bitmap {
        val currentLongEdge = maxOf(source.width, source.height)
        if (currentLongEdge <= maxLongEdge || maxLongEdge <= 0) {
            return source
        }
        val scale = maxLongEdge.toFloat() / currentLongEdge.toFloat()
        val targetWidth = (source.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true)
    }

    private fun getUploadDirectory(): File {
        return context.filesDir.resolve("upload").apply { mkdirs() }
    }

    private fun resolveExtension(
        displayName: String,
        mime: String,
    ): String? {
        val fromName = displayName.substringAfterLast('.', "")
            .takeIf { it.isNotBlank() && it != displayName }
            ?.lowercase()
        if (!fromName.isNullOrBlank()) {
            return fromName
        }
        return MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.lowercase()
    }

    private fun buildStoredFileName(
        displayName: String,
        mime: String,
    ): String {
        val safeBaseName = displayName
            .substringBeforeLast('.', displayName)
            .replace(Regex("[^A-Za-z0-9._-]+"), "-")
            .trim('-', '.', '_')
            .take(48)
            .ifBlank { CHAT_UPLOAD_PREFIX + Uuid.random().toString().take(8) }
        val extension = resolveExtension(displayName, mime)
        return buildString {
            append(safeBaseName)
            append('-')
            append(Uuid.random())
            extension?.takeIf { it.isNotBlank() }?.let {
                append('.')
                append(it)
            }
        }
    }
}

private data class CopyAndHashResult(
    val sha256: String,
    val sizeBytes: Long,
)

private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte) }

private fun ChatAttachmentEntity.toUri(): Uri = File(filePath).toUri()

private fun ChatAttachmentEntity.toUriString(): String {
    return if (filePath.isBlank()) "" else File(filePath).toUri().toString()
}

private fun ChatAttachmentEntity.kindAsEnum(): ChatAttachmentKind {
    return runCatching { ChatAttachmentKind.valueOf(kind) }.getOrDefault(ChatAttachmentKind.DOCUMENT)
}

private fun ChatAttachmentEntity.ocrStatusAsEnum(): ChatAttachmentOcrStatus {
    return runCatching { ChatAttachmentOcrStatus.valueOf(ocrStatus) }.getOrDefault(ChatAttachmentOcrStatus.NONE)
}

private fun ChatAttachmentEntity.toDefaultDisplayName(): String {
    return when (kindAsEnum()) {
        ChatAttachmentKind.IMAGE -> "Image"
        ChatAttachmentKind.DOCUMENT -> "File"
        ChatAttachmentKind.VIDEO -> "Video"
        ChatAttachmentKind.AUDIO -> "Audio"
    }
}

private fun ConversationEntity.toConversation(): Conversation {
    return Conversation(
        id = Uuid.parse(id),
        assistantId = Uuid.parse(assistantId),
        title = title,
        messageNodes = JsonInstant.decodeFromString<List<MessageNode>>(nodes).filter { it.messages.isNotEmpty() },
        truncateIndex = truncateIndex,
        chatSuggestions = JsonInstant.decodeFromString(chatSuggestions),
        isPinned = isPinned,
        createAt = Instant.ofEpochMilli(createAt),
        updateAt = Instant.ofEpochMilli(updateAt),
        isConsolidated = isConsolidated,
        enabledModeIds = runCatching {
            JsonInstant.decodeFromString<List<String>>(enabledModeIds).map(Uuid::parse).toSet()
        }.getOrDefault(emptySet()),
        enabledLorebookIds = if (enabledLorebookIds.isBlank()) {
            null
        } else {
            runCatching {
                JsonInstant.decodeFromString<List<String>>(enabledLorebookIds).map(Uuid::parse).toSet()
            }.getOrNull()
        },
        contextSummary = contextSummary.takeIf { it.isNotBlank() },
        contextSummaryUpToIndex = contextSummaryUpToIndex,
        lastPruneTime = lastPruneTime,
        lastPruneMessageCount = lastPruneMessageCount,
        lastRefreshTime = lastRefreshTime,
    )
}

private fun Conversation.toEntity(): ConversationEntity {
    return ConversationEntity(
        id = id.toString(),
        assistantId = assistantId.toString(),
        title = title,
        nodes = JsonInstant.encodeToString(messageNodes),
        createAt = createAt.toEpochMilli(),
        updateAt = updateAt.toEpochMilli(),
        truncateIndex = truncateIndex,
        chatSuggestions = JsonInstant.encodeToString(chatSuggestions),
        isPinned = isPinned,
        isConsolidated = isConsolidated,
        enabledModeIds = JsonInstant.encodeToString(enabledModeIds.map { it.toString() }),
        enabledLorebookIds = enabledLorebookIds
            ?.let { JsonInstant.encodeToString(it.map { id -> id.toString() }) }
            .orEmpty(),
        contextSummary = contextSummary ?: "",
        contextSummaryUpToIndex = contextSummaryUpToIndex,
        lastPruneTime = lastPruneTime,
        lastPruneMessageCount = lastPruneMessageCount,
        lastRefreshTime = lastRefreshTime,
    )
}

private fun Conversation.rewriteAttachmentParts(
    predicate: (UIMessagePart) -> Boolean,
    updatePart: (UIMessagePart) -> UIMessagePart,
): Conversation {
    val updatedNodes = messageNodes.map { node ->
        val updatedMessages = node.messages.map { message ->
            val updatedParts = message.parts.map { part ->
                if (predicate(part)) updatePart(part) else part
            }
            if (updatedParts != message.parts) message.copy(parts = updatedParts) else message
        }
        if (updatedMessages != node.messages) node.copy(messages = updatedMessages) else node
    }
    return if (updatedNodes != messageNodes) copy(messageNodes = updatedNodes) else this
}

private fun UIMessagePart.withAttachmentEntity(
    attachment: ChatAttachmentEntity,
    state: ChatAttachmentState = if (attachment.deleted) {
        if (attachment.kindAsEnum() == ChatAttachmentKind.IMAGE && !attachment.ocrText.isNullOrBlank()) {
            ChatAttachmentState.ARCHIVED
        } else {
            ChatAttachmentState.DELETED
        }
    } else {
        chatAttachmentState()
    },
    overrideUrl: String = if (attachment.deleted) "" else attachment.toUriString(),
): UIMessagePart {
    val displayName = attachment.displayName.ifBlank {
        chatAttachmentDisplayName() ?: attachment.toDefaultDisplayName()
    }
    return when (this) {
        is UIMessagePart.Image -> copy(
            url = overrideUrl,
            metadata = buildChatAttachmentMetadata(
                existing = metadata,
                fileId = attachment.id,
                state = state,
                ocrText = attachment.ocrText ?: chatAttachmentOcrText(),
                ocrStatus = attachment.ocrStatusAsEnum(),
                displayName = displayName,
                mime = attachment.mime,
            )
        )

        is UIMessagePart.Document -> copy(
            url = overrideUrl,
            metadata = buildChatAttachmentMetadata(
                existing = metadata,
                fileId = attachment.id,
                state = state,
                ocrText = attachment.ocrText ?: chatAttachmentOcrText(),
                ocrStatus = attachment.ocrStatusAsEnum(),
                displayName = displayName,
                mime = attachment.mime,
            )
        )

        is UIMessagePart.Video -> copy(
            url = overrideUrl,
            metadata = buildChatAttachmentMetadata(
                existing = metadata,
                fileId = attachment.id,
                state = state,
                ocrText = attachment.ocrText ?: chatAttachmentOcrText(),
                ocrStatus = attachment.ocrStatusAsEnum(),
                displayName = displayName,
                mime = attachment.mime,
            )
        )

        is UIMessagePart.Audio -> copy(
            url = overrideUrl,
            metadata = buildChatAttachmentMetadata(
                existing = metadata,
                fileId = attachment.id,
                state = state,
                ocrText = attachment.ocrText ?: chatAttachmentOcrText(),
                ocrStatus = attachment.ocrStatusAsEnum(),
                displayName = displayName,
                mime = attachment.mime,
            )
        )

        else -> this
    }
}

