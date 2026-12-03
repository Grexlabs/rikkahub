package com.grexlabs.ai.data.datastore

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.grexlabs.ai.BuildConfig
import com.grexlabs.ai.data.ai.models.ModelCatalogSnapshot
import com.grexlabs.ai.data.ai.models.inferFamilyEntry
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.AssistantSearchMode
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.model.TextSelectionAction
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import me.rerere.ai.provider.ApiKeyEntry
import me.rerere.ai.provider.ContextLimitSource
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.withApiKeyPool
import me.rerere.ai.util.PooledKey
import me.rerere.locallm.InstalledLocalModel
import me.rerere.locallm.effectiveRuntimeContextLength
import me.rerere.tts.provider.TTSProviderSetting
import me.rerere.tts.provider.TTSVoice
import me.rerere.tts.provider.findTtsVoice
import me.rerere.tts.provider.withVoiceApplied
import kotlin.uuid.Uuid

// ============================================================================
// Model & settings constants
// ============================================================================

val DISABLED_MODEL_ID: Uuid = Uuid.parse("00000000-0000-0000-0000-000000000000")

internal val KILO_FREE_SUBAGENT_MODEL_ID = Uuid.parse("c1d2e3f4-a5b6-47c8-9d0e-3f4a5b6c7d8e")

val DEFAULT_SYSTEM_TTS_VOICE_ID: Uuid = Uuid.parse("65e59f2d-31a4-4db4-99dd-ef2f8a9a8a38")

internal val DEFAULT_ASSISTANTS_IDS = DEFAULT_ASSISTANTS.map { it.id }

// ============================================================================
// Conversation context
// ============================================================================

data class ConversationContext(
    val assistantId: Uuid,
    val assistant: Assistant,
    val chatModel: Model?,
    val searchMode: AssistantSearchMode,
    val displaySetting: DisplaySetting,
)

// ============================================================================
// RP style / TTS text filter rules
// ============================================================================

@Serializable
data class RpStyleRule(
    val id: String = Uuid.random().toString(),
    val pattern: String = "*",
    val colorHex: String = "#808080",
    val enabled: Boolean = true
)

@Serializable
data class TtsTextFilterRule(
    val id: String = Uuid.random().toString(),
    val pattern: String = "*",
    val mode: TtsFilterMode = TtsFilterMode.SKIP,
    val enabled: Boolean = true
)

@Serializable
enum class TtsFilterMode {
    SKIP,
    ONLY_READ
}

// ============================================================================
// TTS autoplay
// ============================================================================

@Serializable
enum class TtsAutoplayMode {
    OFF,
    AFTER_GENERATION,
    WHILE_GENERATING,
}

fun TtsAutoplayMode.asEnabledMode(): TtsAutoplayMode {
    return when (this) {
        TtsAutoplayMode.OFF -> TtsAutoplayMode.OFF
        TtsAutoplayMode.AFTER_GENERATION,
        TtsAutoplayMode.WHILE_GENERATING -> TtsAutoplayMode.WHILE_GENERATING
    }
}

// ============================================================================
// Fonts
// ============================================================================

@Serializable
enum class FontSource {
    System,
    SystemCode,
    Custom
}

@Serializable
data class FontAxis(
    val tag: String,
    val name: String,
    val minValue: Float,
    val maxValue: Float,
    val defaultValue: Float,
    val currentValue: Float = defaultValue
)

@Serializable
data class FontFeature(
    val tag: String,
    val name: String,
    val enabled: Boolean = true
)

@Serializable
data class FontConfig(
    val fontSource: FontSource = FontSource.System,
    val customFontPath: String? = null,
    val customFontName: String? = null,
    val weight: Float = 400f,
    val width: Float = 100f,
    val roundness: Float = 100f,
    val grade: Float = 0f,
    val slant: Float = 0f,
    val fontSize: Float = 1.0f,
    val lineHeight: Float = 1.0f,
    val letterSpacing: Float = 0f,
    val customAxes: List<FontAxis> = emptyList(),
    val features: List<FontFeature> = emptyList()
) {
    companion object {
        val DEFAULT_EXPRESSIVE = FontConfig(
            fontSource = FontSource.System,
            roundness = 100f
        )
        val DEFAULT_NORMAL = FontConfig(
            fontSource = FontSource.System,
            roundness = 0f
        )
        val DEFAULT_CODE = FontConfig(
            fontSource = FontSource.SystemCode,
            roundness = 0f,
            weight = 400f
        )
    }
}

@Serializable
data class FontSettings(
    val useSameFontForHeadersAndContent: Boolean = true,
    val usePhoneSystemFont: Boolean = false,
    val headerFont: FontConfig = FontConfig.DEFAULT_EXPRESSIVE,
    val contentFont: FontConfig = FontConfig.DEFAULT_EXPRESSIVE,
    val codeFont: FontConfig = FontConfig.DEFAULT_CODE
)

internal fun FontSettings.normalize(): FontSettings {
    return copy(
        useSameFontForHeadersAndContent = true,
        contentFont = headerFont
    )
}

// ============================================================================
// New chat styles / provider view mode
// ============================================================================

@Serializable
enum class NewChatHeaderStyle {
    NONE,
    GREETING,
    BIG_ICON
}

@Serializable
enum class NewChatContentStyle {
    NONE,
    TEMPLATES,
    ACTIONS
}

@Serializable
enum class ProviderViewMode {
    LIST,
    GRID
}

// ============================================================================
// Text selection helpers
// ============================================================================

fun Settings.resolveTextSelectionAssistant(): Assistant {
    return textSelectionConfig.assistantId?.let { getAssistantById(it) }
        ?: getCurrentAssistant()
}

fun Settings.resolveAssistantOverlayAssistant(): Assistant {
    return assistantOverlayConfig.assistantId?.let { getAssistantById(it) }
        ?: getCurrentAssistant()
}

fun Settings.findTextSelectionAction(actionId: String): TextSelectionAction? {
    return textSelectionConfig.actions.find { it.id == actionId }
}

fun Settings.getTextSelectionActionModel(
    actionId: String,
    assistant: Assistant = resolveTextSelectionAssistant(),
): Model? {
    findTextSelectionAction(actionId)?.modelId?.let { configuredModelId ->
        findModelById(configuredModelId)?.let { return it }
    }

    return getChatModelForAssistant(assistant)
}

// ============================================================================
// Conversation context resolution
// ============================================================================

fun Settings.resolveConversationContext(assistantId: Uuid): ConversationContext {
    val assistant = getAssistantById(assistantId) ?: getCurrentAssistant()
    return ConversationContext(
        assistantId = assistant.id,
        assistant = assistant,
        chatModel = findModelById(assistant.chatModelId ?: chatModelId),
        searchMode = assistant.searchMode,
        displaySetting = getEffectiveDisplaySetting(assistant),
    )
}

fun Settings.resolveConversationContext(conversation: Conversation): ConversationContext {
    return resolveConversationContext(conversation.assistantId)
}

fun Settings.getChatModelForAssistant(assistant: Assistant): Model? {
    return findModelById(assistant.chatModelId ?: chatModelId)
}

// ============================================================================
// Effective display setting (per-assistant UI overrides)
// ============================================================================

fun Settings.getEffectiveDisplaySetting(assistant: Assistant? = null): DisplaySetting {
    val ui = (assistant ?: getCurrentAssistant()).uiSettings
    val effectiveShowModelIcon = ui.showAssistantAvatar ?: displaySetting.showModelIcon
    return displaySetting.copy(
        showUserAvatar = ui.showUserAvatar ?: displaySetting.showUserAvatar,
        showModelIcon = effectiveShowModelIcon,
        // The "Show character avatar and name" toggle controls both the avatar and the name;
        // hiding the avatar also hides the character name.
        showModelName = effectiveShowModelIcon && displaySetting.showModelName,
        showAssistantBubbles = ui.showAssistantBubbles ?: displaySetting.showAssistantBubbles,
        showTokenUsage = ui.showTokenUsage ?: displaySetting.showTokenUsage,
        autoCloseThinking = ui.autoCloseThinking ?: displaySetting.autoCloseThinking,
        showMessageJumper = ui.showMessageJumper ?: displaySetting.showMessageJumper,
        messageJumperOnLeft = ui.messageJumperOnLeft ?: displaySetting.messageJumperOnLeft,
        fontSizeRatio = ui.fontSizeRatio ?: displaySetting.fontSizeRatio,
        codeBlockAutoWrap = ui.codeBlockAutoWrap ?: displaySetting.codeBlockAutoWrap,
        codeBlockAutoCollapse = ui.codeBlockAutoCollapse ?: displaySetting.codeBlockAutoCollapse,
        showContextStacks = ui.showContextStacks ?: displaySetting.showContextStacks,
        newChatHeaderStyle = ui.newChatHeaderStyle ?: displaySetting.newChatHeaderStyle,
        newChatContentStyle = ui.newChatContentStyle ?: displaySetting.newChatContentStyle,
        newChatShowAvatar = ui.newChatShowAvatar ?: displaySetting.newChatShowAvatar,
    )
}

// ============================================================================
// TTS helpers
// ============================================================================

fun Settings.getSelectedTTSVoice(): Pair<TTSProviderSetting, TTSVoice>? {
    val selectedProvider = getSelectedTTSProvider()
    return ttsProviders.findTtsVoice(selectedTTSVoiceId)
        ?: selectedProvider?.voices?.firstOrNull()?.let { voice -> selectedProvider to voice }
        ?: ttsProviders.firstOrNull()?.voices?.firstOrNull()?.let { voice -> ttsProviders.first() to voice }
}

fun Settings.getEffectiveTTSVoice(assistant: Assistant? = null): Pair<TTSProviderSetting, TTSVoice>? {
    val assistantVoice = assistant?.ttsVoiceId?.let { ttsProviders.findTtsVoice(it) }
    return assistantVoice ?: getSelectedTTSVoice()
}

fun Settings.getEffectiveTTSProvider(assistant: Assistant? = null): TTSProviderSetting? {
    val (provider, voice) = getEffectiveTTSVoice(assistant) ?: return getSelectedTTSProvider()
    return provider.withVoiceApplied(voice)
}

fun Settings.getEffectiveTtsAutoplayMode(assistant: Assistant? = null): TtsAutoplayMode {
    return (assistant?.ttsAutoplayMode ?: ttsAutoplayMode).asEnabledMode()
}

// ============================================================================
// Model reference cleanup
// ============================================================================

internal fun Settings.clearMissingModelReferences(): Settings {
    val allModels = providers.flatMap { it.models }
    val allModelIds = allModels.map { it.id }.toSet()
    // Prefer a fast free chat model (Kilo Auto) as the fallback so a fresh install
    // starts fast instead of on a heavyweight model.
    val chatFallback = allModels.firstOrNull { it.id == KILO_FREE_SUBAGENT_MODEL_ID }?.id
        ?: allModels.firstOrNull { it.id == KILO_AUTO_FREE_MODEL_ID }?.id
        ?: allModels.firstOrNull { it.type == ModelType.CHAT }?.id
        ?: Uuid.random()
    val imageFallback = allModels.firstOrNull { it.type == ModelType.IMAGE }?.id ?: Uuid.random()
    val embeddingFallback = allModels.firstOrNull { it.type == ModelType.EMBEDDING }?.id ?: DISABLED_MODEL_ID
    val multimodalFallback = allModels.firstOrNull {
        it.type == ModelType.CHAT && it.inputModalities.contains(Modality.IMAGE)
    }?.id ?: chatFallback

    fun Uuid.ensureValid(fallback: Uuid): Uuid {
        return if (this in allModelIds) this else fallback
    }

    fun Uuid.ensureValidOrDisabled(fallback: Uuid): Uuid {
        return if (this == DISABLED_MODEL_ID) this else ensureValid(fallback)
    }

    fun Uuid?.ensureValidOrNull(): Uuid? {
        return this?.takeIf { it in allModelIds }
    }

    val updatedAssistants = assistants.map { assistant ->
        assistant.copy(
            chatModelId = assistant.chatModelId.ensureValidOrNull(),
            backgroundModelId = assistant.backgroundModelId.ensureValidOrNull(),
            embeddingModelId = assistant.embeddingModelId.ensureValidOrNull(),
            summarizerModelId = assistant.summarizerModelId.ensureValidOrNull(),
        )
    }

    return copy(
        chatModelId = chatModelId.ensureValid(chatFallback),
        titleModelId = titleModelId.ensureValid(chatFallback),
        summarizerModelId = summarizerModelId.ensureValidOrNull(),
        subagentModelId = subagentModelId.ensureValidOrNull() ?: KILO_FREE_SUBAGENT_MODEL_ID,
        imageGenerationModelId = imageGenerationModelId.ensureValid(imageFallback),
        translateModeId = translateModeId.ensureValid(chatFallback),
        ocrModelId = ocrModelId.ensureValid(multimodalFallback),
        embeddingModelId = embeddingModelId.ensureValidOrDisabled(embeddingFallback),
        favoriteModels = favoriteModels.filter { it in allModelIds },
        assistants = updatedAssistants,
        textSelectionConfig = textSelectionConfig.copy(
            assistantId = textSelectionConfig.assistantId?.takeIf { id -> updatedAssistants.any { it.id == id } },
            actions = textSelectionConfig.actions.map { action ->
                action.copy(modelId = action.modelId.ensureValidOrNull())
            }
        ),
        assistantOverlayConfig = assistantOverlayConfig.copy(
            assistantId = assistantOverlayConfig.assistantId?.takeIf { id -> updatedAssistants.any { it.id == id } },
            modelId = assistantOverlayConfig.modelId.ensureValidOrNull(),
        ),
    )
}

// ============================================================================
// Local model sync
// ============================================================================

/**
 * If any on-device model is installed, the Local provider must exist so it shows on the
 * providers screen. An empty install list never creates a provider (that would undo an
 * intentional delete).
 */
fun Settings.withSyncedLocalProviderModels(
    llmAndEmbeddingModels: List<Model>,
    sttModels: List<Model>,
): Settings {
    val mergedModels = sttModels + llmAndEmbeddingModels
    val current = providers.filterIsInstance<ProviderSetting.LiteRtLocal>().firstOrNull()
    if (current == null) {
        if (mergedModels.isEmpty()) return this
        return copy(providers = providers + ProviderSetting.LiteRtLocal(models = mergedModels))
    }
    if (current.models == mergedModels) return this
    return copy(
        providers = providers.map { provider ->
            if (provider is ProviderSetting.LiteRtLocal) provider.copy(models = mergedModels) else provider
        }
    )
}

/** Keeps LiteRT's selectable model metadata aligned with the context the runtime really loads. */
suspend fun syncInstalledLocalModelsToSettings(
    installed: List<InstalledLocalModel>,
    totalRamGb: Int,
    settingsStore: SettingsStore,
    catalogSnapshot: ModelCatalogSnapshot?,
) {
    val settings = settingsStore.settingsFlow.first { !it.init }
    val local = settings.providers.filterIsInstance<ProviderSetting.LiteRtLocal>().firstOrNull()
    if (local == null && installed.isEmpty()) return
    val existingByModelId = local?.models.orEmpty().associateBy { it.modelId }
    val llmModels = installed.map { installedModel ->
        installedModel.toSettingsModel(existingByModelId[installedModel.id], catalogSnapshot, totalRamGb)
    }
    val sttModels = local?.models.orEmpty().filter { it.type == ModelType.STT }
    val updated = settings.withSyncedLocalProviderModels(
        llmAndEmbeddingModels = llmModels,
        sttModels = sttModels,
    )
    if (updated.providers == settings.providers) return
    settingsStore.update { updated.clearMissingModelReferences() }
}

private fun InstalledLocalModel.toSettingsModel(
    existing: Model?,
    catalogSnapshot: ModelCatalogSnapshot?,
    totalRamGb: Int,
): Model {
    val iconUrl = catalogSnapshot?.inferFamilyEntry(displayName)?.iconUrl
    if (isEmbedding) {
        return (existing ?: Model()).copy(
            modelId = id,
            displayName = displayName,
            type = ModelType.EMBEDDING,
            inputModalities = listOf(Modality.TEXT),
            outputModalities = listOf(Modality.TEXT),
            abilities = emptyList(),
            iconUrl = iconUrl,
            customIconUri = customIconUri,
        )
    }
    return (existing ?: Model()).copy(
        modelId = id,
        displayName = displayName,
        type = ModelType.CHAT,
        inputModalities = buildList {
            add(Modality.TEXT)
            if (supportsImage) add(Modality.IMAGE)
            if (supportsAudio) add(Modality.AUDIO)
        },
        outputModalities = listOf(Modality.TEXT),
        abilities = buildList {
            add(ModelAbility.TOOL)
            if (supportsThinking) add(ModelAbility.REASONING)
        },
        contextWindowTokens = effectiveRuntimeContextLength(totalRamGb),
        contextLimitSource = ContextLimitSource.RUNTIME,
        iconUrl = iconUrl,
        customIconUri = customIconUri,
    )
}

// ============================================================================
// Secure storage for secrets
// ============================================================================

/**
 * Secure storage for sensitive data like API keys and passwords.
 * Uses Android's EncryptedSharedPreferences backed by the Keystore.
 *
 * Secrets are stored encrypted at rest and decrypted only when accessed.
 * Export/backup operations should call getSecretForExport() to get decrypted values.
 */
class SecureStore(context: Context) {
    companion object {
        private const val TAG = "SecureStore"
        private const val PREFS_NAME = "encrypted_secrets"
    }

    private val masterKey: MasterKey by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
    }

    private var fallbackMap: MutableMap<String, String>? = null

    private val encryptedPrefs: SharedPreferences? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        try {
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize EncryptedSharedPreferences", e)
            try {
                // Delete the corrupted file and retry once
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
                val file = java.io.File(context.applicationInfo.dataDir, "shared_prefs/$PREFS_NAME.xml")
                if (file.exists()) { file.delete() }

                EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (e2: Exception) {
                Log.e(TAG, "Failed to initialize EncryptedSharedPreferences after clearing", e2)
                fallbackMap = mutableMapOf()
                null
            }
        }
    }

    /**
     * Store a secret securely.
     * @param key Unique identifier for this secret (e.g., "provider_apikey_<uuid>")
     * @param value The secret value to encrypt and store
     */
    fun putSecret(key: String, value: String) {
        val prefs = encryptedPrefs
        if (prefs != null) {
            val success = prefs.edit().putString(key, value).commit()
            if (!success) {
                Log.e(TAG, "Failed to store secret for key: $key")
            }
        } else {
            fallbackMap?.put(key, value)
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Stored secret for key: $key")
        }
    }

    /**
     * Retrieve a decrypted secret.
     * @param key The identifier used when storing
     * @return The decrypted secret value, or null if not found
     */
    fun getSecret(key: String): String? {
        return encryptedPrefs?.getString(key, null) ?: fallbackMap?.get(key)
    }

    /**
     * Remove a stored secret.
     * @param key The identifier to remove
     */
    fun removeSecret(key: String) {
        val prefs = encryptedPrefs
        if (prefs != null) {
            val success = prefs.edit().remove(key).commit()
            if (!success) {
                Log.e(TAG, "Failed to remove secret for key: $key")
            }
        } else {
            fallbackMap?.remove(key)
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Removed secret for key: $key")
        }
    }

    /**
     * Check if a secret exists.
     * @param key The identifier to check
     */
    fun hasSecret(key: String): Boolean {
        return encryptedPrefs?.contains(key) ?: fallbackMap?.containsKey(key) ?: false
    }

    /**
     * Get all secret keys (not values!) for enumeration.
     * Useful for migration and cleanup.
     */
    fun getAllKeys(): Set<String> {
        return encryptedPrefs?.all?.keys ?: fallbackMap?.keys ?: emptySet()
    }

    /**
     * Get a secret for export/backup purposes.
     * This returns the decrypted value which should only be used for backup files.
     * The backup system will re-encrypt these values on import.
     */
    fun getSecretForExport(key: String): String? {
        return getSecret(key)
    }

    /**
     * Import a secret from a backup file.
     * This takes a plaintext value (from backup) and encrypts it.
     */
    fun importSecret(key: String, plaintextValue: String) {
        putSecret(key, plaintextValue)
    }

    /**
     * Clear all secrets.
     * Use with caution - typically only for debugging or factory reset.
     */
    fun clearAll() {
        val prefs = encryptedPrefs
        if (prefs != null) {
            val success = prefs.edit().clear().commit()
            if (!success) {
                Log.e(TAG, "Failed to clear encrypted secrets")
            }
        } else {
            fallbackMap?.clear()
        }
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Cleared all secrets")
        }
    }
}

/**
 * Manages secrets for providers and other sensitive data.
 * Handles migration from plaintext DataStore to encrypted SecureStore.
 *
 * Key naming conventions:
 * - Provider API key: "provider_apikey_{providerId}"
 * - Provider API key pool: "provider_apikey_pool_{providerId}_{entryId}"
 * - Provider private key (Vertex AI): "provider_privatekey_{providerId}"
 * - WebDAV password: "webdav_password"
 */
class SecretKeyManager(
    private val secureStore: SecureStore
) {
    companion object {
        private const val PROVIDER_APIKEY_PREFIX = "provider_apikey_"
        private const val PROVIDER_APIKEY_POOL_PREFIX = "provider_apikey_pool_"
        private const val PROVIDER_PRIVATEKEY_PREFIX = "provider_privatekey_"
        private const val TTS_PROVIDER_APIKEY_PREFIX = "tts_provider_apikey_"
        private const val WEBDAV_PASSWORD_KEY = "webdav_password"
        private const val HUGGINGFACE_TOKEN_KEY = "huggingface_token"
        private const val MCP_OAUTH_PREFIX = "mcp_oauth_"
    }

    // ========== Provider API Key Management ==========

    /**
     * Get the API key for a provider. First checks SecureStore, then falls back
     * to the plaintext value (for migration).
     */
    fun getApiKey(providerId: Uuid, plaintextFallback: String): String {
        val key = "$PROVIDER_APIKEY_PREFIX$providerId"
        return secureStore.getSecret(key) ?: plaintextFallback
    }

    /**
     * Store an API key securely for a provider.
     */
    fun setApiKey(providerId: Uuid, apiKey: String) {
        val key = "$PROVIDER_APIKEY_PREFIX$providerId"
        if (apiKey.isNotBlank()) {
            secureStore.putSecret(key, apiKey)
        } else {
            secureStore.removeSecret(key)
        }
    }

    /**
     * Get the private key for a Google Vertex AI provider.
     */
    fun getPrivateKey(providerId: Uuid, plaintextFallback: String): String {
        val key = "$PROVIDER_PRIVATEKEY_PREFIX$providerId"
        return secureStore.getSecret(key) ?: plaintextFallback
    }

    /**
     * Store a private key securely for a Google Vertex AI provider.
     */
    fun setPrivateKey(providerId: Uuid, privateKey: String) {
        val key = "$PROVIDER_PRIVATEKEY_PREFIX$providerId"
        if (privateKey.isNotBlank()) {
            secureStore.putSecret(key, privateKey)
        } else {
            secureStore.removeSecret(key)
        }
    }

    /**
     * Get an API key from the pool for a provider.
     */
    fun getPoolApiKey(providerId: Uuid, entryId: Uuid, plaintextFallback: String = ""): String {
        val key = "$PROVIDER_APIKEY_POOL_PREFIX${providerId}_$entryId"
        return secureStore.getSecret(key) ?: plaintextFallback
    }

    /**
     * Store an API key in the pool securely for a provider.
     */
    fun setPoolApiKey(providerId: Uuid, entryId: Uuid, apiKey: String) {
        val key = "$PROVIDER_APIKEY_POOL_PREFIX${providerId}_$entryId"
        if (apiKey.isNotBlank()) {
            secureStore.putSecret(key, apiKey)
        } else {
            secureStore.removeSecret(key)
        }
    }

    /**
     * Remove a single pool API key for a provider.
     */
    fun removePoolApiKey(providerId: Uuid, entryId: Uuid) {
        secureStore.removeSecret("$PROVIDER_APIKEY_POOL_PREFIX${providerId}_$entryId")
    }

    /**
     * Remove all pool API keys for a provider.
     */
    fun removeAllPoolApiKeys(providerId: Uuid) {
        val prefix = "$PROVIDER_APIKEY_POOL_PREFIX${providerId}_"
        secureStore.getAllKeys()
            .filter { it.startsWith(prefix) }
            .forEach(secureStore::removeSecret)
    }

    /**
     * Remove all secrets for a provider (when provider is deleted).
     */
    fun removeProviderSecrets(providerId: Uuid) {
        secureStore.removeSecret("$PROVIDER_APIKEY_PREFIX$providerId")
        secureStore.removeSecret("$PROVIDER_PRIVATEKEY_PREFIX$providerId")
        removeAllPoolApiKeys(providerId)
    }

    // ========== TTS API Key Management ==========

    fun getTtsApiKey(providerId: Uuid, plaintextFallback: String): String {
        val key = "$TTS_PROVIDER_APIKEY_PREFIX$providerId"
        return secureStore.getSecret(key) ?: plaintextFallback
    }

    fun setTtsApiKey(providerId: Uuid, apiKey: String) {
        val key = "$TTS_PROVIDER_APIKEY_PREFIX$providerId"
        if (apiKey.isNotBlank()) {
            secureStore.putSecret(key, apiKey)
        } else {
            secureStore.removeSecret(key)
        }
    }

    fun removeTtsProviderSecrets(providerId: Uuid) {
        secureStore.removeSecret("$TTS_PROVIDER_APIKEY_PREFIX$providerId")
    }

    // ========== WebDAV Password Management ==========

    fun getWebDavPassword(plaintextFallback: String): String {
        return secureStore.getSecret(WEBDAV_PASSWORD_KEY) ?: plaintextFallback
    }

    fun setWebDavPassword(password: String) {
        if (password.isNotBlank()) {
            secureStore.putSecret(WEBDAV_PASSWORD_KEY, password)
        } else {
            secureStore.removeSecret(WEBDAV_PASSWORD_KEY)
        }
    }

    // ========== HuggingFace Token Management ==========

    fun getHuggingFaceToken(): String? {
        return secureStore.getSecret(HUGGINGFACE_TOKEN_KEY)
    }

    fun setHuggingFaceToken(token: String) {
        if (token.isNotBlank()) {
            secureStore.putSecret(HUGGINGFACE_TOKEN_KEY, token)
        } else {
            secureStore.removeSecret(HUGGINGFACE_TOKEN_KEY)
        }
    }

    // ========== MCP OAuth Management ==========

    fun getMcpOAuthSecret(serverId: Uuid, name: String): String? {
        return secureStore.getSecret("$MCP_OAUTH_PREFIX${serverId}_$name")
    }

    fun setMcpOAuthSecret(serverId: Uuid, name: String, value: String?) {
        val key = "$MCP_OAUTH_PREFIX${serverId}_$name"
        if (value.isNullOrBlank()) {
            secureStore.removeSecret(key)
        } else {
            secureStore.putSecret(key, value)
        }
    }

    fun removeMcpOAuthSecrets(serverId: Uuid) {
        secureStore.getAllKeys()
            .filter { it.startsWith("$MCP_OAUTH_PREFIX${serverId}_") }
            .forEach(secureStore::removeSecret)
    }

    // ========== Migration Logic ==========

    /**
     * Migrate secrets from plaintext Settings to SecureStore.
     * Returns updated Settings with credentials cleared (moved to SecureStore).
     *
     * This should be called once when settings are loaded to ensure migration.
     */
    fun migrateSecretsFromSettings(settings: Settings): Settings {
        var migrated = false

        // Migrate provider API keys
        val migratedProviders = settings.providers.map { provider ->
            migrateProviderSecrets(provider).also {
                if (it != provider) migrated = true
            }
        }

        // Migrate WebDAV password
        val migratedWebDav = if (settings.webDavConfig.password.isNotBlank()) {
            setWebDavPassword(settings.webDavConfig.password)
            migrated = true
            settings.webDavConfig.copy(password = "") // Clear plaintext
        } else {
            settings.webDavConfig
        }

        // Migrate TTS provider API keys
        val migratedTtsProviders = settings.ttsProviders.map { provider ->
            migrateTtsProviderSecrets(provider).also {
                if (it != provider) migrated = true
            }
        }

        return if (migrated) {
            settings.copy(
                providers = migratedProviders,
                webDavConfig = migratedWebDav,
                ttsProviders = migratedTtsProviders,
            )
        } else {
            settings
        }
    }

    /**
     * Handle explicit secret deletions.
     * When a user clears a secret field (changes from non-empty to empty),
     * we need to remove it from SecureStore so it doesn't get re-populated.
     *
     * This should be called BEFORE migrateSecretsFromSettings() in the update flow.
     */
    fun handleExplicitSecretDeletions(oldSettings: Settings, newSettings: Settings) {
        // Provider presets have stable IDs. If a deleted provider's secrets remain in
        // SecureStore, adding the same preset again silently restores those credentials.
        // Treat removal from Settings as deletion of every secret owned by that provider.
        val newProviderIds = newSettings.providers.asSequence().map { it.id }.toHashSet()
        oldSettings.providers
            .asSequence()
            .map { it.id }
            .filterNot(newProviderIds::contains)
            .forEach(::removeProviderSecrets)

        // Same for TTS providers: deleting a provider must wipe SecureStore keys
        // or re-adding the same preset silently restores the old API key.
        val newTtsProviderIds = newSettings.ttsProviders.asSequence().map { it.id }.toHashSet()
        oldSettings.ttsProviders
            .asSequence()
            .map { it.id }
            .filterNot(newTtsProviderIds::contains)
            .forEach(::removeTtsProviderSecrets)

        // Handle provider secrets (API keys and private keys)
        for (newProvider in newSettings.providers) {
            val oldProvider = oldSettings.providers.find { it.id == newProvider.id } ?: continue

            // Handle pool entry deletions
            val newEntryIds = newProvider.apiKeyPool.map { it.id }.toSet()
            for (oldEntry in oldProvider.apiKeyPool) {
                if (oldEntry.id !in newEntryIds) {
                    removePoolApiKey(newProvider.id, oldEntry.id)
                }
            }

            when {
                oldProvider is ProviderSetting.OpenAI && newProvider is ProviderSetting.OpenAI -> {
                    // Check if API key was explicitly cleared
                    if (oldProvider.apiKey.isNotBlank() && newProvider.apiKey.isBlank()) {
                        setApiKey(newProvider.id, "")
                    }
                }
                oldProvider is ProviderSetting.Google && newProvider is ProviderSetting.Google -> {
                    if (oldProvider.apiKey.isNotBlank() && newProvider.apiKey.isBlank()) {
                        setApiKey(newProvider.id, "")
                    }
                    if (oldProvider.privateKey.isNotBlank() && newProvider.privateKey.isBlank()) {
                        setPrivateKey(newProvider.id, "")
                    }
                }
                oldProvider is ProviderSetting.Claude && newProvider is ProviderSetting.Claude -> {
                    if (oldProvider.apiKey.isNotBlank() && newProvider.apiKey.isBlank()) {
                        setApiKey(newProvider.id, "")
                    }
                }
            }
        }

        // Handle TTS provider secrets
        for (newTtsProvider in newSettings.ttsProviders) {
            val oldTtsProvider = oldSettings.ttsProviders.find { it.id == newTtsProvider.id } ?: continue

            val oldKey = when (oldTtsProvider) {
                is TTSProviderSetting.OpenAI -> oldTtsProvider.apiKey
                is TTSProviderSetting.Gemini -> oldTtsProvider.apiKey
                is TTSProviderSetting.MiniMax -> oldTtsProvider.apiKey
                is TTSProviderSetting.Qwen -> oldTtsProvider.apiKey
                is TTSProviderSetting.Groq -> oldTtsProvider.apiKey
                is TTSProviderSetting.XAI -> oldTtsProvider.apiKey
                is TTSProviderSetting.MiMo -> oldTtsProvider.apiKey
                is TTSProviderSetting.ElevenLabs -> oldTtsProvider.apiKey
                is TTSProviderSetting.Step -> oldTtsProvider.apiKey
                is TTSProviderSetting.FishAudio -> oldTtsProvider.apiKey
                is TTSProviderSetting.Volcengine -> oldTtsProvider.apiKey
                is TTSProviderSetting.DeepSeek -> oldTtsProvider.apiKey
                else -> ""
            }
            val newKey = when (newTtsProvider) {
                is TTSProviderSetting.OpenAI -> newTtsProvider.apiKey
                is TTSProviderSetting.Gemini -> newTtsProvider.apiKey
                is TTSProviderSetting.MiniMax -> newTtsProvider.apiKey
                is TTSProviderSetting.Qwen -> newTtsProvider.apiKey
                is TTSProviderSetting.Groq -> newTtsProvider.apiKey
                is TTSProviderSetting.XAI -> newTtsProvider.apiKey
                is TTSProviderSetting.MiMo -> newTtsProvider.apiKey
                is TTSProviderSetting.ElevenLabs -> newTtsProvider.apiKey
                is TTSProviderSetting.Step -> newTtsProvider.apiKey
                is TTSProviderSetting.FishAudio -> newTtsProvider.apiKey
                is TTSProviderSetting.Volcengine -> newTtsProvider.apiKey
                is TTSProviderSetting.DeepSeek -> newTtsProvider.apiKey
                else -> ""
            }

            if (oldKey.isNotBlank() && newKey.isBlank()) {
                setTtsApiKey(newTtsProvider.id, "")
            }
        }

        // Handle WebDAV password
        if (oldSettings.webDavConfig.password.isNotBlank() &&
            newSettings.webDavConfig.password.isBlank()) {
            setWebDavPassword("")
        }
    }

    /**
     * Migrate a single provider's secrets to SecureStore.
     * Returns provider with credentials cleared if migration occurred.
     */
    private fun migrateProviderSecrets(provider: ProviderSetting): ProviderSetting {
        var updated = provider

        // Store any plaintext entry keys in SecureStore and clear them
        if (updated.apiKeyPool.isNotEmpty()) {
            var poolModified = false
            val cleanedPool = updated.apiKeyPool.map { entry ->
                if (entry.key.isNotBlank()) {
                    setPoolApiKey(updated.id, entry.id, entry.key)
                    poolModified = true
                    entry.copy(key = "")
                } else {
                    entry
                }
            }
            if (poolModified) {
                updated = updated.withApiKeyPool(cleanedPool)
            }
        }

        return when (updated) {
            is ProviderSetting.OpenAI -> {
                val legacyKey = getApiKey(updated.id, updated.apiKey)
                if (updated.apiKeyPool.isEmpty() && legacyKey.isNotBlank()) {
                    val entry = ApiKeyEntry(
                        name = "Primary",
                        enabled = true,
                        exportable = true,
                    )
                    setPoolApiKey(updated.id, entry.id, legacyKey)
                    setApiKey(updated.id, "")
                    updated.copy(apiKey = "", apiKeyPool = listOf(entry))
                } else if (updated.apiKey.isNotBlank()) {
                    setApiKey(updated.id, updated.apiKey)
                    updated.copy(apiKey = "")
                } else updated
            }

            is ProviderSetting.Google -> {
                var g = updated
                val legacyKey = getApiKey(g.id, g.apiKey)
                if (g.apiKeyPool.isEmpty() && legacyKey.isNotBlank()) {
                    val entry = ApiKeyEntry(
                        name = "Primary",
                        enabled = true,
                        exportable = true,
                    )
                    setPoolApiKey(g.id, entry.id, legacyKey)
                    setApiKey(g.id, "")
                    g = g.copy(apiKey = "", apiKeyPool = listOf(entry))
                } else if (g.apiKey.isNotBlank()) {
                    setApiKey(g.id, g.apiKey)
                    g = g.copy(apiKey = "")
                }
                if (g.privateKey.isNotBlank()) {
                    setPrivateKey(g.id, g.privateKey)
                    g = g.copy(privateKey = "")
                }
                g
            }

            is ProviderSetting.Claude -> {
                val legacyKey = getApiKey(updated.id, updated.apiKey)
                if (updated.apiKeyPool.isEmpty() && legacyKey.isNotBlank()) {
                    val entry = ApiKeyEntry(
                        name = "Primary",
                        enabled = true,
                        exportable = true,
                    )
                    setPoolApiKey(updated.id, entry.id, legacyKey)
                    setApiKey(updated.id, "")
                    updated.copy(apiKey = "", apiKeyPool = listOf(entry))
                } else if (updated.apiKey.isNotBlank()) {
                    setApiKey(updated.id, updated.apiKey)
                    updated.copy(apiKey = "")
                } else updated
            }

            // Account providers (OAuth) and on-device providers hold no plaintext API key here.
            else -> updated
        }
    }

    private fun migrateTtsProviderSecrets(provider: TTSProviderSetting): TTSProviderSetting {
        return when (provider) {
            is TTSProviderSetting.OpenAI -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.Gemini -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.MiniMax -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.Qwen -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.Groq -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.XAI -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.MiMo -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.ElevenLabs -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.Step -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.FishAudio -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.Volcengine -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            is TTSProviderSetting.DeepSeek -> {
                if (provider.apiKey.isNotBlank()) {
                    setTtsApiKey(provider.id, provider.apiKey)
                    provider.copy(apiKey = "")
                } else provider
            }

            // SystemTTS (and future providers without a plaintext key field)
            else -> provider
        }
    }

    // ========== Backup/Export Support ==========

    /**
     * Populate settings with decrypted secrets for export.
     * This creates a copy with all secrets in plaintext for backup portability.
     */
    fun populateSecretsForExport(
        settings: Settings,
        selectedKeyIds: Set<Uuid>? = null,
    ): Settings {
        val providersWithSecrets = settings.providers.map { provider ->
            populateProviderSecrets(provider, selectedKeyIds, forExport = (selectedKeyIds != null))
        }

        val webDavWithPassword = settings.webDavConfig.copy(
            password = getWebDavPassword(settings.webDavConfig.password)
        )

        val ttsProvidersWithSecrets = settings.ttsProviders.map { provider ->
            populateTtsProviderSecrets(provider)
        }

        return settings.copy(
            providers = providersWithSecrets,
            webDavConfig = webDavWithPassword,
            ttsProviders = ttsProvidersWithSecrets,
        )
    }

    /**
     * Populate a single provider with its secrets.
     * When [forExport] is true, only exportable/selected keys are decrypted into entry.key.
     * When [forExport] is false, all pool keys are decrypted into entry.key.
     * In both cases, [resolvedApiKeyPool] is fully populated with all enabled keys.
     */
    fun populateProviderSecrets(
        provider: ProviderSetting,
        selectedKeyIds: Set<Uuid>? = null,
        forExport: Boolean = false,
    ): ProviderSetting {
        // Resolve pool keys from SecureStore
        val resolvedPool = provider.apiKeyPool
            .filter { it.enabled }
            .mapIndexed { index, entry ->
                val secret = getPoolApiKey(provider.id, entry.id, entry.key)
                PooledKey(
                    id = entry.id,
                    name = entry.name,
                    value = secret,
                    priority = index,
                    providerId = provider.id,
                    providerName = provider.name,
                )
            }

        // Populate entry.key
        val poolWithSecrets = provider.apiKeyPool.map { entry ->
            val secret = getPoolApiKey(provider.id, entry.id, entry.key)
            val shouldExport = if (!forExport) {
                true
            } else if (selectedKeyIds != null) {
                entry.id in selectedKeyIds
            } else {
                entry.exportable
            }
            entry.copy(key = if (shouldExport) secret else "")
        }

        val updated = when (provider) {
            is ProviderSetting.OpenAI -> {
                provider.copy(
                    apiKey = getApiKey(provider.id, provider.apiKey),
                    apiKeyPool = poolWithSecrets,
                    models = provider.models.map { hydrateModelProviderOverwrite(it) },
                )
            }

            is ProviderSetting.Google -> {
                provider.copy(
                    apiKey = getApiKey(provider.id, provider.apiKey),
                    privateKey = getPrivateKey(provider.id, provider.privateKey),
                    apiKeyPool = poolWithSecrets,
                    models = provider.models.map { hydrateModelProviderOverwrite(it) },
                )
            }

            is ProviderSetting.Claude -> {
                provider.copy(
                    apiKey = getApiKey(provider.id, provider.apiKey),
                    apiKeyPool = poolWithSecrets,
                    models = provider.models.map { hydrateModelProviderOverwrite(it) },
                )
            }

            // Account providers (OAuth) and on-device providers: hydrate model overwrites only.
            else -> provider.copyProvider(
                models = provider.models.map { hydrateModelProviderOverwrite(it) },
            )
        }

        updated.resolvedApiKeyPool = resolvedPool
        return updated
    }

    /**
     * Hydrate nested [me.rerere.ai.provider.Model.providerOverwrite] secrets.
     * Overwrites are stored on models and were previously skipped by populate,
     * so chat with an overwrite sent empty credentials after key-pool migration.
     */
    private fun hydrateModelProviderOverwrite(model: Model): Model {
        val overwrite = model.providerOverwrite ?: return model
        return model.copy(providerOverwrite = populateProviderSecrets(overwrite))
    }

    private fun populateTtsProviderSecrets(provider: TTSProviderSetting): TTSProviderSetting {
        return when (provider) {
            is TTSProviderSetting.OpenAI -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.Gemini -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.MiniMax -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.Qwen -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.Groq -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.XAI -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.MiMo -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.ElevenLabs -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.Step -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.FishAudio -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.Volcengine -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            is TTSProviderSetting.DeepSeek -> {
                provider.copy(apiKey = getTtsApiKey(provider.id, provider.apiKey))
            }

            // SystemTTS (and future providers without a plaintext key field)
            else -> provider
        }
    }

    /**
     * Import secrets from backup settings and store them encrypted.
     * This should be called after restoring settings from a backup file.
     */
    fun importSecretsFromBackup(settings: Settings): Settings {
        // Same as migration - store secrets and clear plaintext
        return migrateSecretsFromSettings(settings)
    }
}
