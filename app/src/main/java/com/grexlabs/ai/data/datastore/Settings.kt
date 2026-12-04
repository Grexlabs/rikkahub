package com.grexlabs.ai.data.datastore
import com.grexlabs.ai.data.model.AssistantOverlayConfig
import com.grexlabs.ai.data.model.TextSelectionConfig
import com.grexlabs.ai.data.model.ChatStorageSettings
import com.grexlabs.ai.data.model.Skill

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import me.rerere.ai.core.ReasoningLevel
import me.rerere.ai.provider.ProviderSetting
import me.rerere.asr.ASRProviderSetting
import me.rerere.mediagen.provider.MediaGenerationProviderSetting
import com.grexlabs.ai.data.ai.mcp.McpServerConfig
import com.grexlabs.ai.data.ai.prompts.DEFAULT_LEARNING_MODE_PROMPT
import com.grexlabs.ai.data.ai.prompts.DEFAULT_OCR_PROMPT
import com.grexlabs.ai.data.ai.prompts.DEFAULT_SUGGESTION_PROMPT
import com.grexlabs.ai.data.ai.prompts.DEFAULT_TITLE_PROMPT
import com.grexlabs.ai.data.ai.prompts.DEFAULT_TRANSLATION_PROMPT
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.Avatar
import com.grexlabs.ai.data.model.Lorebook
import com.grexlabs.ai.data.model.PromptInjection
import com.grexlabs.ai.data.model.QuickMessage
import com.grexlabs.ai.data.model.Tag
import com.grexlabs.ai.data.sync.s3.S3Config
import com.grexlabs.ai.ui.theme.CustomTheme
import com.grexlabs.ai.ui.theme.PresetThemes
import me.rerere.search.SearchCommonOptions
import me.rerere.search.SearchServiceOptions
import me.rerere.tts.provider.TTSProviderSetting
import kotlin.uuid.Uuid

@Serializable
data class Settings(
    @Transient
    val init: Boolean = false,
    val setupCompleted: Boolean = false,
    val dynamicColor: Boolean = false,
    val themeId: String = PresetThemes[0].id,
    val customThemes: List<CustomTheme> = emptyList(),
    val developerMode: Boolean = false,
    val enableRagLogging: Boolean = false,
    val enableWebSearch: Boolean = false,
    val displaySetting: DisplaySetting = DisplaySetting(),
    val networkSetting: NetworkSetting = NetworkSetting(),
    val favoriteModels: List<Uuid> = emptyList(),
    val chatModelId: Uuid = KILO_AUTO_FREE_MODEL_ID,
    val fastModelId: Uuid = KILO_AUTO_FREE_MODEL_ID,
    val titleModelId: Uuid = Uuid.random(),
    val summarizerModelId: Uuid? = null,
    val subagentModelId: Uuid? = null,
    val embeddingModelId: Uuid = Uuid.random(),
    val learningModePrompt: String = DEFAULT_LEARNING_MODE_PROMPT,
    val fastModelReasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
    // 记忆整理用的模型，没设置时用快速模型
    val memoryModelId: Uuid? = null,
    val memoryModelReasoningLevel: ReasoningLevel = ReasoningLevel.AUTO,
    val imageGenerationModelId: Uuid = Uuid.random(),
    val enableAutoTitle: Boolean = true,
    val titlePrompt: String = DEFAULT_TITLE_PROMPT,
    val translateModeId: Uuid = Uuid.random(),
    val translatePrompt: String = DEFAULT_TRANSLATION_PROMPT,
    val translateThinkingBudget: Int = 0,
    val titleThinkingBudget: Int = 0,
    val summarizerThinkingBudget: Int = 0,
    val subagentThinkingBudget: Int = 0,
    val ocrThinkingBudget: Int = 0,
    // 翻译页的目标语言，存 BCP 47 语言标签
    val translateTargetLanguage: String = "zh-CN",
    val enableSuggestion: Boolean = true,
    val suggestionPrompt: String = DEFAULT_SUGGESTION_PROMPT,
    // 回复结束后上下文占用达到聊天模型上下文窗口的 autoCompressThreshold 时自动压缩历史
    val enableAutoCompress: Boolean = true,
    val autoCompressThreshold: Float = 0.8f,
    val ocrModelId: Uuid = KILO_OCR_MODEL_ID,
    val ocrPrompt: String = DEFAULT_OCR_PROMPT,
    val assistantId: Uuid = DEFAULT_ASSISTANT_ID,
    val providers: List<ProviderSetting> = DEFAULT_PROVIDERS,
    val assistants: List<Assistant> = DEFAULT_ASSISTANTS,
    val assistantTags: List<Tag> = emptyList(),
    val providerTags: List<Tag> = emptyList(),
    val searchServices: List<SearchServiceOptions> = listOf(SearchServiceOptions.DEFAULT),
    val searchCommonOptions: SearchCommonOptions = SearchCommonOptions(),
    val searchServiceSelected: Int = 0,
    val mcpServers: List<McpServerConfig> = emptyList(),
    val webDavConfig: WebDavConfig = WebDavConfig(),
    val s3Config: S3Config = S3Config(),
    // RemoteFileStore 上传临时素材用的桶，和备份的 s3Config 互不影响；items 字段在这里不使用
    val uploadS3Config: S3Config = S3Config(),
    val mediaGenerationProviders: List<MediaGenerationProviderSetting> = emptyList(),
    val ttsProviders: List<TTSProviderSetting> = DEFAULT_TTS_PROVIDERS,
    val selectedTTSProviderId: Uuid = DEFAULT_SYSTEM_TTS_ID,
    val selectedTTSVoiceId: Uuid = DEFAULT_SYSTEM_TTS_VOICE_ID,
    val ttsAutoplayMode: TtsAutoplayMode = TtsAutoplayMode.OFF,
    val defaultTTSPlaybackSpeed: Float = 1.0f,
    val asrProviders: List<ASRProviderSetting> = emptyList(),
    val selectedASRProviderId: Uuid? = null,
    val sttModelId: Uuid? = null,
    val sttPrompt: String = "",
    val sttThinkingBudget: Int = 0,
    val modeInjections: List<PromptInjection.ModeInjection> = DEFAULT_MODE_INJECTIONS,
    val lorebooks: List<Lorebook> = emptyList(),
    val quickMessages: List<QuickMessage> = emptyList(),
    val skills: List<Skill> = emptyList(),
    val chatStorage: ChatStorageSettings = ChatStorageSettings(),
    val textSelectionConfig: TextSelectionConfig = TextSelectionConfig(),
    val assistantOverlayConfig: AssistantOverlayConfig = AssistantOverlayConfig(),
    val webServerEnabled: Boolean = false,
    val webServerPort: Int = 8080,
    val webServerJwtEnabled: Boolean = false,
    val webServerAccessPassword: String = "",
    val webServerLocalhostOnly: Boolean = false,
    val webServerBackgroundSetupShown: Boolean = false,
    val backupReminderConfig: BackupReminderConfig = BackupReminderConfig(),
    val sponsorAlertDismissedAt: Int = 0,
) {
    companion object {
        // 构造一个用于初始化的settings, 但它不能用于保存，防止使用初始值存储
        fun dummy() = Settings(init = true)
    }
}

@Serializable
data class NetworkSetting(
    val userAgent: String = "",
    val proxyUrl: String = "",
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    val enableAutoRetry: Boolean = true,
)

@Serializable
enum class ChatFontFamily {
    @SerialName("default")
    DEFAULT,

    @SerialName("serif")
    SERIF,

    @SerialName("monospace")
    MONOSPACE,

    @SerialName("custom")
    CUSTOM,
}

@Serializable
enum class BackgroundEffectType {
    @SerialName("blur")
    BLUR,

    @SerialName("glass")
    GLASS,
}

@Serializable
enum class ConversationSortOrder {
    @SerialName("update_time")
    UPDATE_TIME,

    @SerialName("create_time")
    CREATE_TIME,
}

@Serializable
data class DisplaySetting(
    val userAvatar: Avatar = Avatar.Dummy,
    val userNickname: String = "",
    val showUserAvatar: Boolean = true,
    val showAssistantBubble: Boolean = false,
    val showAssistantBubbles: Boolean = true,
    val splitAssistantBubbleByParagraph: Boolean = false,
    val bubbleOpacity: Float = 1.0f,
    val showModelIcon: Boolean = true,
    val showModelName: Boolean = true,
    val showDateTimeInMessage: Boolean = false,
    val showTokenUsage: Boolean = true,
    val showThinkingContent: Boolean = true,
    val autoCloseThinking: Boolean = true,
    val updateCheckDisabledUntilEpochMillis: Long = 0L,
    val showMessageJumper: Boolean = true,
    val messageJumperOnLeft: Boolean = false,
    val fontSizeRatio: Float = 1.0f,
    val fontSettings: FontSettings = FontSettings(),
    val enableUIHaptics: Boolean = true,
    val reasoningPreviewEnabled: Boolean = false,
    val checkForUpdates: Boolean = true,
    val showContextTokenSummary: Boolean = true,
    val showContextStacks: Boolean = false,
    val newChatHeaderStyle: NewChatHeaderStyle = NewChatHeaderStyle.GREETING,
    val newChatContentStyle: NewChatContentStyle = NewChatContentStyle.ACTIONS,
    val newChatShowAvatar: Boolean = true,
    val chatToolbarAtBottom: Boolean = false,
    val chatFullScreen: Boolean = true,
    val sttReplaceModelIcon: Boolean = false,
    val providerViewMode: ProviderViewMode = ProviderViewMode.LIST,
    val rpStyleRules: List<RpStyleRule> = emptyList(),
    val ttsTextFilterRules: List<TtsTextFilterRule> = emptyList(),
    val enableMessageGenerationHapticEffect: Boolean = false,
    val skipCropImage: Boolean = true,
    val enableNotificationOnMessageGeneration: Boolean = false,
    val enableLiveUpdateNotification: Boolean = false,
    val enableFloatingChatWindow: Boolean = false,
    val codeBlockAutoWrap: Boolean = false,
    val codeBlockAutoCollapse: Boolean = false,
    val showLineNumbers: Boolean = false,
    val ttsOnlyReadQuoted: Boolean = false,
    val ttsOnlyReadOutsideBrackets: Boolean = false,
    val autoPlayTTSAfterGeneration: Boolean = false,
    val voiceModeListenWhileReplying: Boolean = true,
    val pasteLongTextAsFile: Boolean = false,
    val pasteLongTextThreshold: Int = 1000,
    val sendOnEnter: Boolean = false,
    val enableAutoScroll: Boolean = true,
    val enableLatexRendering: Boolean = true,
    val enableQuoteHighlight: Boolean = false,
    val enableBlurEffect: Boolean = false,
    val backgroundEffectType: BackgroundEffectType = BackgroundEffectType.BLUR,
    val chatFontFamily: ChatFontFamily = ChatFontFamily.DEFAULT,
    val chatCustomFontPath: String = "",
    val chatCustomFontName: String = "",
    val enableVolumeKeyScroll: Boolean = false,
    val volumeKeyScrollRatio: Float = 1.0f,
    val conversationSortOrder: ConversationSortOrder = ConversationSortOrder.UPDATE_TIME,
)

@Serializable
data class WebDavConfig(
    val url: String = "",
    val username: String = "",
    val password: String = "",
    val path: String = "rikkahub_backups",
    val items: List<BackupItem> = listOf(
        BackupItem.DATABASE,
        BackupItem.FILES
    ),
) {
    @Serializable
    enum class BackupItem {
        DATABASE,
        FILES,
    }
}

@Serializable
data class BackupReminderConfig(
    val enabled: Boolean = false,
    val intervalDays: Int = 7,
    val lastBackupTime: Long = 0L,
)
