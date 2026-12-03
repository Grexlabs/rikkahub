package com.grexlabs.ai.data.sync

import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.room.Room
import at.bitfire.dav4jvm.okhttp.DavCollection
import at.bitfire.dav4jvm.okhttp.Response
import at.bitfire.dav4jvm.okhttp.exception.NotFoundException
import at.bitfire.dav4jvm.property.webdav.DisplayName
import at.bitfire.dav4jvm.property.webdav.GetContentLength
import at.bitfire.dav4jvm.property.webdav.GetLastModified
import com.grexlabs.ai.BuildConfig
import com.grexlabs.ai.R
import com.grexlabs.ai.data.datastore.SecretKeyManager
import com.grexlabs.ai.data.datastore.Settings
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.datastore.WebDavConfig
import com.grexlabs.ai.data.datastore.sanitize
import com.grexlabs.ai.data.db.AppDatabase
import com.grexlabs.ai.data.sync.webdav.WebDavBackupItem
import com.grexlabs.ai.utils.jsonPrimitiveOrNull
import java.io.File
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import me.rerere.workspace.hasUsableRootfs
import okio.buffer
import okio.sink
import okio.source

// ---- BackupArchiveFormat.kt ----
enum class BackupContentOption(
    val titleRes: Int,
    val descRes: Int,
) {
    CHARACTERS(R.string.backup_content_characters, R.string.backup_content_characters_desc),
    CHATS(R.string.backup_content_chats, R.string.backup_content_chats_desc),
    PROVIDERS(R.string.backup_content_providers, R.string.backup_content_providers_desc),
    API_KEYS(R.string.backup_content_api_keys, R.string.backup_content_api_keys_desc),
    WORKSPACES(R.string.backup_content_workspaces, R.string.backup_content_workspaces_desc),
    SKILLS(R.string.backup_content_skills, R.string.backup_content_skills_desc),
    LOREBOOKS(R.string.backup_content_lorebooks, R.string.backup_content_lorebooks_desc),
    SETTINGS(R.string.backup_content_settings, R.string.backup_content_settings_desc),
}

internal object BackupArchiveFormat {
    const val CURRENT_FORMAT_VERSION = 2
    const val SETTINGS_ENTRY = "settings.json"
    const val MANIFEST_ENTRY = "backup_manifest.json"
    const val PREFS_DIR = "prefs"

    const val LEGACY_DB_ENTRY = "rikka_hub.db"
    const val DB_ENTRY = "rikka_hub"
    const val WAL_ENTRY = "rikka_hub-wal"
    const val SHM_ENTRY = "rikka_hub-shm"

    const val WORKSPACES_DIR = "workspaces"

    /**
     * Subdirectories of each workspace root that are intentionally excluded from backups:
     * the on-device Linux rootfs (large and reinstallable, and whose symlinks/permissions
     * cannot survive a zip round-trip) and its scratch temp space.
     */
    val WORKSPACE_EXCLUDED_SUBDIRS = setOf("linux", "tmp")

    /**
     * Transient compiler and package-manager cache subdirectories that are not user data
     * and should not bloat workspace backups.
     */
    val WORKSPACE_CACHE_DIRS = setOf("__pycache__", ".pytest_cache", ".mypy_cache", ".cache")

    val MANAGED_FILE_DIRS = listOf(
        "upload",
        "avatars",
        "assistant_backgrounds",
        "custom_icons",
        "custom_fonts",
        "images",
        "chat_files",
        "lorebook_covers",
        "lorebook_attachments",
        "skills",
        "tool_outputs",
        WORKSPACES_DIR,
    )

    val PORTABLE_SHARED_PREF_STORES = listOf(
        "rikkahub.preferences",
        "spontaneous_messaging_state",
    )

    fun normalizeEntryName(entryName: String): String {
        return entryName.replace('\\', '/').trimStart('/')
    }

    fun isDatabaseEntry(entryName: String): Boolean {
        return when (normalizeEntryName(entryName)) {
            LEGACY_DB_ENTRY, DB_ENTRY, WAL_ENTRY, SHM_ENTRY -> true
            else -> false
        }
    }

    fun managedDirForEntry(entryName: String): String? {
        val normalized = normalizeEntryName(entryName)
        val topLevel = normalized.substringBefore('/', normalized)
        return topLevel.takeIf { MANAGED_FILE_DIRS.contains(it) }
    }

    fun prefEntryName(storeName: String): String {
        return "$PREFS_DIR/$storeName.json"
    }

    /**
     * For the [WORKSPACES_DIR] archive tree, decides whether a path relative to the workspaces
     * root (e.g. `<workspaceId>/linux/...`) should be excluded from the backup.
     * Only the `<workspaceId>/files/...` tree is included, while compiler/runtime caches
     * like `__pycache__` and `.cache` are skipped to ensure compact, lossless user exports.
     */
    fun isExcludedWorkspacePath(relativePath: String, isDirectory: Boolean = false): Boolean {
        val parts = relativePath.split('/')
        // Any path directly under a workspace root must be in "files"
        // E.g. <workspaceId>/linux or <workspaceId>/tmp is excluded.
        if (parts.size >= 2 && parts[1] != "files") {
            return true
        }
        val fileName = parts.last()
        if (fileName in WORKSPACE_CACHE_DIRS) {
            return true
        }
        if (!isDirectory && (fileName.endsWith(".pyc") || fileName.endsWith(".pyo"))) {
            return true
        }
        return false
    }
}

@Serializable
data class WorkspaceExportMetadata(
    val id: String,
    val name: String,
    val root: String,
    val hasRootfs: Boolean,
    val hasPython: Boolean,
    val rootfsUrl: String? = null,
)

@Serializable
data class BackupManifest(
    val formatVersion: Int = BackupArchiveFormat.CURRENT_FORMAT_VERSION,
    val includesDatabase: Boolean = false,
    val includesFiles: Boolean = false,
    val managedFileDirs: List<String> = emptyList(),
    val sharedPrefsStores: List<String> = emptyList(),
    val selectedContent: List<String> = emptyList(),
    val workspacesMetadata: List<WorkspaceExportMetadata> = emptyList(),
)

internal data class DirectoryArchiveEntry(
    val source: File,
    val entryName: String,
    val isDirectory: Boolean,
)

internal fun enumerateDirectoryEntries(
    directory: File,
    archiveRoot: String,
    skip: (relativePath: String, isDirectory: Boolean) -> Boolean = { _, _ -> false },
): List<DirectoryArchiveEntry> {
    if (!directory.exists()) {
        return emptyList()
    }
    val normalizedRoot = archiveRoot.trim('/').replace('\\', '/')
    return directory.walkTopDown()
        .onEnter { dir ->
            // Prevent descending into (and following symlinks within) excluded subtrees, e.g.
            // the reinstallable workspace Linux rootfs — huge, and its symlinks/permissions
            // cannot survive a zip round-trip anyway.
            val relative = dir.relativeTo(directory).invariantSeparatorsPath
            relative.isEmpty() || !skip(relative, true)
        }
        .filter { it.exists() }
        .mapNotNull { file ->
            val relative = file.relativeTo(directory).invariantSeparatorsPath
            if (relative.isNotEmpty() && skip(relative, file.isDirectory)) {
                return@mapNotNull null
            }
            val entryName = when {
                relative.isEmpty() && file.isDirectory -> "$normalizedRoot/"
                relative.isEmpty() -> normalizedRoot
                file.isDirectory -> "$normalizedRoot/$relative/"
                else -> "$normalizedRoot/$relative"
            }
            DirectoryArchiveEntry(
                source = file,
                entryName = entryName,
                isDirectory = file.isDirectory,
            )
        }.toList()
}

internal fun safeZipDestination(root: File, entryName: String): File {
    val normalized = BackupArchiveFormat.normalizeEntryName(entryName)
    val target = File(root, normalized).canonicalFile
    val canonicalRoot = root.canonicalFile
    val rootPath = canonicalRoot.path
    val targetPath = target.path
    val insideRoot = targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
    require(insideRoot) { "Invalid zip entry path: $entryName" }
    return target
}

// ---- WebdavSync.kt ----
private const val TAG_WebdavSynckt = "DataSync"

class WebdavSync(
    private val settingsStore: SettingsStore,
    private val json: Json,
    private val context: Context,
    private val secretKeyManager: SecretKeyManager,
    private val appDatabase: AppDatabase,
    private val webDavClientFactory: WebDavClientFactory,
) {
    suspend fun testWebdav(webDavConfig: WebDavConfig) {
        val davCollection = webDavClientFactory.collection(webDavConfig, path = "")

        withContext(Dispatchers.IO) {
            davCollection.propfind(depth = 1) { response, relation ->
                LogUtil.i(TAG_WebdavSynckt, "testWebdav: $response | $relation")
            }
        }
    }

    suspend fun backupToWebDav(webDavConfig: WebDavConfig) = withContext(Dispatchers.IO) {
        val file = prepareBackupFile(webDavConfig)
        val collection = webDavClientFactory.collection(webDavConfig)
        collection.ensureCollectionExists()
        val target = webDavClientFactory.collection(webDavConfig, file.name)
        webDavClientFactory.putFile(target, file) { response ->
            LogUtil.i(TAG_WebdavSynckt, "backupToWebDav: $response")
        }
    }

    suspend fun listBackupFiles(webDavConfig: WebDavConfig): List<WebDavBackupItem> =
        withContext(Dispatchers.IO) {
            val collection = webDavClientFactory.collection(webDavConfig)
            val files = mutableListOf<WebDavBackupItem>()
            collection.propfind(depth = 1) { response, relation ->
                LogUtil.i(TAG_WebdavSynckt, "listBackupFiles: ${response.properties} ${response.href}")
                if (relation == Response.HrefRelation.MEMBER) {
                    val displayName = response.properties.filterIsInstance<DisplayName>()
                        .firstOrNull()?.displayName ?: "Unknown"
                    val size = response.properties.filterIsInstance<GetContentLength>()
                        .firstOrNull()?.contentLength ?: 0L
                    val lastModified = response.properties.filterIsInstance<GetLastModified>()
                        .firstOrNull()?.lastModified ?: Instant.EPOCH
                    files.add(
                        WebDavBackupItem(
                            href = response.href.toString(),
                            displayName = displayName,
                            size = size,
                            lastModified = lastModified,
                        )
                    )
                }
            }
            files
        }

    suspend fun restoreFromWebDav(
        webDavConfig: WebDavConfig,
        item: WebDavBackupItem,
    ): RestoreResult = withContext(Dispatchers.IO) {
        val collection = webDavClientFactory.hrefCollection(webDavConfig, item.href)
        val backupFile = File(context.cacheDir, item.displayName)
        if (backupFile.exists()) {
            backupFile.delete()
        }

        collection.get(
            accept = "",
            headers = null,
        ) { response ->
            if (response.isSuccessful) {
                LogUtil.i(
                    TAG_WebdavSynckt,
                    "restoreFromWebDav: Downloading ${item.displayName} to ${backupFile.absolutePath}",
                )
                response.body?.byteStream()?.use { inputStream ->
                    backupFile.sink().buffer().outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }
            } else {
                LogUtil.e(
                    TAG_WebdavSynckt,
                    "restoreFromWebDav: Failed to download ${item.displayName}, response: $response",
                )
                throw Exception("Failed to download backup file: ${response.message}")
            }
        }

        LogUtil.i(TAG_WebdavSynckt, "restoreFromWebDav: Downloaded ${backupFile.length()} bytes")

        try {
            restoreFromBackupFile(backupFile)
        } finally {
            if (backupFile.exists()) {
                backupFile.delete()
                LogUtil.i(TAG_WebdavSynckt, "restoreFromWebDav: Cleaned up temporary backup file")
            }
        }
    }

    suspend fun deleteWebDavBackupFile(webDavConfig: WebDavConfig, item: WebDavBackupItem) =
        withContext(Dispatchers.IO) {
            val collection = webDavClientFactory.hrefCollection(webDavConfig, item.href)
            collection.delete { response ->
                LogUtil.i(TAG_WebdavSynckt, "deleteWebDavBackupFile: $response")
            }
        }

    suspend fun restoreFromLocalFile(file: File, webDavConfig: WebDavConfig): RestoreResult =
        withContext(Dispatchers.IO) {
            LogUtil.i(TAG_WebdavSynckt, "restoreFromLocalFile: Starting restore from ${file.absolutePath}")

            if (!file.exists()) {
                throw Exception("Backup file does not exist")
            }

            if (!file.canRead()) {
                throw Exception("Cannot read backup file")
            }

            try {
                restoreFromBackupFile(file)
            } catch (e: Exception) {
                LogUtil.e(TAG_WebdavSynckt, "restoreFromLocalFile: Failed to restore from local file", e)
                throw Exception("Restore failed: ${e.message}")
            }
        }

    suspend fun prepareBackupFile(
        webDavConfig: WebDavConfig,
        selectedContent: Set<BackupContentOption>? = null,
        selectedKeyIds: Set<kotlin.uuid.Uuid>? = null,
    ): File = withContext(Dispatchers.IO) {
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
        val backupFile = File(context.cacheDir, "LastChat_backup_$timestamp.zip")
        if (backupFile.exists()) {
            backupFile.delete()
        }

        val includesDatabase = webDavConfig.items.contains(WebDavConfig.BackupItem.DATABASE)
        val includesFiles = webDavConfig.items.contains(WebDavConfig.BackupItem.FILES)

        // Determine which managed dirs and DB table sets to include based on selectedContent.
        // When selectedContent is null (e.g., WebDAV full backup), everything is included.
        val managedDirsToExport = if (selectedContent == null) {
            BackupArchiveFormat.MANAGED_FILE_DIRS
        } else {
            buildList {
                if (BackupContentOption.CHARACTERS in selectedContent) {
                    add("avatars")
                    add("assistant_backgrounds")
                    add("custom_icons")
                    add("custom_fonts")
                }
                if (BackupContentOption.CHATS in selectedContent) {
                    add("upload")
                    add("chat_files")
                    add("tool_outputs")
                    add("images")
                }
                if (BackupContentOption.WORKSPACES in selectedContent) {
                    add(BackupArchiveFormat.WORKSPACES_DIR)
                }
                if (BackupContentOption.SKILLS in selectedContent) {
                    add("skills")
                }
                if (BackupContentOption.LOREBOOKS in selectedContent) {
                    add("lorebook_covers")
                    add("lorebook_attachments")
                }
            }.filter { BackupArchiveFormat.MANAGED_FILE_DIRS.contains(it) }
        }

        val allowedDbTables: Set<String>? = if (selectedContent == null) {
            null // null = all tables
        } else {
            buildSet {
                if (BackupContentOption.CHATS in selectedContent) addAll(DatabaseSanitizer.CHAT_TABLES)
                if (BackupContentOption.WORKSPACES in selectedContent) addAll(DatabaseSanitizer.WORKSPACE_TABLES)
            }
        }

        val manifest = BackupManifest(
            includesDatabase = includesDatabase,
            includesFiles = includesFiles,
            managedFileDirs = if (includesFiles) managedDirsToExport else emptyList(),
            sharedPrefsStores = BackupArchiveFormat.PORTABLE_SHARED_PREF_STORES,
            selectedContent = selectedContent?.map { it.name } ?: emptyList(),
            workspacesMetadata = collectWorkspaceExportMetadata(
                include = selectedContent == null || BackupContentOption.WORKSPACES in selectedContent,
            ),
        )

        ZipOutputStream(backupFile.sink().buffer().outputStream()).use { zipOut ->
            val rawSettings = settingsStore.settingsFlow.value
            val settingsForExport = secretKeyManager.populateSecretsForExport(
                settings = rawSettings,
                selectedKeyIds = if (selectedContent != null && BackupContentOption.API_KEYS !in selectedContent) {
                    emptySet() // export no keys
                } else {
                    selectedKeyIds
                },
            )

            // Apply content filtering to the Settings object
            val filteredSettings = if (selectedContent == null) {
                settingsForExport
            } else {
                filterSettingsForExport(settingsForExport, selectedContent)
            }

            addVirtualFileToZip(
                zipOut = zipOut,
                name = BackupArchiveFormat.SETTINGS_ENTRY,
                content = json.encodeToString(filteredSettings),
            )
            addVirtualFileToZip(
                zipOut = zipOut,
                name = BackupArchiveFormat.MANIFEST_ENTRY,
                content = json.encodeToString(manifest),
            )

            BackupArchiveFormat.PORTABLE_SHARED_PREF_STORES.forEach { storeName ->
                val snapshot = exportSharedPreferencesSnapshot(context, storeName)
                addVirtualFileToZip(
                    zipOut = zipOut,
                    name = BackupArchiveFormat.prefEntryName(storeName),
                    content = json.encodeToString(snapshot),
                )
            }

            if (includesDatabase) {
                checkpointDatabase()
                if (allowedDbTables != null && allowedDbTables.isEmpty()) {
                    // No DB tables selected — skip database entirely
                    LogUtil.i(TAG_WebdavSynckt, "prepareBackupFile: Skipping database (no DB content selected)")
                } else if (allowedDbTables != null) {
                    // Export a filtered copy of the database
                    val filteredDb = DatabaseSanitizer.createFilteredExportDatabase(context, allowedDbTables)
                    try {
                        addFilteredDatabaseEntries(zipOut, filteredDb)
                    } finally {
                        // Clean up temp export db (use the sanitized name pattern)
                        context.deleteDatabase(filteredDb.name)
                    }
                } else {
                    addDatabaseEntries(zipOut)
                }
            }

            if (includesFiles) {
                addManagedFileEntries(zipOut, managedDirsToExport)
            }
        }

        backupFile
    }

    /**
     * Snapshot workspace environment metadata so a restore can reinstall the
     * (excluded-from-zip) Linux rootfs in the background. Filesystem checks
     * only — no proot execution — so this stays cheap during export.
     */
    private suspend fun collectWorkspaceExportMetadata(include: Boolean): List<WorkspaceExportMetadata> {
        if (!include) return emptyList()
        val entities = runCatching { appDatabase.workspaceDao().getAll() }
            .getOrDefault(emptyList())
        if (entities.isEmpty()) return emptyList()
        val workspacesRoot = File(context.filesDir, BackupArchiveFormat.WORKSPACES_DIR)
        return entities.map { ws ->
            val linuxDir = File(File(workspacesRoot, ws.root), "linux")
            val hasRootfs = runCatching { linuxDir.hasUsableRootfs() }.getOrDefault(false)
            val hasPython = if (hasRootfs) {
                File(linuxDir, "usr/bin/python3").isFile || File(linuxDir, "bin/python3").isFile
            } else {
                false
            }
            WorkspaceExportMetadata(
                id = ws.id,
                name = ws.name,
                root = ws.root,
                hasRootfs = hasRootfs,
                hasPython = hasPython,
                rootfsUrl = null,
            )
        }
    }

    /**
     * Filter a [Settings] object to only include fields corresponding to [selectedContent].
     * Non-selected fields are replaced with their empty/default equivalents so no
     * structural data (provider IDs, etc.) is lost, but content the user opted-out of is blank.
     */
    private fun filterSettingsForExport(
        settings: Settings,
        selectedContent: Set<BackupContentOption>,
    ): Settings {
        var result = settings
        if (BackupContentOption.CHARACTERS !in selectedContent) {
            result = result.copy(assistants = emptyList())
        }
        if (BackupContentOption.PROVIDERS !in selectedContent) {
            result = result.copy(providers = emptyList(), ttsProviders = emptyList())
        } else if (BackupContentOption.API_KEYS !in selectedContent) {
            // Keep providers structure, but keys are already blanked out by populateSecretsForExport
        }
        if (BackupContentOption.LOREBOOKS !in selectedContent) {
            result = result.copy(lorebooks = emptyList())
        }
        if (BackupContentOption.SKILLS !in selectedContent) {
            result = result.copy(skills = emptyList())
        }
        // If SETTINGS is not selected, reset general appearance/behavior preferences to defaults
        // so they don't override the importing device's settings. Data lists (providers, assistants,
        // lorebooks, skills) are already handled by their respective options above.
        if (BackupContentOption.SETTINGS !in selectedContent) {
            val defaults = Settings()
            result = result.copy(
                dynamicColor = defaults.dynamicColor,
                themeId = defaults.themeId,
                developerMode = defaults.developerMode,
                enableRagLogging = defaults.enableRagLogging,
                displaySetting = defaults.displaySetting,
                enableWebSearch = defaults.enableWebSearch,
                titlePrompt = defaults.titlePrompt,
                translatePrompt = defaults.translatePrompt,
                learningModePrompt = defaults.learningModePrompt,
                ocrPrompt = defaults.ocrPrompt,
                ttsAutoplayMode = defaults.ttsAutoplayMode,
                chatStorage = defaults.chatStorage,
                textSelectionConfig = defaults.textSelectionConfig,
                assistantOverlayConfig = defaults.assistantOverlayConfig,
                webServerEnabled = defaults.webServerEnabled,
                webServerPort = defaults.webServerPort,
                webServerJwtEnabled = defaults.webServerJwtEnabled,
                webServerAccessPassword = defaults.webServerAccessPassword,
            )
        }
        return result
    }


    data class RestoreResult(
        val sanitization: DatabaseSanitizer.SanitizationResult,
        val settingsCleanup: BackupCleanupResult,
        val workspacesMetadata: List<WorkspaceExportMetadata> = emptyList(),
    )

    private suspend fun restoreFromBackupFile(backupFile: File): RestoreResult =
        withContext(Dispatchers.IO) {
            LogUtil.i(TAG_WebdavSynckt, "restoreFromBackupFile: Starting restore from ${backupFile.absolutePath}")

            var unsupportedZipEntriesBytes = 0L
            var settingsCleanupResult = BackupCleanupResult()
            var sanitizationResult = DatabaseSanitizer.SanitizationResult()
            var settingsJson: String? = null
            var manifest: BackupManifest? = null
            val stagedPrefs = linkedMapOf<String, SharedPreferencesSnapshot>()
            val stagedManagedDirs = linkedSetOf<String>()
            var foundSupportedEntry = false

            val restoreTempDir = File(context.cacheDir, "restore_temp_${System.currentTimeMillis()}")
            val stagedFilesDir = File(restoreTempDir, "files")
            val stagedDbDir = File(restoreTempDir, "db")
            restoreTempDir.mkdirs()
            stagedFilesDir.mkdirs()
            stagedDbDir.mkdirs()

            try {
                ZipInputStream(backupFile.source().buffer().inputStream()).use { zipIn ->
                    var entry: ZipEntry?
                    while (zipIn.nextEntry.also { entry = it } != null) {
                        val zipEntry = entry ?: continue
                        val normalizedName = BackupArchiveFormat.normalizeEntryName(zipEntry.name)
                        LogUtil.i(TAG_WebdavSynckt, "restoreFromBackupFile: Processing entry $normalizedName")

                        when {
                            normalizedName == BackupArchiveFormat.SETTINGS_ENTRY -> {
                                settingsJson = zipIn.readBytes().toString(Charsets.UTF_8)
                                foundSupportedEntry = true
                            }

                            normalizedName == BackupArchiveFormat.MANIFEST_ENTRY -> {
                                val manifestJson = zipIn.readBytes().toString(Charsets.UTF_8)
                                manifest = json.decodeFromString<BackupManifest>(manifestJson)
                                foundSupportedEntry = true
                            }

                            BackupArchiveFormat.isDatabaseEntry(normalizedName) -> {
                                stageDatabaseEntry(zipIn, stagedDbDir, normalizedName)
                                foundSupportedEntry = true
                            }

                            normalizedName.startsWith("${BackupArchiveFormat.PREFS_DIR}/") &&
                                normalizedName.endsWith(".json") -> {
                                val storeName = normalizedName
                                    .removePrefix("${BackupArchiveFormat.PREFS_DIR}/")
                                    .removeSuffix(".json")
                                if (BackupArchiveFormat.PORTABLE_SHARED_PREF_STORES.contains(storeName)) {
                                    val snapshotJson = zipIn.readBytes().toString(Charsets.UTF_8)
                                    val snapshot =
                                        json.decodeFromString<SharedPreferencesSnapshot>(snapshotJson)
                                    stagedPrefs[storeName] = snapshot
                                    foundSupportedEntry = true
                                } else {
                                    unsupportedZipEntriesBytes += zipEntry.size.coerceAtLeast(0L)
                                }
                            }

                            BackupArchiveFormat.managedDirForEntry(normalizedName) != null -> {
                                val managedDir = BackupArchiveFormat.managedDirForEntry(normalizedName)
                                    ?: error("Managed directory was null for $normalizedName")
                                stageManagedFileEntry(zipIn, stagedFilesDir, normalizedName, zipEntry.isDirectory)
                                stagedManagedDirs.add(managedDir)
                                foundSupportedEntry = true
                            }

                            else -> {
                                LogUtil.i(
                                    TAG_WebdavSynckt,
                                    "restoreFromBackupFile: Skipping unsupported entry $normalizedName (${zipEntry.size} bytes)",
                                )
                                unsupportedZipEntriesBytes += zipEntry.size.coerceAtLeast(0L)
                            }
                        }

                        zipIn.closeEntry()
                    }
                }

                if (!foundSupportedEntry) {
                    throw Exception("Backup file did not contain any supported entries")
                }

                val sanitizedSettings = settingsJson?.let { rawSettingsJson ->
                    try {
                        val parsedSettings = json.decodeFromString<Settings>(rawSettingsJson)
                        parsedSettings.sanitize().also { (_, cleanup) ->
                            settingsCleanupResult = cleanup
                        }
                    } catch (e: Exception) {
                        LogUtil.e(TAG_WebdavSynckt, "restoreFromBackupFile: Failed to parse settings", e)
                        throw Exception("Failed to restore settings: ${e.message}")
                    }
                }

                restorePortableSharedPreferences(
                    stagedSnapshots = stagedPrefs,
                    manifest = manifest,
                )

                val stagedDatabase = File(stagedDbDir, BackupArchiveFormat.DB_ENTRY)
                if (stagedDatabase.exists()) {
                    LogUtil.i(TAG_WebdavSynckt, "restoreFromBackupFile: Starting database sanitization")
                    try {
                        sanitizationResult = restoreDatabase(stagedDatabase)
                        LogUtil.i(TAG_WebdavSynckt, "restoreFromBackupFile: Database restored and sanitized")
                        resetWorkspaceShellStatesForMissingRootfs()
                    } catch (e: Exception) {
                        LogUtil.e(TAG_WebdavSynckt, "restoreFromBackupFile: Failed to restore database", e)
                        throw Exception("Database sanitization failed: ${e.message}")
                    }
                }

                sanitizedSettings?.let { (cleanedSettings, _) ->
                    settingsStore.update { cleanedSettings }
                    LogUtil.i(
                        TAG_WebdavSynckt,
                        "restoreFromBackupFile: Settings restored before file commit",
                    )
                }

                // Files last: never wipe live dirs until DB/settings have committed, and
                // skip dirs that were listed in the manifest but missing from the zip.
                val directoriesToRestore = resolveManagedDirsToRestore(
                    manifest = manifest,
                    stagedManagedDirs = stagedManagedDirs,
                    stagedFilesDir = stagedFilesDir,
                )
                restoreManagedFileDirectories(
                    liveFilesDir = context.filesDir,
                    stagedFilesDir = stagedFilesDir,
                    directoriesToRestore = directoriesToRestore,
                    liveBackupDir = File(restoreTempDir, "live_files_bak"),
                )

                LogUtil.i(TAG_WebdavSynckt, "restoreFromBackupFile: Restore completed successfully")

                val totalCleanupResult = settingsCleanupResult.copy(
                    unsupportedZipEntriesBytes = unsupportedZipEntriesBytes,
                )
                RestoreResult(
                    sanitization = sanitizationResult,
                    settingsCleanup = totalCleanupResult,
                    workspacesMetadata = manifest?.workspacesMetadata ?: emptyList(),
                )
            } finally {
                restoreTempDir.deleteRecursively()
            }
        }

    private fun checkpointDatabase() {
        runCatching {
            appDatabase.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()
        }.onFailure { error ->
            LogUtil.w(TAG_WebdavSynckt, "prepareBackupFile: WAL checkpoint failed", error)
        }
    }

    private fun addDatabaseEntries(zipOut: ZipOutputStream) {
        val dbFile = context.getDatabasePath(BackupArchiveFormat.DB_ENTRY)
        if (dbFile.exists()) {
            addFileToZip(zipOut, dbFile, BackupArchiveFormat.LEGACY_DB_ENTRY)
        }

        val walFile = File(dbFile.parentFile, BackupArchiveFormat.WAL_ENTRY)
        if (walFile.exists()) {
            addFileToZip(zipOut, walFile, BackupArchiveFormat.WAL_ENTRY)
        }

        val shmFile = File(dbFile.parentFile, BackupArchiveFormat.SHM_ENTRY)
        if (shmFile.exists()) {
            addFileToZip(zipOut, shmFile, BackupArchiveFormat.SHM_ENTRY)
        }
    }

    private fun addManagedFileEntries(zipOut: ZipOutputStream, dirs: List<String> = BackupArchiveFormat.MANAGED_FILE_DIRS) {
        dirs.forEach { dirName ->
            val directory = File(context.filesDir, dirName)
            val skip: (String, Boolean) -> Boolean =
                if (dirName == BackupArchiveFormat.WORKSPACES_DIR) {
                    { relative, isDir -> BackupArchiveFormat.isExcludedWorkspacePath(relative, isDir) }
                } else {
                    { _, _ -> false }
                }
            enumerateDirectoryEntries(directory, dirName, skip).forEach { entry ->
                try {
                    if (entry.isDirectory) {
                        addDirectoryToZip(zipOut, entry.entryName)
                    } else {
                        addFileToZip(zipOut, entry.source, entry.entryName)
                    }
                } catch (e: Exception) {
                    LogUtil.w(TAG_WebdavSynckt, "addManagedFileEntries: Failed to zip entry ${entry.entryName} from source ${entry.source.absolutePath}", e)
                }
            }
        }
    }

    private fun addFilteredDatabaseEntries(zipOut: ZipOutputStream, filteredDbFile: File) {
        if (filteredDbFile.exists()) {
            addFileToZip(zipOut, filteredDbFile, BackupArchiveFormat.LEGACY_DB_ENTRY)
        }
        val walFile = File(filteredDbFile.parentFile, filteredDbFile.name + "-wal")
        if (walFile.exists()) {
            addFileToZip(zipOut, walFile, BackupArchiveFormat.WAL_ENTRY)
        }
        val shmFile = File(filteredDbFile.parentFile, filteredDbFile.name + "-shm")
        if (shmFile.exists()) {
            addFileToZip(zipOut, shmFile, BackupArchiveFormat.SHM_ENTRY)
        }
    }


    private fun stageDatabaseEntry(
        zipIn: ZipInputStream,
        stagedDbDir: File,
        entryName: String,
    ) {
        val targetName = when (entryName) {
            BackupArchiveFormat.LEGACY_DB_ENTRY, BackupArchiveFormat.DB_ENTRY -> BackupArchiveFormat.DB_ENTRY
            BackupArchiveFormat.WAL_ENTRY -> BackupArchiveFormat.WAL_ENTRY
            BackupArchiveFormat.SHM_ENTRY -> BackupArchiveFormat.SHM_ENTRY
            else -> error("Unsupported database entry: $entryName")
        }
        val targetFile = File(stagedDbDir, targetName)
        targetFile.parentFile?.mkdirs()
        targetFile.sink().buffer().outputStream().use { outputStream ->
            zipIn.copyTo(outputStream)
        }
    }

    private fun stageManagedFileEntry(
        zipIn: ZipInputStream,
        stagedFilesDir: File,
        entryName: String,
        isDirectory: Boolean,
    ) {
        val targetFile = safeZipDestination(stagedFilesDir, entryName)
        if (isDirectory || entryName.endsWith('/')) {
            targetFile.mkdirs()
            return
        }

        targetFile.parentFile?.mkdirs()
        targetFile.sink().buffer().outputStream().use { outputStream ->
            zipIn.copyTo(outputStream)
        }
    }

    private fun restorePortableSharedPreferences(
        stagedSnapshots: Map<String, SharedPreferencesSnapshot>,
        manifest: BackupManifest?,
    ) {
        val prefStoresToRestore = if (manifest?.formatVersion == BackupArchiveFormat.CURRENT_FORMAT_VERSION) {
            manifest.sharedPrefsStores
                .filter { BackupArchiveFormat.PORTABLE_SHARED_PREF_STORES.contains(it) }
                .distinct()
        } else {
            stagedSnapshots.keys
                .filter { BackupArchiveFormat.PORTABLE_SHARED_PREF_STORES.contains(it) }
                .sorted()
        }

        prefStoresToRestore.forEach { storeName ->
            val prefs = context.applicationContext.getSharedPreferences(storeName, Context.MODE_PRIVATE)
            val snapshot = stagedSnapshots[storeName]
            if (snapshot != null) {
                restoreSharedPreferencesSnapshot(prefs, snapshot)
            } else {
                prefs.edit().clear().commit()
            }
        }
    }

    private fun restoreLiveDatabase(stagedDbFile: File): DatabaseSanitizer.SanitizationResult {
        val (cleanDb, result) = DatabaseSanitizer.sanitize(context, stagedDbFile)
        appDatabase.close()
        context.deleteDatabase(BackupArchiveFormat.DB_ENTRY)

        val finalDbFile = context.getDatabasePath(BackupArchiveFormat.DB_ENTRY)
        finalDbFile.parentFile?.mkdirs()
        cleanDb.copyTo(finalDbFile, overwrite = true)

        val cleanWal = File(cleanDb.path + "-wal")
        val cleanShm = File(cleanDb.path + "-shm")
        val finalWal = File(finalDbFile.path + "-wal")
        val finalShm = File(finalDbFile.path + "-shm")

        if (cleanWal.exists()) {
            cleanWal.copyTo(finalWal, overwrite = true)
        } else {
            finalWal.delete()
        }

        if (cleanShm.exists()) {
            cleanShm.copyTo(finalShm, overwrite = true)
        } else {
            finalShm.delete()
        }

        context.deleteDatabase("rikka_hub_sanitized")
        return result
    }

    private fun restoreDatabase(stagedDbFile: File): DatabaseSanitizer.SanitizationResult {
        return restoreLiveDatabase(stagedDbFile)
    }

    /**
     * The backup zip excludes each workspace's Linux rootfs, so after a restore
     * any workspace row still marked READY/INSTALLING would be a lie. Reset those
     * to DISABLED when the rootfs is absent so the UI offers a fresh install.
     */
    private suspend fun resetWorkspaceShellStatesForMissingRootfs() {
        val workspaces = runCatching { appDatabase.workspaceDao().getAll() }
            .getOrDefault(emptyList())
        if (workspaces.isEmpty()) return
        val workspacesRoot = File(context.filesDir, BackupArchiveFormat.WORKSPACES_DIR)
        val now = System.currentTimeMillis()
        for (ws in workspaces) {
            val status = ws.shellStatus
            if (status != me.rerere.workspace.WorkspaceShellStatus.READY.name &&
                status != me.rerere.workspace.WorkspaceShellStatus.INSTALLING.name
            ) {
                continue
            }
            val linuxDir = File(File(workspacesRoot, ws.root), "linux")
            val present = runCatching { linuxDir.hasUsableRootfs() }.getOrDefault(false)
            if (!present) {
                runCatching {
                    appDatabase.workspaceDao().updateShellStatus(
                        ws.id,
                        me.rerere.workspace.WorkspaceShellStatus.DISABLED.name,
                        now,
                    )
                }.onFailure { error ->
                    LogUtil.w(TAG_WebdavSynckt, "resetWorkspaceShellStates: failed for ${ws.id}: ${error.message}")
                }
            }
        }
    }
}

private fun addFileToZip(zipOut: ZipOutputStream, file: File, entryName: String) {
    file.source().buffer().inputStream().use { inputStream ->
        val zipEntry = ZipEntry(entryName)
        zipOut.putNextEntry(zipEntry)
        inputStream.copyTo(zipOut)
        zipOut.closeEntry()
        LogUtil.d(TAG_WebdavSynckt, "addFileToZip: Added $entryName (${file.length()} bytes) to zip")
    }
}

private fun addDirectoryToZip(zipOut: ZipOutputStream, entryName: String) {
    val normalizedName = if (entryName.endsWith('/')) entryName else "$entryName/"
    val zipEntry = ZipEntry(normalizedName)
    zipOut.putNextEntry(zipEntry)
    zipOut.closeEntry()
}

private fun addVirtualFileToZip(zipOut: ZipOutputStream, name: String, content: String) {
    val zipEntry = ZipEntry(name)
    zipOut.putNextEntry(zipEntry)
    zipOut.write(content.toByteArray())
    zipOut.closeEntry()
    LogUtil.i(TAG_WebdavSynckt, "addVirtualFileToZip: $name (${content.length} bytes)")
}

private suspend fun DavCollection.ensureCollectionExists() = withContext(Dispatchers.IO) {
    try {
        propfind(depth = 0) { response, relation ->
            LogUtil.i(TAG_WebdavSynckt, "ensureCollectionExists: $response $relation")
        }
    } catch (e: NotFoundException) {
        LogUtil.i(TAG_WebdavSynckt, "ensureCollectionExists: ${this@ensureCollectionExists.location}")
        mkCol(null) { response ->
            LogUtil.i(TAG_WebdavSynckt, "ensureCollectionExists: $response")
        }
    }
}

// ---- LogUtil.kt (file-private; grexlabs utils has no LogUtil) ----
private object LogUtil {
    inline fun d(tag: String, message: () -> String) {
        if (BuildConfig.DEBUG) {
            Log.d(tag, message())
        }
    }

    fun d(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(tag, message)
        }
    }

    inline fun i(tag: String, message: () -> String) {
        if (BuildConfig.DEBUG) {
            Log.i(tag, message())
        }
    }

    fun i(tag: String, message: String) {
        if (BuildConfig.DEBUG) {
            Log.i(tag, message)
        }
    }

    fun w(tag: String, message: String) {
        Log.w(tag, message)
    }

    fun w(tag: String, message: String, throwable: Throwable) {
        Log.w(tag, message, throwable)
    }

    fun e(tag: String, message: String) {
        Log.e(tag, message)
    }

    fun e(tag: String, message: String, throwable: Throwable) {
        Log.e(tag, message, throwable)
    }
}

// ---- WebDavClientFactory.kt ----
interface WebDavClientFactory {
    fun collection(config: WebDavConfig, path: String? = null): DavCollection

    fun hrefCollection(config: WebDavConfig, href: String): DavCollection

    fun putFile(collection: DavCollection, file: File, onResponse: (String) -> Unit)
}

// ---- BackupCleanupResult.kt ----
/**
 * Result of backup cleanup operation.
 * Tracks how much unsupported/deprecated data was cleaned during restore.
 */
data class BackupCleanupResult(
    /** Bytes of unknown/unsupported zip entries that were skipped */
    val unsupportedZipEntriesBytes: Long = 0,
    /** Number of assistants with invalid searchMode.Provider indices that were reset to Off */
    val invalidSearchModeCount: Int = 0,
    /** Number of orphaned tag references removed from assistants */
    val orphanedTagReferences: Int = 0,
    /** Number of orphaned favorite model references removed */
    val orphanedModelReferences: Int = 0,
) {
    /** Total count of issues found and fixed */
    val totalIssuesFixed: Int
        get() = invalidSearchModeCount + orphanedTagReferences + orphanedModelReferences

    /** Whether any cleanup was performed */
    val hasCleanup: Boolean
        get() = unsupportedZipEntriesBytes > 0 || totalIssuesFixed > 0

    /** Combine two results (useful when aggregating from multiple sources) */
    operator fun plus(other: BackupCleanupResult) = BackupCleanupResult(
        unsupportedZipEntriesBytes = unsupportedZipEntriesBytes + other.unsupportedZipEntriesBytes,
        invalidSearchModeCount = invalidSearchModeCount + other.invalidSearchModeCount,
        orphanedTagReferences = orphanedTagReferences + other.orphanedTagReferences,
        orphanedModelReferences = orphanedModelReferences + other.orphanedModelReferences,
    )
}

// ---- DatabaseSanitizer.kt ----
object DatabaseSanitizer {
    private const val TAG = "DatabaseSanitizer"

    /**
     * User-data tables copied into the clean Room database during restore.
     *
     * These are SQLite table names, which are not always the Kotlin entity names. Keep this
     * ordered like AppDatabase.entities so parent records are restored before dependent rows.
     * The backup round-trip test verifies this list against Room's current entity tables.
     */
    internal val PORTABLE_TABLES = listOf(
        "ConversationEntity",
        "MemoryEntity",
        "GenMediaEntity",
        "ChatEpisodeEntity",
        "embedding_cache",
        "daily_activity",
        "usage_stats",
        "chat_attachment",
        "conversation_attachment_ref",
        "workspaces",
        "memory_claim",
        "memory_claim_fts",
        "memory_episode_v3",
        "memory_episode_v3_fts",
        "memory_source_v3",
        "memory_source_v3_fts",
        "memory_ingest_state",
        "memory_projection",
    )

    val CHAT_TABLES = setOf(
        "ConversationEntity",
        "MemoryEntity",
        "GenMediaEntity",
        "ChatEpisodeEntity",
        "embedding_cache",
        "daily_activity",
        "usage_stats",
        "chat_attachment",
        "conversation_attachment_ref",
        "memory_claim",
        "memory_claim_fts",
        "memory_episode_v3",
        "memory_episode_v3_fts",
        "memory_source_v3",
        "memory_source_v3_fts",
        "memory_ingest_state",
        "memory_projection",
    )

    val WORKSPACE_TABLES = setOf(
        "workspaces",
    )

    data class SanitizationResult(
        val totalRows: Int = 0,
        val skippedRows: Int = 0,
        val skippedBytes: Long = 0,
        val issuesFixed: Int = 0,
        val details: String = ""
    ) {
        operator fun plus(other: SanitizationResult) = SanitizationResult(
            totalRows = this.totalRows + other.totalRows,
            skippedRows = this.skippedRows + other.skippedRows,
            skippedBytes = this.skippedBytes + other.skippedBytes,
            issuesFixed = this.issuesFixed + other.issuesFixed,
            details = (this.details + "\n" + other.details).trim()
        )
    }

    /**
     * Sanitizes the given source database file by copying valid data to a new database.
     * Returns the path to the sanitized database file.
     */
    fun sanitize(
        context: Context,
        sourceDbFile: File,
        targetDbName: String = "rikka_hub_sanitized",
        allowedTables: Set<String>? = null,
    ): Pair<File, SanitizationResult> {
        val targetDbFile = context.getDatabasePath(targetDbName)

        // Ensure clean state for target
        if (targetDbFile.exists()) {
            context.deleteDatabase(targetDbName)
        }

        // Initialize Target DB using Room to ensure schema creation
        val targetRoomDb = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            targetDbName
        )
            .allowMainThreadQueries() // Only for migration utility
            .build()

        // Force Open to create tables
        val targetDbInfo = targetRoomDb.openHelper.writableDatabase

        var totalResult = SanitizationResult()
        var sourceDb: SQLiteDatabase? = null

        try {
            val db = SQLiteDatabase.openDatabase(
                sourceDbFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            sourceDb = db

            val tablesToCopy = if (allowedTables != null) {
                PORTABLE_TABLES.filter { it in allowedTables }
            } else {
                PORTABLE_TABLES
            }

            for (table in tablesToCopy) {
                // Check if table exists in source
                try {
                    val cursor = db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table))
                    val exists = cursor.count > 0
                    cursor.close()

                    if (exists) {
                        val result = copyTable(db, targetDbInfo, table)
                        totalResult += result
                        LogUtil.i(TAG, "Sanitized table $table: $result")
                    } else {
                        LogUtil.w(TAG, "Table $table not found in source database, skipping")
                    }
                } catch (e: Exception) {
                    LogUtil.e(TAG, "Failed to check/process table $table", e)
                }
            }

        } catch (e: Exception) {
            LogUtil.e(TAG, "Critical error during sanitization", e)
            throw e
        } finally {
            sourceDb?.close()
            targetRoomDb.close()
        }

        return targetDbFile to totalResult
    }

    private fun copyTable(
        source: SQLiteDatabase,
        target: androidx.sqlite.db.SupportSQLiteDatabase,
        tableName: String
    ): SanitizationResult {
        var rows = 0
        var skipped = 0
        var skippedBytes = 0L

        var cursor: Cursor? = null
        try {
            cursor = source.query(tableName, null, null, null, null, null, null)

            // Get column names
            val columnNames = cursor.columnNames

            while (cursor.moveToNext()) {
                rows++
                try {
                    val values = ContentValues()
                    var rowBytes = 0L

                    for (colName in columnNames) {
                        val index = cursor.getColumnIndex(colName)
                        when (cursor.getType(index)) {
                            Cursor.FIELD_TYPE_NULL -> values.putNull(colName)
                            Cursor.FIELD_TYPE_INTEGER -> values.put(colName, cursor.getLong(index))
                            Cursor.FIELD_TYPE_FLOAT -> values.put(colName, cursor.getDouble(index))
                            Cursor.FIELD_TYPE_STRING -> {
                                val str = cursor.getString(index)
                                values.put(colName, str)
                                rowBytes += str.length
                            }
                            Cursor.FIELD_TYPE_BLOB -> {
                                val blob = cursor.getBlob(index)
                                values.put(colName, blob)
                                rowBytes += blob.size
                            }
                        }
                    }

                    target.insert(tableName, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE, values)

                } catch (e: Exception) {
                    LogUtil.w(TAG, "Error copying row in $tableName", e)
                    skipped++
                    // We can't easily estimate bytes of a row specifically if we failed to read it,
                    // but we can try to guess or just leave it.
                    // If the crash was in cursor.get...() then we missed it.
                }
            }
        } catch (e: Exception) {
            LogUtil.e(TAG, "Failed to query table $tableName", e)
            return SanitizationResult(totalRows = rows, skippedRows = rows, details = "Failed to read table $tableName: ${e.message}")
        } finally {
            cursor?.close()
        }

        return SanitizationResult(
            totalRows = rows,
            skippedRows = skipped,
            skippedBytes = skippedBytes,
            details = if (skipped > 0) "Skipped $skipped rows in $tableName" else ""
        )
    }

    /**
     * Creates a temporary sanitized copy of the live database containing only the specified tables.
     */
    fun createFilteredExportDatabase(
        context: Context,
        allowedTables: Set<String>,
    ): File {
        val liveDb = context.getDatabasePath(BackupArchiveFormat.DB_ENTRY)
        if (!liveDb.exists()) return liveDb
        val tempExportName = "export_db_${System.currentTimeMillis()}"
        val (file, _) = sanitize(
            context = context,
            sourceDbFile = liveDb,
            targetDbName = tempExportName,
            allowedTables = allowedTables,
        )
        return file
    }
}

// ---- BackupSharedPreferences.kt ----
@Serializable
data class SharedPreferencesSnapshot(
    val name: String,
    val entries: List<SharedPreferencesSnapshotEntry>,
)

@Serializable
data class SharedPreferencesSnapshotEntry(
    val key: String,
    val type: String,
    val value: JsonElement,
)

internal object SharedPreferencesSnapshotTypes {
    const val STRING = "string"
    const val BOOLEAN = "boolean"
    const val INT = "int"
    const val LONG = "long"
    const val FLOAT = "float"
    const val STRING_SET = "string_set"
}

internal fun buildSharedPreferencesSnapshot(
    storeName: String,
    entries: Map<String, *>,
): SharedPreferencesSnapshot {
    val snapshotEntries = entries.entries
        .sortedBy { it.key }
        .map { (key, value) ->
            when (value) {
                null -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.STRING,
                    value = JsonNull,
                )

                is String -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.STRING,
                    value = JsonPrimitive(value),
                )

                is Boolean -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.BOOLEAN,
                    value = JsonPrimitive(value),
                )

                is Int -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.INT,
                    value = JsonPrimitive(value),
                )

                is Long -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.LONG,
                    value = JsonPrimitive(value),
                )

                is Float -> SharedPreferencesSnapshotEntry(
                    key = key,
                    type = SharedPreferencesSnapshotTypes.FLOAT,
                    value = JsonPrimitive(value),
                )

                is Set<*> -> {
                    val strings = value.mapNotNull { it as? String }
                    require(strings.size == value.size) {
                        "Unsupported SharedPreferences string set value for key $key"
                    }
                    SharedPreferencesSnapshotEntry(
                        key = key,
                        type = SharedPreferencesSnapshotTypes.STRING_SET,
                        value = JsonArray(strings.sorted().map(::JsonPrimitive)),
                    )
                }

                else -> {
                    throw IllegalArgumentException(
                        "Unsupported SharedPreferences type for key $key: ${value::class.qualifiedName ?: value::class.simpleName ?: "Unknown"}"
                    )
                }
            }
        }
    return SharedPreferencesSnapshot(
        name = storeName,
        entries = snapshotEntries,
    )
}

internal fun exportSharedPreferencesSnapshot(
    context: Context,
    storeName: String,
): SharedPreferencesSnapshot {
    val prefs = context.applicationContext.getSharedPreferences(storeName, Context.MODE_PRIVATE)
    return buildSharedPreferencesSnapshot(storeName, prefs.all)
}

internal fun restoreSharedPreferencesSnapshot(
    context: Context,
    snapshot: SharedPreferencesSnapshot,
) {
    val prefs = context.applicationContext.getSharedPreferences(snapshot.name, Context.MODE_PRIVATE)
    restoreSharedPreferencesSnapshot(prefs, snapshot)
}

internal fun restoreSharedPreferencesSnapshot(
    prefs: SharedPreferences,
    snapshot: SharedPreferencesSnapshot,
) {
    val editor = prefs.edit().clear()
    snapshot.entries.forEach { entry ->
        when (entry.type) {
            SharedPreferencesSnapshotTypes.STRING -> {
                editor.putString(entry.key, entry.value.jsonPrimitiveOrNull?.contentOrNull)
            }

            SharedPreferencesSnapshotTypes.BOOLEAN -> {
                val value = entry.value.jsonPrimitiveOrNull?.booleanOrNull
                    ?: error("Invalid boolean SharedPreferences snapshot for ${entry.key}")
                editor.putBoolean(entry.key, value)
            }

            SharedPreferencesSnapshotTypes.INT -> {
                val value = entry.value.jsonPrimitiveOrNull?.intOrNull
                    ?: error("Invalid int SharedPreferences snapshot for ${entry.key}")
                editor.putInt(entry.key, value)
            }

            SharedPreferencesSnapshotTypes.LONG -> {
                val value = entry.value.jsonPrimitiveOrNull?.longOrNull
                    ?: error("Invalid long SharedPreferences snapshot for ${entry.key}")
                editor.putLong(entry.key, value)
            }

            SharedPreferencesSnapshotTypes.FLOAT -> {
                val value = entry.value.jsonPrimitiveOrNull?.floatOrNull
                    ?: error("Invalid float SharedPreferences snapshot for ${entry.key}")
                editor.putFloat(entry.key, value)
            }

            SharedPreferencesSnapshotTypes.STRING_SET -> {
                val value = (entry.value as? JsonArray)
                    ?.mapNotNull { it.jsonPrimitiveOrNull?.contentOrNull }
                    ?.toSet()
                    ?: error("Invalid string_set SharedPreferences snapshot for ${entry.key}")
                editor.putStringSet(entry.key, value)
            }

            else -> error("Unsupported SharedPreferences snapshot type: ${entry.type}")
        }
    }
    editor.commit()
}

// ---- ManagedFileRestore.kt ----
/**
 * Helpers for restoring managed file directories from a staged backup tree.
 *
 * Live directories are never wiped unless a staged copy actually exists. Swap uses a
 * backup-then-replace sequence so a mid-restore failure can roll live dirs back.
 */
internal fun resolveManagedDirsToRestore(
    manifest: BackupManifest?,
    stagedManagedDirs: Set<String>,
    stagedFilesDir: File,
): List<String> {
    val candidates = if (manifest?.formatVersion == BackupArchiveFormat.CURRENT_FORMAT_VERSION &&
        manifest.includesFiles
    ) {
        manifest.managedFileDirs
            .filter { BackupArchiveFormat.MANAGED_FILE_DIRS.contains(it) }
            .distinct()
    } else {
        stagedManagedDirs
            .filter { BackupArchiveFormat.MANAGED_FILE_DIRS.contains(it) }
            .distinct()
            .sorted()
    }
    // S14: do not wipe a live dir when the archive had no staged copy of it.
    return candidates.filter { dirName -> File(stagedFilesDir, dirName).exists() }
}

internal fun restoreManagedFileDirectories(
    liveFilesDir: File,
    stagedFilesDir: File,
    directoriesToRestore: List<String>,
    liveBackupDir: File,
) {
    if (directoriesToRestore.isEmpty()) {
        return
    }
    liveBackupDir.mkdirs()
    val replaced = mutableListOf<String>()
    try {
        directoriesToRestore.forEach { dirName ->
            val liveDir = File(liveFilesDir, dirName)
            val stagedDir = File(stagedFilesDir, dirName)
            if (!stagedDir.exists()) {
                return@forEach
            }
            if (dirName == BackupArchiveFormat.WORKSPACES_DIR) {
                restoreWorkspacesDir(stagedDir, liveDir)
                return@forEach
            }
            backupLiveDirectory(liveDir, File(liveBackupDir, dirName))
            replaced += dirName
            if (liveDir.exists()) {
                liveDir.deleteRecursively()
            }
            liveDir.mkdirs()
            mirrorDirectory(stagedDir, liveDir)
        }
        liveBackupDir.deleteRecursively()
    } catch (error: Exception) {
        replaced.asReversed().forEach { dirName ->
            val liveDir = File(liveFilesDir, dirName)
            val backupDir = File(liveBackupDir, dirName)
            if (liveDir.exists()) {
                liveDir.deleteRecursively()
            }
            if (backupDir.exists()) {
                liveDir.parentFile?.mkdirs()
                if (!backupDir.renameTo(liveDir)) {
                    liveDir.mkdirs()
                    mirrorDirectory(backupDir, liveDir)
                    backupDir.deleteRecursively()
                }
            }
        }
        throw error
    }
}

/**
 * Restores the workspaces directory without disturbing the on-device Linux rootfs.
 *
 * Backups intentionally omit each workspace's reinstallable `linux/` rootfs (and `tmp/`
 * scratch space), so a plain delete-and-mirror would destroy a perfectly good rootfs and
 * force a lengthy reinstall on every restore. Instead we replace only the backed-up
 * subtrees (e.g. `files/`) per workspace and leave the excluded subdirs untouched.
 */
internal fun restoreWorkspacesDir(stagedDir: File, liveDir: File) {
    liveDir.mkdirs()
    if (!stagedDir.exists()) return

    stagedDir.listFiles()?.forEach { stagedChild ->
        val liveChild = File(liveDir, stagedChild.name)
        if (stagedChild.isDirectory) {
            liveChild.mkdirs()
            stagedChild.listFiles()?.forEach { stagedSub ->
                if (stagedSub.name in BackupArchiveFormat.WORKSPACE_EXCLUDED_SUBDIRS) {
                    return@forEach
                }
                val liveSub = File(liveChild, stagedSub.name)
                if (liveSub.exists()) {
                    liveSub.deleteRecursively()
                }
                if (stagedSub.isDirectory) {
                    liveSub.mkdirs()
                    mirrorDirectory(stagedSub, liveSub)
                } else {
                    liveSub.parentFile?.mkdirs()
                    stagedSub.copyTo(liveSub, overwrite = true)
                }
            }
        } else {
            if (liveChild.exists()) {
                liveChild.deleteRecursively()
            }
            liveChild.parentFile?.mkdirs()
            stagedChild.copyTo(liveChild, overwrite = true)
        }
    }
}

internal fun mirrorDirectory(sourceDir: File, targetDir: File) {
    sourceDir.walkTopDown().forEach { source ->
        val relative = source.relativeTo(sourceDir)
        val target = File(targetDir, relative.path)
        if (source.isDirectory) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            source.copyTo(target, overwrite = true)
        }
    }
}

private fun backupLiveDirectory(liveDir: File, backupDir: File) {
    if (!liveDir.exists()) {
        return
    }
    if (backupDir.exists()) {
        backupDir.deleteRecursively()
    }
    backupDir.parentFile?.mkdirs()
    if (!liveDir.renameTo(backupDir)) {
        backupDir.mkdirs()
        mirrorDirectory(liveDir, backupDir)
    }
}

