package com.grexlabs.ai.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlin.uuid.Uuid
import me.rerere.ai.ui.UIMessagePart
import com.grexlabs.ai.data.datastore.NewChatContentStyle
import com.grexlabs.ai.data.datastore.NewChatHeaderStyle
import com.grexlabs.ai.utils.jsonPrimitiveOrNull

/**
 * Per-assistant UI settings. All nullable - null means "use global setting".
 */
@Serializable
data class AssistantUISettings(
    val showUserAvatar: Boolean? = null,
    val showAssistantAvatar: Boolean? = null,
    val showAssistantBubbles: Boolean? = null,
    val showTokenUsage: Boolean? = null,
    val autoCloseThinking: Boolean? = null,
    val showMessageJumper: Boolean? = null,
    val messageJumperOnLeft: Boolean? = null,
    val fontSizeRatio: Float? = null,
    val codeBlockAutoWrap: Boolean? = null,
    val codeBlockAutoCollapse: Boolean? = null,
    val showContextStacks: Boolean? = null,
    // New chat customization
    val newChatHeaderStyle: NewChatHeaderStyle? = null,
    val newChatContentStyle: NewChatContentStyle? = null,
    val newChatShowAvatar: Boolean? = null, // null = use global, true/false = override
)

internal const val DEFAULT_AUTO_SUMMARY_HISTORY_LIMIT = 10
internal fun Assistant.canManuallySummarizeConversation(messageCount: Int): Boolean {
    return messageCount > 2
}
internal fun Assistant.withAutoSummaryEnabled(enabled: Boolean): Assistant {
    return if (enabled) {
        copy(
            autoRegenerateSummary = true,
            maxHistoryMessages = maxHistoryMessages ?: DEFAULT_AUTO_SUMMARY_HISTORY_LIMIT
        )
    } else {
        copy(autoRegenerateSummary = false)
    }
}
@Serializable
data class AssistantMemory(
    val id: Int,
    val content: String = "",
    val type: Int = 0, // 0: CORE, 1: EPISODIC
    val hasEmbedding: Boolean = false,
    val embeddingModelId: String? = null, // UUID of the embedding model used (for model mismatch detection)
    val timestamp: Long = 0L, // Timestamp of the memory (e.g. creation time or episode start time)
    val significance: Int? = null // Significance score (1-10) for episodic memories, null for core memories
)
@Serializable
enum class SpontaneousMessageMode {
    BOTH,
    CONTINUE_ONLY,
    NEW_ONLY,
}
@Serializable
sealed class AssistantSearchMode {
    @Serializable
    @SerialName("off")
    data object Off : AssistantSearchMode()
    
    @Serializable
    @SerialName("builtin")
    data object BuiltIn : AssistantSearchMode()
    
    @Serializable
    @SerialName("provider")
    data class Provider(val index: Int) : AssistantSearchMode()
}
fun String.replacePersonaPlaceholders(
    assistant: Assistant?,
    userNickname: String,
): String {
    val charName = assistant?.name?.ifBlank { null } ?: "assistant"
    val userName = userNickname.ifBlank { "user" }
    return this
        .replace(oldValue = "{{char}}", newValue = charName, ignoreCase = true)
        .replace(oldValue = "{char}", newValue = charName, ignoreCase = true)
        .replace(oldValue = "{{user}}", newValue = userName, ignoreCase = true)
        .replace(oldValue = "{user}", newValue = userName, ignoreCase = true)
}

enum class ChatAttachmentKind {
    IMAGE,
    DOCUMENT,
    VIDEO,
    AUDIO,
}

enum class ChatAttachmentState {
    ACTIVE,
    ARCHIVED,
    DELETED,
}
object ChatAttachmentMetadataKeys {
    const val FILE_ID = "fileId"
    const val STATE = "chatAttachmentState"
    const val OCR_TEXT = "chatAttachmentOcrText"
    const val OCR_STATUS = "chatAttachmentOcrStatus"
    const val DISPLAY_NAME = "chatAttachmentDisplayName"
    const val MIME = "chatAttachmentMime"
}
fun UIMessagePart.chatAttachmentState(): ChatAttachmentState {
    val rawState = metadata
        ?.get(ChatAttachmentMetadataKeys.STATE)
        ?.jsonPrimitiveOrNull
        ?.contentOrNull
    return runCatching { rawState?.let { ChatAttachmentState.valueOf(it) } }.getOrNull()
        ?: ChatAttachmentState.ACTIVE
}
fun UIMessagePart.chatAttachmentDisplayName(): String? {
    return metadata?.get(ChatAttachmentMetadataKeys.DISPLAY_NAME)?.jsonPrimitiveOrNull?.contentOrNull
}
fun UIMessagePart.chatAttachmentMimeHint(): String? {
    return metadata?.get(ChatAttachmentMetadataKeys.MIME)?.jsonPrimitiveOrNull?.contentOrNull
}
fun compactChatAttachmentDisplayName(
    fileName: String,
    maxLength: Int = 22,
): String {
    if (fileName.length <= maxLength) {
        return fileName
    }

    val extension = fileName.substringAfterLast('.', "")
        .takeIf { it.isNotBlank() && it != fileName }
        ?.let { ".$it" }

    if (extension == null || extension.length >= maxLength - 6) {
        val leading = (maxLength - 3) / 2
        val trailing = (maxLength - 3 - leading).coerceAtLeast(2)
        return fileName.take(leading) + "..." + fileName.takeLast(trailing)
    }

    val baseName = fileName.removeSuffix(extension)
    val availableBase = (maxLength - extension.length - 3).coerceAtLeast(4)
    val leading = (availableBase * 0.65f).toInt().coerceAtLeast(2)
    val trailing = (availableBase - leading).coerceAtLeast(2)
    return baseName.take(leading) + "..." + baseName.takeLast(trailing) + extension
}

data class StorageCategoryUsage(
    val id: String,
    val label: String,
    val bytes: Long,
    val clearable: Boolean = false,
)

data class OtherUploadFile(
    val path: String,
    val uri: String,
    val displayName: String,
    val mime: String? = null,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val isImage: Boolean = false,
)

data class AppStorageSnapshot(
    val totalBytes: Long = 0L,
    val appBytes: Long = 0L,
    val dataBytes: Long = 0L,
    val cacheBytes: Long = 0L,
    val chatBytes: Long = 0L,
    val chatCount: Int = 0,
    val categories: List<StorageCategoryUsage> = emptyList(),
    val isScanning: Boolean = true,
)

/**
 * Activation type for lorebook entries.
 * Determines how an entry is triggered during chat.
 */
@Serializable
enum class LorebookActivationType {
    @SerialName("always")
    ALWAYS,      // Always inject this entry
    
    @SerialName("keywords")
    KEYWORDS,    // Inject when keywords are found in messages
    
    @SerialName("rag")
    RAG          // Inject based on semantic similarity (requires embedding)
}
/**
 * A single entry in a lorebook.
 * Each entry has its own activation rules and injection settings.
 */
@Serializable
data class LorebookEntry(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val prompt: String = "",
    val enabled: Boolean = true,
    val priority: Int = 0,
    val constantActive: Boolean = false,
    val role: me.rerere.ai.core.MessageRole = me.rerere.ai.core.MessageRole.USER,
    val injectionPosition: InjectionPosition = InjectionPosition.AFTER_SYSTEM,
    val depth: Int = 0,  // Only used when injectionPosition is AT_DEPTH
    
    // Activation settings
    val activationType: LorebookActivationType = LorebookActivationType.KEYWORDS,
    val keywords: List<String> = emptyList(),  // Keywords that trigger this entry
    val caseSensitive: Boolean = false,
    val useRegex: Boolean = false,
    val scanDepth: Int = 10,  // How many recent messages to scan for keywords/RAG
    
    // Multimedia attachments (images, files, etc.)
    val attachments: List<ModeAttachment> = emptyList(),
    
    // Legacy: For multimodal models - can inject images (deprecated, use attachments instead)
    val imageContent: String? = null,  // Base64 encoded image or file path
    
    // RAG settings (when activationType is RAG)
    val embedding: List<Float>? = null,  // The embedding vector
    val hasEmbedding: Boolean = false,
    val embeddingModelId: String? = null
)
fun LorebookEntry.collectAttachmentFileRefs(): List<String> {
    return attachments.map { attachment -> attachment.url }
}

/**
 * Type of multimedia attachment for modes.
 */
@Serializable
enum class ModeAttachmentType {
    @SerialName("image")
    IMAGE,
    @SerialName("video")
    VIDEO,
    @SerialName("audio")
    AUDIO,
    @SerialName("document")
    DOCUMENT
}

/**
 * A multimedia attachment that can be added to a mode.
 */
@Serializable
data class ModeAttachment(
    val url: String,  // Local file URI
    val type: ModeAttachmentType,
    val fileName: String = "",  // For documents
    val mime: String = ""  // For documents
)

/**
 * Configuration for Android text selection integration.
 * Stores user preferences for the "Ask LastChat" popup.
 */
@Serializable
data class TextSelectionConfig(
    val assistantId: Uuid? = null, // null = use default assistant
    val actions: List<TextSelectionAction> = DEFAULT_TEXT_SELECTION_ACTIONS,
    val translateLanguage: String = "English"
)

/**
 * A configurable quick action button for text selection popup.
 */
@Serializable
data class TextSelectionAction(
    val id: String = Uuid.random().toString(),
    val name: String,
    val icon: String, // Material icon name (e.g., "Translate", "Lightbulb")
    val prompt: String,
    val modelId: Uuid? = null,
    val enabled: Boolean = true,
    val isCustomPrompt: Boolean = false // Special flag for "Ask anything" which shows input field
)

val DEFAULT_TEXT_SELECTION_ACTIONS = listOf(
    TextSelectionAction(
        id = "translate",
        name = "Translate",
        icon = "Translate",
        prompt = """
            You are a translator. Translate the user's text to {{language}}.
            Only output the translation, nothing else. Do not include any explanations or notes.
        """.trimIndent()
    ),
    TextSelectionAction(
        id = "explain",
        name = "Explain",
        icon = "Lightbulb",
        prompt = """
            You are a helpful assistant. Explain the following text in simple, easy-to-understand terms.
            Be concise but thorough. Use examples if helpful.
        """.trimIndent()
    ),
    TextSelectionAction(
        id = "summarize",
        name = "Summarize",
        icon = "Summarize",
        prompt = """
            You are a summarization assistant. Provide a clear, concise summary of the following text.
            Capture the key points and main ideas. Be brief but complete.
        """.trimIndent()
    ),
    TextSelectionAction(
        id = "custom",
        name = "Ask anything…",
        icon = "AutoAwesome",
        prompt = """
            You are a helpful assistant. Answer the user's question about the provided text.
            User's question: {{custom_prompt}}
        """.trimIndent(),
        isCustomPrompt = true
    )
)

/**
 * A Claude Skill following the Agent Skills standard.
 * Skills are structured prompts with YAML frontmatter metadata and markdown instructions.
 * They can be imported/exported as SKILL.md files or app-native JSON.
 */
@Serializable
data class Skill(
    val id: Uuid = Uuid.random(),
    val name: String = "",               // Required: unique identifier (max 64 chars, lowercase/numbers/hyphens)
    val description: String = "",        // Required: concise explanation (max 1024 chars)
    val icon: String? = null,            // Material icon name, e.g. "code"
    val instructions: String = "",       // Markdown body of SKILL.md
    val attachments: List<ModeAttachment> = emptyList(), // Optional multimedia context attachments
    val enabled: Boolean = true,
    @SerialName("always_enabled")
    val alwaysEnabled: Boolean = false,              // When true, skill is enabled by default for available assistants
    @SerialName("available_for_all_assistants")
    val availableForAllAssistants: Boolean = true,
    val availableAssistantIds: Set<Uuid> = emptySet(),
    @SerialName("autonomous_for_all_assistants")
    val autonomousForAllAssistants: Boolean = false,
    @SerialName("autonomous_assistant_ids")
    val autonomousAssistantIds: Set<Uuid> = emptySet(),
    val injectionPosition: InjectionPosition = InjectionPosition.AFTER_SYSTEM,
    val depth: Int = 0,                  // Only used when injectionPosition is AT_DEPTH
    // Optional Claude Skills spec fields
    @SerialName("disable_model_invocation")
    val disableModelInvocation: Boolean = false,  // Legacy field retained for backward compatibility
    @SerialName("user_invocable")
    val userInvocable: Boolean = true,            // Legacy field retained for backward compatibility
    @SerialName("argument_hint")
    val argumentHint: String? = null,             // Slash command hint e.g. "/skill-name"
    // Agent Skills frontmatter. These are retained when importing a package so a
    // LastChat export remains portable instead of flattening the skill to a prompt.
    val license: String? = null,
    val compatibility: String? = null,
    val metadata: Map<String, String> = emptyMap(),
    @SerialName("allowed_tools")
    val allowedTools: String? = null,
    /** Directory name below app-private `files/skills`. Never a user supplied path. */
    @SerialName("package_root")
    val packageRoot: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun isAvailableForAssistant(assistantId: Uuid): Boolean {
        return availableForAllAssistants || availableAssistantIds.contains(assistantId)
    }

    fun canAssistantAutonomouslyToggle(assistantId: Uuid): Boolean {
        return isAvailableForAssistant(assistantId)
    }

    /** The package path exposed by the workspace bind mount; never uses a raw name. */
    fun workspaceDirectory(): String = "/skills/${safePackageRoot()}"

    fun safePackageRoot(): String = packageRoot
        ?.takeIf { it.matches(Regex("skill-[0-9a-f-]+")) }
        ?: "skill-$id"
}

val SKILL_SELECTION_OVERRIDE_ID: Uuid = Uuid.parse("00000000-0000-0000-0000-000000000001")

fun Set<Uuid>.hasManualSkillSelectionOverride(): Boolean {
    return contains(SKILL_SELECTION_OVERRIDE_ID)
}

fun Set<Uuid>.withoutSkillSelectionOverride(): Set<Uuid> {
    return this - SKILL_SELECTION_OVERRIDE_ID
}


@kotlinx.serialization.Serializable
data class ChatStorageSettings(
    val saveMediaToApp: Boolean = false,
    val saveMediaToDownloads: Boolean = true,
    val keepExternalCopies: Boolean = true,
    val imageMaxLongEdgePx: Int = 2048,
    val autoDeleteChatImagesAfterDays: Int? = null,
)

@kotlinx.serialization.Serializable
data class AssistantOverlayConfig(
    val assistantId: kotlin.uuid.Uuid? = null,
    val enabled: Boolean = false,
    val modelId: kotlin.uuid.Uuid? = null,
    val autoStartStt: Boolean = false,
    val autoSendOnSttFinish: Boolean = false,
    val autoReadReply: Boolean = false,
    val attachScreenshot: Boolean = false,
    val waveOriginX: Float = 0.5f,
    val waveOriginY: Float = 0.5f,
)

enum class ContextPriority {
    CHAT_HISTORY,
    BALANCED,
    MEMORIES
}

enum class ChatAttachmentOcrStatus {
    NONE,
    PENDING,
    SUCCESS,
    FAILED,
    UNAVAILABLE,
}

fun UIMessagePart.chatAttachmentOcrStatus(): ChatAttachmentOcrStatus {
    val rawStatus = metadata
        ?.get(ChatAttachmentMetadataKeys.OCR_STATUS)
        ?.jsonPrimitiveOrNull
        ?.contentOrNull
    return runCatching { rawStatus?.let { ChatAttachmentOcrStatus.valueOf(it) } }.getOrNull()
        ?: ChatAttachmentOcrStatus.NONE
}

fun buildChatAttachmentMetadata(
    existing: JsonObject?,
    fileId: String,
    state: ChatAttachmentState,
    ocrText: String?,
    ocrStatus: ChatAttachmentOcrStatus,
    displayName: String?,
    mime: String?,
): JsonObject {
    return buildJsonObject {
        existing?.forEach { (key, value) ->
            if (
                key != ChatAttachmentMetadataKeys.FILE_ID &&
                key != ChatAttachmentMetadataKeys.STATE &&
                key != ChatAttachmentMetadataKeys.OCR_TEXT &&
                key != ChatAttachmentMetadataKeys.OCR_STATUS &&
                key != ChatAttachmentMetadataKeys.DISPLAY_NAME &&
                key != ChatAttachmentMetadataKeys.MIME
            ) {
                put(key, value)
            }
        }
        put(ChatAttachmentMetadataKeys.FILE_ID, fileId)
        put(ChatAttachmentMetadataKeys.STATE, state.name)
        put(ChatAttachmentMetadataKeys.OCR_STATUS, ocrStatus.name)
        displayName?.takeIf { it.isNotBlank() }?.let {
            put(ChatAttachmentMetadataKeys.DISPLAY_NAME, it)
        }
        mime?.takeIf { it.isNotBlank() }?.let {
            put(ChatAttachmentMetadataKeys.MIME, it)
        }
        ocrText?.takeIf { it.isNotBlank() }?.let {
            put(ChatAttachmentMetadataKeys.OCR_TEXT, it)
        }
    }
}

fun UIMessagePart.chatAttachmentKind(): ChatAttachmentKind? {
    return when (this) {
        is UIMessagePart.Image -> ChatAttachmentKind.IMAGE
        is UIMessagePart.Document -> ChatAttachmentKind.DOCUMENT
        is UIMessagePart.Video -> ChatAttachmentKind.VIDEO
        is UIMessagePart.Audio -> ChatAttachmentKind.AUDIO
        else -> null
    }
}

fun UIMessagePart.chatAttachmentUrl(): String? {
    return when (this) {
        is UIMessagePart.Image -> url
        is UIMessagePart.Document -> url
        is UIMessagePart.Video -> url
        is UIMessagePart.Audio -> url
        else -> null
    }?.takeIf { it.isNotBlank() }
}

fun UIMessagePart.chatAttachmentId(): String? {
    return metadata?.get(ChatAttachmentMetadataKeys.FILE_ID)?.jsonPrimitiveOrNull?.contentOrNull
}

fun UIMessagePart.chatAttachmentOcrText(): String? {
    return metadata?.get(ChatAttachmentMetadataKeys.OCR_TEXT)?.jsonPrimitiveOrNull?.contentOrNull
}



fun UIMessagePart.withChatAttachmentMetadata(
    fileId: String,
    state: ChatAttachmentState = chatAttachmentState(),
    ocrText: String? = chatAttachmentOcrText(),
    ocrStatus: ChatAttachmentOcrStatus = chatAttachmentOcrStatus(),
    displayName: String? = chatAttachmentDisplayName(),
    mime: String? = chatAttachmentMimeHint(),
): UIMessagePart {
    val mergedMetadata = buildChatAttachmentMetadata(
        existing = metadata,
        fileId = fileId,
        state = state,
        ocrText = ocrText,
        ocrStatus = ocrStatus,
        displayName = displayName,
        mime = mime,
    )
    return when (this) {
        is UIMessagePart.Image -> copy(metadata = mergedMetadata)
        is UIMessagePart.Document -> copy(metadata = mergedMetadata)
        is UIMessagePart.Video -> copy(metadata = mergedMetadata)
        is UIMessagePart.Audio -> copy(metadata = mergedMetadata)
        else -> this
    }
}

