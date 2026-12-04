package com.grexlabs.ai.ui.pages.backup

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.provider.ProviderSetting
import com.grexlabs.ai.data.ai.models.ModelMetadataResolver
import com.grexlabs.ai.data.datastore.Settings
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.datastore.WebDavConfig
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.files.FilesManager
import com.grexlabs.ai.service.workspace.WorkspaceEnvironmentManager
import com.grexlabs.ai.data.sync.BackupContentOption
import com.grexlabs.ai.data.sync.webdav.WebDavBackupItem
import com.grexlabs.ai.data.sync.importer.ChatboxImporter
import com.grexlabs.ai.data.sync.importer.CherryStudioProviderImporter
import com.grexlabs.ai.data.sync.importer.DeepSeekImportResult
import com.grexlabs.ai.data.sync.importer.DeepSeekMigrator
import com.grexlabs.ai.data.sync.WebdavSync
import com.grexlabs.ai.data.sync.S3Sync
import com.grexlabs.ai.data.sync.S3BackupItem
import com.grexlabs.ai.utils.UiState
import java.io.File

private const val TAG = "BackupVM"

class BackupVM(
    private val settingsStore: SettingsStore,
    private val webdavSync: WebdavSync,
    private val s3Sync: S3Sync,
    private val modelMetadataResolver: ModelMetadataResolver,
    private val conversationRepository: com.grexlabs.ai.data.repository.ConversationRepository,
    private val environmentManager: WorkspaceEnvironmentManager,
    private val deepSeekMigrator: DeepSeekMigrator,
    private val filesManager: FilesManager,
) : ViewModel() {
    val settings = settingsStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = Settings.dummy()
    )

    val localBackupItems = MutableStateFlow<List<WebDavConfig.BackupItem>>(WebDavConfig.BackupItem.entries)

    fun updateLocalBackupItems(items: List<WebDavConfig.BackupItem>) {
        localBackupItems.value = items
    }

    val webDavBackupItems = MutableStateFlow<UiState<List<WebDavBackupItem>>>(UiState.Idle)

    init {
        loadBackupFileItems()
    }

    fun updateSettings(fn: (Settings) -> Settings) {
        viewModelScope.launch {
            settingsStore.update(fn)
        }
    }

    fun updateSettings(settings: Settings) {
        viewModelScope.launch {
            settingsStore.update { settings }
        }
    }

    val s3BackupItems = MutableStateFlow<UiState<List<S3BackupItem>>>(UiState.Idle)

    fun loadS3BackupFileItems() {
        viewModelScope.launch {
            runCatching {
                s3BackupItems.emit(UiState.Loading)
                s3BackupItems.emit(
                    value = UiState.Success(
                        data = s3Sync.listBackupFiles(config = settings.value.s3Config)
                    )
                )
            }.onFailure {
                s3BackupItems.emit(UiState.Error(it))
            }
        }
    }

    suspend fun testS3() {
        s3Sync.testS3(settings.value.s3Config)
    }

    suspend fun backupToS3() {
        s3Sync.backupToS3(settings.value.s3Config)
    }

    suspend fun restoreFromS3(item: S3BackupItem) {
        s3Sync.restoreFromS3(settings.value.s3Config, item)
    }

    suspend fun deleteS3BackupFile(item: S3BackupItem) {
        s3Sync.deleteS3BackupFile(settings.value.s3Config, item)
    }

    fun loadBackupFileItems() {
        viewModelScope.launch {
            runCatching {
                webDavBackupItems.emit(UiState.Loading)
                webDavBackupItems.emit(
                    value = UiState.Success(
                        data = webdavSync.listBackupFiles(
                            webDavConfig = settings.value.webDavConfig
                        ).sortedByDescending { it.lastModified }
                    )
                )
            }.onFailure {
                webDavBackupItems.emit(UiState.Error(it))
            }
        }
    }

    suspend fun testWebDav() {
        webdavSync.testWebdav(settings.value.webDavConfig)
    }

    suspend fun backup() {
        webdavSync.backupToWebDav(settings.value.webDavConfig)
    }

    suspend fun restore(item: WebDavBackupItem): WebdavSync.RestoreResult {
        val result = webdavSync.restoreFromWebDav(webDavConfig = settings.value.webDavConfig, item = item)
        environmentManager.autoRestoreWorkspaces(result.workspacesMetadata)
        return result
    }

    suspend fun deleteWebDavBackupFile(item: WebDavBackupItem) {
        webdavSync.deleteWebDavBackupFile(settings.value.webDavConfig, item)
    }

    suspend fun exportToFile(
        selectedContent: Set<BackupContentOption>? = null,
        selectedKeyIds: Set<kotlin.uuid.Uuid>? = null,
    ): File {
        return webdavSync.prepareBackupFile(
            settings.value.webDavConfig.copy(items = WebDavConfig.BackupItem.entries),
            selectedContent = selectedContent,
            selectedKeyIds = selectedKeyIds,
        )
    }

    suspend fun restoreFromLocalFile(file: File): WebdavSync.RestoreResult {
        val result = webdavSync.restoreFromLocalFile(file, settings.value.webDavConfig)
        environmentManager.autoRestoreWorkspaces(result.workspacesMetadata)
        return result
    }

    suspend fun getAssistantsSnapshot(): List<Assistant> {
        return settingsStore.settingsFlow.first().assistants
    }
    
    fun restartApp(context: android.content.Context) {
        val packageManager = context.packageManager
        val intent = packageManager.getLaunchIntentForPackage(context.packageName)
        val componentName = intent?.component
        val mainIntent = android.content.Intent.makeRestartActivityTask(componentName)
        context.startActivity(mainIntent)
        kotlin.system.exitProcess(0)
    }

    suspend fun restoreFromChatBox(file: File) {
        val current = settingsStore.settingsFlow.first()
        val conversations = mutableListOf<Conversation>()
        val imported = ChatboxImporter.importStreaming(
            file = file,
            assistantId = current.assistantId,
            providers = current.providers,
            saveImage = { resource ->
                filesManager.createChatFilesByByteArrays(
                    byteArrays = listOf(resource.bytes),
                    displayName = resource.fileName,
                    mimeType = resource.mimeType,
                ).firstOrNull()?.toString()
            },
            onConversation = { conversations.add(it) },
        )

        val resolvedProviders = imported.providers.map(modelMetadataResolver::applyToProvider)

        if (resolvedProviders.isEmpty() && conversations.isEmpty()) {
            throw IllegalArgumentException("No importable data found in ChatBox export")
        }

        conversations.forEach { conversation ->
            conversationRepository.insertConversation(conversation)
        }

        Log.i(TAG, "restoreFromChatBox: import ${resolvedProviders.size} providers, ${conversations.size} conversations")

        settingsStore.update { current ->
            if (resolvedProviders.isEmpty()) {
                current
            } else {
                current.copy(
                    providers = mergeImportedProviders(current.providers, resolvedProviders)
                )
            }
        }
    }

    suspend fun restoreFromDeepSeek(uri: Uri): DeepSeekImportResult {
        return deepSeekMigrator.import(uri)
    }

    suspend fun restoreFromCherryStudio(file: File) {
        val importedProviders = withContext(Dispatchers.IO) {
            CherryStudioProviderImporter.importProviders(file)
        }

        val resolvedProviders = importedProviders.map(modelMetadataResolver::applyToProvider)

        if (resolvedProviders.isEmpty()) {
            throw IllegalArgumentException("No importable providers found in Cherry Studio backup")
        }

        Log.i(TAG, "restoreFromCherryStudio: import ${resolvedProviders.size} providers: $resolvedProviders")
        settingsStore.update { current ->
            current.copy(
                providers = mergeImportedProviders(current.providers, resolvedProviders)
            )
        }
    }

    private fun mergeImportedProviders(
        existingProviders: List<ProviderSetting>,
        importedProviders: List<ProviderSetting>,
    ): List<ProviderSetting> {
        val importedKeys = importedProviders.map(::providerImportKey).toSet()
        return importedProviders.distinctBy(::providerImportKey) +
            existingProviders.filterNot { providerImportKey(it) in importedKeys }
    }

    private fun providerImportKey(provider: ProviderSetting): String {
        return when (provider) {
            is ProviderSetting.OpenAI -> "openai|${provider.baseUrl}|${provider.apiKey}"
            is ProviderSetting.Google -> "google|${provider.baseUrl}|${provider.apiKey}"
            is ProviderSetting.Claude -> "claude|${provider.baseUrl}|${provider.apiKey}"
            is ProviderSetting.ComfyUI -> "comfyui|${provider.baseUrl}|${provider.workflowJson.hashCode()}"
            is ProviderSetting.LiteRtLocal -> "litert_local"
            is ProviderSetting.ChatGPT -> "chatgpt|${provider.id}"
            is ProviderSetting.Grok -> "grok|${provider.id}"
            is ProviderSetting.Account -> "account|${provider.id}"

            is ProviderSetting.DrawFreeAai -> "draw_freeaai"
        }
    }
}
