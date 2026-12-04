package com.grexlabs.ai.data.ai

import android.content.Context
import android.util.Log
import com.grexlabs.ai.R
import com.grexlabs.ai.data.ai.prompts.DEFAULT_LEARNING_MODE_PROMPT
import com.grexlabs.ai.data.ai.tools.parseJsonElementWithRecovery
import com.grexlabs.ai.data.ai.tools.recoverInlineAskUserToolCall
import com.grexlabs.ai.data.ai.transformers.InputMessageTransformer
import com.grexlabs.ai.data.ai.transformers.MessageTransformer
import com.grexlabs.ai.data.ai.transformers.OutputMessageTransformer
import com.grexlabs.ai.data.ai.transformers.onGenerationFinish
import com.grexlabs.ai.data.ai.transformers.transformInput
import com.grexlabs.ai.data.ai.transformers.transforms
import com.grexlabs.ai.data.ai.transformers.visualTransforms
import com.grexlabs.ai.data.datastore.SecretKeyManager
import com.grexlabs.ai.data.datastore.Settings
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.datastore.findModelById
import com.grexlabs.ai.data.datastore.findProvider
import com.grexlabs.ai.data.db.entity.MemoryType
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.AssistantMemory
import com.grexlabs.ai.data.model.AssistantSearchMode
import com.grexlabs.ai.data.model.ContextPriority
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.model.InjectionPosition
import com.grexlabs.ai.data.model.Lorebook
import com.grexlabs.ai.data.model.LorebookActivationType
import com.grexlabs.ai.data.model.LorebookEntry
import com.grexlabs.ai.data.model.ModeAttachmentType
import com.grexlabs.ai.data.model.hasManualSkillSelectionOverride
import com.grexlabs.ai.data.model.withoutSkillSelectionOverride
import com.grexlabs.ai.data.repository.ChatAttachmentRepository
import com.grexlabs.ai.data.repository.ConversationRepository
import com.grexlabs.ai.data.repository.MemoryRepository
import com.grexlabs.ai.utils.SkillExportImport
import com.grexlabs.ai.utils.applyPlaceholders
import java.io.File
import java.time.Instant
import java.time.LocalDate as JvmLocalDate
import java.time.LocalDateTime as JvmLocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.time.ExperimentalTime
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toInstant
import kotlinx.datetime.toKotlinLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.context.ContextTokenEstimator
import me.rerere.ai.context.ContextUsageBreakdown
import me.rerere.ai.context.adaptiveImageLimit
import me.rerere.ai.context.compactToTokenBudget
import me.rerere.ai.context.effectiveHistoryForContext
import me.rerere.ai.context.limitImagesForModel
import me.rerere.ai.context.smartFitContext
import me.rerere.ai.context.smartInputBudget
import me.rerere.ai.context.smartOutputTokenBudget
import me.rerere.ai.context.smartPrepareHistory
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.Tool
import me.rerere.ai.core.ToolApprovalMode
import me.rerere.ai.core.merge
import me.rerere.ai.provider.BuiltInTools
import me.rerere.ai.provider.CustomBody
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.Provider
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.TextGenerationParams
import me.rerere.ai.provider.contextCapacityTokens
import me.rerere.ai.registry.ModelRegistry
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.ui.StreamChunkHandler
import me.rerere.ai.ui.handleTextGenerationResult
import me.rerere.ai.ui.isEmptyUIMessage
import me.rerere.ai.ui.limitContext
import me.rerere.ai.ui.stripEphemeralToolImagePayloads
import me.rerere.ai.ui.toTurnGroups
import me.rerere.ai.ui.truncate
import me.rerere.ai.util.MemorySearchTimeRange

// ---- AILogging.kt ----
sealed class AILogging {
    data class Generation(
        val params: TextGenerationParams,
        val messages: List<UIMessage>,
        val providerSetting: ProviderSetting,
        val stream: Boolean,
    ) : AILogging()
}

private const val MAX_LOGS = 10

class AILoggingManager {
    private val logs = MutableStateFlow<List<AILogging>>(emptyList())

    fun getLogs(): StateFlow<List<AILogging>> = logs

    fun addLog(log: AILogging) {
        logs.value = logs.value + log
        if (logs.value.size > MAX_LOGS) {
            logs.value = logs.value.drop(1)
        }
    }

    fun clearLogs() {
        logs.value = emptyList()
    }
}

// ---- TimeAwarenessPrompt.kt ----
internal data class TimeAwarenessRuntimeInfo(
    val now: LocalDateTime,
    val timeZone: TimeZone,
    val timeZoneId: String,
    val timeZoneShortName: String,
)

internal fun buildTimeAwarenessBlock(
    enabled: Boolean,
    fullMessages: List<UIMessage>,
    retainedMessages: List<UIMessage>,
    runtimeInfo: TimeAwarenessRuntimeInfo = AndroidTimeAwarenessRuntimeInfo.now(),
): String? {
    return buildTimeAwarenessPromptBlock(
        enabled = enabled,
        fullMessageTimes = fullMessages
            .filter(UIMessage::isConversationalMessage)
            .map { it.createdAt },
        retainedMessageTimes = retainedMessages
            .filter(UIMessage::isConversationalMessage)
            .map { it.createdAt },
        now = runtimeInfo.now,
        timeZone = runtimeInfo.timeZone,
        timeZoneId = runtimeInfo.timeZoneId,
        timeZoneShortName = runtimeInfo.timeZoneShortName,
    )
}

private fun UIMessage.isConversationalMessage(): Boolean {
    return !parts.isEmptyUIMessage()
}

// ---- AndroidTimeAwarenessRuntimeInfo.kt ----
internal object AndroidTimeAwarenessRuntimeInfo {
    fun now(): TimeAwarenessRuntimeInfo {
        return from(ZonedDateTime.now())
    }

    fun from(now: ZonedDateTime): TimeAwarenessRuntimeInfo {
        val zoneId = now.zone
        return TimeAwarenessRuntimeInfo(
            now = now.toLocalDateTime().toKotlinLocalDateTime(),
            timeZone = TimeZone.of(zoneId.id),
            timeZoneId = zoneId.id,
            timeZoneShortName = zoneId.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
        )
    }
}

// ---- shared TimeAwarenessPrompt.kt ----
private const val SIGNIFICANT_GAP_MINUTES = 30L
private const val DATE_BASED_GAP_HOURS = 20L
private const val LONG_SPAN_HOURS = 6L
private const val MAX_TIMELINE_NOTES = 3

private val weekdayNames = listOf(
    "Monday",
    "Tuesday",
    "Wednesday",
    "Thursday",
    "Friday",
    "Saturday",
    "Sunday"
)

private val monthNames = listOf(
    "January",
    "February",
    "March",
    "April",
    "May",
    "June",
    "July",
    "August",
    "September",
    "October",
    "November",
    "December"
)

private enum class GapUnit {
    MINUTE,
    HOUR,
    DAY,
    WEEK,
    MONTH,
    YEAR,
}

private data class HumanizedGap(
    val label: String,
    val sentence: String,
    val unit: GapUnit,
)

fun buildTimeAwarenessPromptBlock(
    enabled: Boolean,
    fullMessageTimes: List<LocalDateTime>,
    retainedMessageTimes: List<LocalDateTime>,
    now: LocalDateTime,
    timeZone: TimeZone,
    timeZoneId: String = timeZone.id,
    timeZoneShortName: String = timeZone.id,
): String? {
    if (!enabled) return null

    val currentMessageTime = fullMessageTimes.lastOrNull()
    val previousMessageTime = fullMessageTimes.dropLast(1).lastOrNull()
    val lines = mutableListOf<String>()
    lines += "[Time Awareness]"
    lines += "Local timestamp: ${formatPromptTimestamp(now, timeZoneShortName)}"
    lines += "Weekday: ${weekdayNames[now.date.dayOfWeek.ordinal]}"
    lines += "Month: ${monthNames[now.month.ordinal]}"
    lines += "Year: ${now.year}"
    lines += "Timezone: $timeZoneId ($timeZoneShortName)"

    if (currentMessageTime == null || previousMessageTime == null) {
        lines += "Conversation state: This appears to be the first visible message in this conversation."
    } else {
        val previousGap = humanizeGap(previousMessageTime, currentMessageTime, timeZone)
        if (safePositiveDurationMinutes(previousMessageTime, currentMessageTime, timeZone) != null) {
            if (previousGap != null) {
                lines += "${previousGap.sentence} since the last message."
            }
            if (previousMessageTime.date != currentMessageTime.date && previousGap?.unit !in setOf(
                    GapUnit.DAY,
                    GapUnit.WEEK,
                    GapUnit.MONTH,
                    GapUnit.YEAR
                )
            ) {
                lines += "Local day changed since the previous message."
            }
            if (previousMessageTime.month != currentMessageTime.month && previousGap?.unit !in setOf(
                    GapUnit.MONTH,
                    GapUnit.YEAR
                )
            ) {
                lines += "Local month changed since the previous message."
            }
            if (previousMessageTime.year != currentMessageTime.year && previousGap?.unit != GapUnit.YEAR) {
                lines += "Local year changed since the previous message."
            }
        }
    }

    if (retainedMessageTimes.size >= 2) {
        val retainedSpanGap = humanizeGap(retainedMessageTimes.first(), now, timeZone)
        safePositiveDurationMinutes(retainedMessageTimes.first(), now, timeZone)?.let { spanMinutes ->
            if ((spanMinutes >= LONG_SPAN_HOURS * 60 || retainedMessageTimes.first().date != now.date) && retainedSpanGap != null) {
                lines += "Retained context span: ${retainedSpanGap.label}."
            }
        }

        val timelineNotes = buildTimelineNotes(retainedMessageTimes, timeZone, timeZoneShortName)
        if (timelineNotes.isNotEmpty()) {
            lines += "Recent retained timeline notes:"
            lines += timelineNotes
        }
    }

    return lines.joinToString("\n")
}

private fun buildTimelineNotes(
    retainedTimes: List<LocalDateTime>,
    timeZone: TimeZone,
    timeZoneShortName: String,
): List<String> {
    if (retainedTimes.size < 3) return emptyList()

    val notes = mutableListOf<String>()
    for (index in 1 until retainedTimes.lastIndex) {
        val previous = retainedTimes[index - 1]
        val current = retainedTimes[index]
        if (safePositiveDurationMinutes(previous, current, timeZone) == null) continue
        val humanizedGap = humanizeGap(previous, current, timeZone)

        val markers = mutableListOf<String>()
        if (humanizedGap != null) {
            markers += humanizedGap.sentence.replaceFirstChar { it.lowercase() }
        }
        if (previous.date != current.date && humanizedGap?.unit !in setOf(
                GapUnit.DAY,
                GapUnit.WEEK,
                GapUnit.MONTH,
                GapUnit.YEAR
            )
        ) {
            markers += "day changed"
        }
        if (previous.month != current.month && humanizedGap?.unit !in setOf(
                GapUnit.MONTH,
                GapUnit.YEAR
            )
        ) {
            markers += "month changed"
        }
        if (previous.year != current.year && humanizedGap?.unit != GapUnit.YEAR) {
            markers += "year changed"
        }
        if (markers.isEmpty()) continue

        notes += "- Before ${formatPromptTimestamp(current, timeZoneShortName)}: ${markers.joinToString(", ")}."
    }

    return notes.takeLast(MAX_TIMELINE_NOTES).reversed()
}

@OptIn(ExperimentalTime::class)
private fun safePositiveDurationMinutes(
    start: LocalDateTime,
    end: LocalDateTime,
    timeZone: TimeZone,
): Long? {
    val duration = runCatching { end.toInstant(timeZone) - start.toInstant(timeZone) }.getOrNull() ?: return null
    return duration.inWholeMinutes.takeIf { it >= 0L }
}

private fun humanizeGap(
    start: LocalDateTime,
    end: LocalDateTime,
    timeZone: TimeZone,
): HumanizedGap? {
    val totalMinutes = safePositiveDurationMinutes(start, end, timeZone) ?: return null
    if (totalMinutes < SIGNIFICANT_GAP_MINUTES) return null

    if (totalMinutes < 60) {
        val roundedMinutes = roundShortGapMinutes(totalMinutes)
        return humanizedGap(
            label = formatUnit(roundedMinutes, "minute"),
            unit = GapUnit.MINUTE
        )
    }
    if (totalMinutes < 90) {
        return humanizedGap(
            label = "1 hour",
            unit = GapUnit.HOUR
        )
    }
    if (totalMinutes < DATE_BASED_GAP_HOURS * 60) {
        val roundedMinutes = roundToNearestTen(totalMinutes)
        val hours = roundedMinutes / 60
        val minutes = roundedMinutes % 60
        val label = if (minutes > 0) {
            "${formatUnit(hours, "hour")} and ${formatUnit(minutes, "minute")}"
        } else {
            formatUnit(hours, "hour")
        }
        return humanizedGap(
            label = label,
            unit = GapUnit.HOUR
        )
    }

    val daysBetween = start.date.daysUntil(end.date).coerceAtLeast(1)
    if (daysBetween < 14) {
        return humanizedGap(
            label = formatUnit(daysBetween.toLong(), "day"),
            unit = GapUnit.DAY
        )
    }
    if (daysBetween < 60) {
        val roundedWeeks = (daysBetween / 7.0).roundToLong().coerceAtLeast(2)
        return humanizedGap(
            label = formatUnit(roundedWeeks, "week"),
            unit = GapUnit.WEEK
        )
    }
    if (daysBetween < 365) {
        val roundedMonths = (daysBetween / 30.0).roundToLong().coerceAtLeast(2)
        return humanizedGap(
            label = formatUnit(roundedMonths, "month"),
            unit = GapUnit.MONTH
        )
    }
    val roundedYears = (daysBetween / 365.0).roundToLong().coerceAtLeast(1)
    return humanizedGap(
        label = formatUnit(roundedYears, "year"),
        unit = GapUnit.YEAR
    )
}

private fun humanizedGap(
    label: String,
    unit: GapUnit,
): HumanizedGap {
    val verb = if (label.startsWith("1 ") && !label.contains(" and ")) "has" else "have"
    return HumanizedGap(
        label = "about $label",
        sentence = "About $label $verb passed",
        unit = unit
    )
}

private fun roundShortGapMinutes(totalMinutes: Long): Long {
    return roundToNearestTen(totalMinutes).coerceIn(SIGNIFICANT_GAP_MINUTES, 50L)
}

private fun roundToNearestTen(totalMinutes: Long): Long {
    return ((totalMinutes / 10.0).roundToLong() * 10).coerceAtLeast(10L)
}

private fun formatUnit(
    value: Long,
    unit: String,
): String {
    return if (value == 1L) {
        "1 $unit"
    } else {
        "$value ${unit}s"
    }
}

private fun formatPromptTimestamp(
    value: LocalDateTime,
    timeZoneShortName: String,
): String {
    return "${formatDate(value.date)} ${value.hour.twoDigits()}:${value.minute.twoDigits()} $timeZoneShortName"
}

private fun formatDate(date: LocalDate): String {
    return "${date.year.toString().padStart(4, '0')}-${date.monthNumberCompat().twoDigits()}-${date.day.twoDigits()}"
}

private fun LocalDate.monthNumberCompat(): Int = month.ordinal + 1

private fun Int.twoDigits(): String = toString().padStart(2, '0')

// ---- ContextUsageSource.kt ----
/** Identifies every input that can materially change the context assembled for a request. */
internal fun contextUsageSourceKey(
    conversation: Conversation,
    assistant: Assistant,
    model: Model,
    settings: Settings,
    memoryRevision: Int = 0,
): Int = listOf(
    conversation.currentMessages,
    conversation.truncateIndex,
    conversation.contextSummary,
    conversation.contextSummaryUpToIndex,
    conversation.enabledModeIds,
    conversation.enabledLorebookIds,
    assistant.systemPrompt,
    assistant.messageTemplate,
    assistant.searchMode,
    assistant.preferBuiltInSearch,
    assistant.workspaceId,
    assistant.smartContextManagement,
    assistant.maxTokens,
    assistant.maxTokenUsage,
    assistant.contextPriority,
    assistant.learningMode,
    assistant.enableTimeAwareness,
    assistant.enableMemory,
    assistant.enableMemorySearchTool,
    assistant.enableRecentChatsReference,
    assistant.useRagMemoryRetrieval,
    assistant.ragLimit,
    assistant.ragSimilarityThreshold,
    assistant.ragIncludeCore,
    assistant.ragIncludeEpisodes,
    memoryRevision,
    assistant.maxHistoryMessages,
    assistant.maxSearchResultsRetained,
    assistant.archiveImagesAfterMessageAge,
    assistant.enabledSkillIds,
    assistant.enabledLorebookIds,
    assistant.localTools,
    assistant.mcpServers,
    assistant.customBodies,
    settings.learningModePrompt,
    settings.skills,
    settings.lorebooks,
    settings.mcpServers,
    settings.enableWebSearch,
    settings.searchServices,
    settings.searchCommonOptions,
    settings.searchServiceSelected,
    settings.assistantOverlayConfig,
    settings.providers,
    model.id,
    model.modelId,
    model.contextWindowTokens,
    model.maxInputTokens,
    model.maxOutputTokens,
    model.contextLimitSource,
    model.maxImagesInContext,
    model.inputModalities,
    model.abilities,
    model.tools,
    model.providerOverwrite,
).hashCode()

// ---- MemoryContextPlanner.kt ----
internal data class MemoryContextSelection(
    val memories: List<AssistantMemory>,
    val promptText: String,
    val promptTokens: Int,
    val allocationTokens: Int,
)

/**
 * Allocates deterministic/retrieved memories after protecting the active turn. It lets memories
 * consume otherwise unused history capacity, while context priority controls contention when both
 * history and memory want the same space.
 */
internal fun selectSmartMemoryContext(
    candidates: List<AssistantMemory>,
    model: Model,
    inputBudgetTokens: Int,
    requiredContextTokens: Int,
    historyMessages: List<UIMessage>,
    contextPriority: ContextPriority,
    episodeGroup: (Long) -> String,
): MemoryContextSelection {
    if (candidates.isEmpty()) {
        val toolPrompt = renderMemoryContextPrompt(model, emptyList(), episodeGroup)
        if (toolPrompt.isBlank()) return MemoryContextSelection(emptyList(), "", 0, 0)
        val toolTokens = ContextTokenEstimator.textTokens(toolPrompt, model)
        val remaining = (inputBudgetTokens - requiredContextTokens).coerceAtLeast(0)
        return if (toolTokens <= remaining) {
            MemoryContextSelection(emptyList(), toolPrompt, toolTokens, 0)
        } else {
            MemoryContextSelection(emptyList(), "", 0, 0)
        }
    }

    val remaining = (inputBudgetTokens - requiredContextTokens).coerceAtLeast(0)
    val protectedHistory = historyMessages.limitContext(minOf(4, historyMessages.size))
    val protectedHistoryTokens = ContextTokenEstimator.messagesTokens(protectedHistory, model)
    val completeHistoryTokens = ContextTokenEstimator.messagesTokens(historyMessages, model)
    val discretionaryPool = (remaining - protectedHistoryTokens).coerceAtLeast(0)
    val optionalHistoryDemand = (completeHistoryTokens - protectedHistoryTokens).coerceAtLeast(0)
    val memoryShare = when (contextPriority) {
        ContextPriority.CHAT_HISTORY -> 0.20
        ContextPriority.BALANCED -> 0.40
        ContextPriority.MEMORIES -> 0.65
    }
    val historySurplus = (discretionaryPool - optionalHistoryDemand).coerceAtLeast(0)
    val allocation = ((discretionaryPool * memoryShare).toInt() + historySurplus)
        .coerceIn(0, remaining)

    val selected = mutableListOf<AssistantMemory>()
    var rendered = ""
    var renderedTokens = 0
    candidates.forEach { candidate ->
        val proposed = selected + candidate
        val proposedText = renderMemoryContextPrompt(model, proposed, episodeGroup)
        val proposedTokens = ContextTokenEstimator.textTokens(proposedText, model)
        if (proposedTokens <= allocation) {
            selected += candidate
            rendered = proposedText
            renderedTokens = proposedTokens
        }
    }

    if (rendered.isEmpty() && ModelAbility.TOOL in model.abilities) {
        val toolPrompt = renderMemoryContextPrompt(model, emptyList(), episodeGroup)
        val toolTokens = ContextTokenEstimator.textTokens(toolPrompt, model)
        if (toolTokens <= allocation) {
            rendered = toolPrompt
            renderedTokens = toolTokens
        }
    }

    return MemoryContextSelection(selected, rendered, renderedTokens, allocation)
}

/** The exact text embedded in the request and attributed to the Memory meter category. */
internal fun renderMemoryContextPrompt(
    model: Model,
    memories: List<AssistantMemory>,
    episodeGroup: (Long) -> String,
): String {
    val hasToolAbility = ModelAbility.TOOL in model.abilities
    if (memories.isEmpty() && !hasToolAbility) return ""

    val coreMemories = memories.filter { it.type == 0 }
    val episodicMemories = memories.filter { it.type == 1 }
    return buildString {
        if (memories.isNotEmpty()) {
            append("## Memories\n")
            append("These are memories that you can reference in future conversations.\n")
            if (coreMemories.isNotEmpty()) {
                append("### Core Memories\n")
                coreMemories.forEach { memory ->
                    append("- [ID: ${memory.id}] ${memory.content}\n")
                }
            }
            if (episodicMemories.isNotEmpty()) {
                append("### Episodic Memories\n")
                val grouped = episodicMemories.groupBy { memory -> episodeGroup(memory.timestamp) }
                listOf("Today", "Yesterday", "This Week", "Older").forEach { group ->
                    grouped[group].orEmpty()
                        .sortedByDescending { it.timestamp }
                        .takeIf { it.isNotEmpty() }
                        ?.let { groupMemories ->
                            append("#### $group\n")
                            groupMemories.forEach { memory -> append("- ${memory.content}\n") }
                        }
                }
            }
        }
        if (hasToolAbility) {
            if (memories.isNotEmpty()) {
                append("\n\n")
            }
            append(
                """
                ## Memory Tool
                You are a stateless large language model; you **cannot store memories** internally. To remember information, you must use **memory tools**.
                Memory tools allow you (the assistant) to store multiple pieces of information (records) to recall details across conversations.
                You can use the `create_memory`, `edit_memory`, and `delete_memory` tools to create, update, or delete memories.
                - If there is no relevant information in memory, call `create_memory` to create a new record.
                - If a relevant record already exists, call `edit_memory` to update it.
                - If a memory is outdated or no longer useful, call `delete_memory` to remove it.
                **Note:** You can only edit or delete **Core Memories** (which have an ID). Episodic Memories are read-only context.

                **Do not store sensitive information.** Sensitive information includes: ethnicity, religious beliefs, sexual orientation, political views, sexual life, criminal records, etc.
                During chats, act like a personal secretary and **proactively** record user-related information, including but not limited to:
                - Name/Nickname
                - Age/Gender/Hobbies
                - Plans/To-do items
                """.trimIndent()
            )
        }
    }
}

// ---- GenerationRuntimeInfo.kt ----
interface GenerationRuntimeInfo {
    fun isToday(instant: Instant): Boolean

    fun episodicMemoryGroup(timestampMillis: Long): String
}

class AndroidGenerationRuntimeInfo(
    private val today: () -> JvmLocalDate = JvmLocalDate::now,
    private val zoneId: () -> ZoneId = ZoneId::systemDefault,
) : GenerationRuntimeInfo {
    override fun isToday(instant: Instant): Boolean {
        return JvmLocalDateTime.ofInstant(instant, zoneId()).toLocalDate() == today()
    }

    override fun episodicMemoryGroup(timestampMillis: Long): String {
        return episodicMemoryGroupForDate(
            memoryDate = Instant.ofEpochMilli(timestampMillis).atZone(zoneId()).toLocalDate(),
            today = today(),
        )
    }
}

internal fun episodicMemoryGroupForDate(
    memoryDate: JvmLocalDate,
    today: JvmLocalDate,
): String {
    val yesterday = today.minusDays(1)
    val lastWeek = today.minusWeeks(1)

    return when {
        memoryDate.isEqual(today) -> "Today"
        memoryDate.isEqual(yesterday) -> "Yesterday"
        memoryDate.isAfter(lastWeek) -> "This Week"
        else -> "Older"
    }
}

// ---- MemorySearchService.kt ----
private const val MEMORY_SEARCH_MAX_LIMIT = 8
private const val MEMORY_SEARCH_CHAT_SUMMARY_LIMIT = 2
private const val MEMORY_SEARCH_MAX_QUERIES = 8
private val WHITESPACE_REGEX = Regex("\\s+")
private val NON_ALPHANUM_REGEX = Regex("[^\\p{L}\\p{N}]+")

internal data class ConversationRecallSpan(
    val conversationId: Uuid,
    val conversationTitle: String,
    val messageIndex: Int,
    val messages: List<UIMessage>,
    val timestampMillis: Long,
    val score: Int,
    val matchedText: String? = null,
)

internal data class MemoryRecallSearchQuery(
    val text: String,
    val source: String,
)

internal fun fuzzyMemoryAgeLabel(
    timestampMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
): String {
    return me.rerere.ai.util.fuzzyMemoryAgeLabel(
        timestampMillis = timestampMillis,
        nowMillis = nowMillis,
    )
}

internal fun findConversationRecallSpans(
    conversation: Conversation,
    query: String,
    maxSpans: Int = 3,
    radius: Int = 2,
    timeRange: MemorySearchTimeRange? = null,
): List<ConversationRecallSpan> {
    val plan = MemoryRecallQueryPlan.from(query)
    val tokens = plan.tokens
    if (tokens.isEmpty()) return emptyList()

    val messages = conversation.currentMessages.filter { message -> message.toContentText().isNotBlank() }
    val scored = messages.mapIndexedNotNull { index, message ->
        val timestampMillis = message.createdAt
            .toInstant(kotlinx.datetime.TimeZone.currentSystemDefault())
            .toEpochMilliseconds()
        if (timeRange != null && !timeRange.contains(timestampMillis)) {
            return@mapIndexedNotNull null
        }
        val text = message.toContentText()
            val messageScore = scoreMemorySearchText(text, query, tokens)
            if (messageScore <= 0) {
                null
            } else {
                val titleScore = scoreMemorySearchText(conversation.title, query, tokens) / 2
                ScoredMessageHit(
                    index = index,
                    score = messageScore + titleScore,
                    matchedText = text.toRecallSnippet(limit = 260),
                    timestampMillis = timestampMillis,
                )
            }
    }.sortedByDescending { it.score }

    val usedIndices = mutableSetOf<Int>()
    return scored.mapNotNull { hit ->
        val index = hit.index
        if (usedIndices.any { kotlin.math.abs(it - index) <= radius }) {
            return@mapNotNull null
        }
        usedIndices += index
        val start = (index - radius).coerceAtLeast(0)
        val endExclusive = (index + radius + 1).coerceAtMost(messages.size)
        ConversationRecallSpan(
            conversationId = conversation.id,
            conversationTitle = conversation.title,
            messageIndex = index,
            messages = messages.subList(start, endExclusive),
            timestampMillis = hit.timestampMillis,
            score = hit.score,
            matchedText = hit.matchedText,
        )
    }.take(maxSpans)
}

internal fun buildFallbackRecallSummary(span: ConversationRecallSpan): String {
    return span.messages
        .mapNotNull { message ->
            val text = message.toContentText().replace(Regex("\\s+"), " ").trim()
            if (text.isBlank()) {
                null
            } else {
                val speaker = when (message.role) {
                    MessageRole.USER -> "User"
                    MessageRole.ASSISTANT -> "Assistant"
                    else -> message.role.name.lowercase().replaceFirstChar { it.uppercase() }
                }
                "$speaker: ${text.take(220)}"
            }
        }
        .joinToString(" / ")
        .take(700)
}

internal fun memorySearchTokens(query: String): List<String> {
    val base = query
        .lowercase()
        .split(Regex("[^\\p{L}\\p{N}]+"))
        .map { it.trim() }
        .filter { it.length >= 3 }
        .distinct()

    return (base + base.flatMap { MEMORY_SEARCH_EXPANSIONS[it].orEmpty() })
        .distinct()
}

internal fun buildDeterministicMemoryRecallQueries(
    query: String,
    maxQueries: Int = MEMORY_SEARCH_MAX_QUERIES,
): List<MemoryRecallSearchQuery> {
    val trimmed = query.trim()
    if (trimmed.isBlank()) return emptyList()

    val plan = MemoryRecallQueryPlan.from(trimmed)
    val queries = mutableListOf(
        MemoryRecallSearchQuery(trimmed, "original")
    )

    fun add(text: String, source: String) {
        val compact = text.replace(WHITESPACE_REGEX, " ").trim()
        if (compact.length >= 3) {
            queries += MemoryRecallSearchQuery(compact, source)
        }
    }

    if (plan.originalTokens.size > 1) {
        add(plan.originalTokens.joinToString(" "), "tokens")
    }

    val expandedTokens = plan.tokens
    if (expandedTokens.size > plan.originalTokens.size) {
        add(expandedTokens.take(20).joinToString(" "), "expanded")
    }

    plan.originalTokens
        .windowed(size = 3, step = 2, partialWindows = true)
        .filter { it.size >= 2 }
        .forEach { tokens -> add(tokens.joinToString(" "), "chunk") }

    plan.phrases.forEach { phrase -> add(phrase, "phrase") }

    return queries
        .distinctBy { it.text.normalizedRecallText() }
        .take(maxQueries)
}

internal fun scoreMemorySearchText(
    text: String,
    query: String,
    tokens: List<String> = memorySearchTokens(query),
): Int {
    if (text.isBlank() || tokens.isEmpty()) return 0
    val normalized = text.normalizedRecallText()
    val plan = MemoryRecallQueryPlan.from(query)
    var score = tokens.sumOf { token ->
        when {
            normalized.contains(token) -> if (token in plan.originalTokens) 3 else 2
            token.length >= 5 && normalized.contains(token.take(5)) -> 1
            else -> 0
        }
    }
    val compactQuery = query.trim().lowercase()
    if (compactQuery.length >= 3 && normalized.contains(compactQuery.normalizedRecallText())) {
        score += 6
    }
    plan.phrases.forEach { phrase ->
        if (normalized.contains(phrase.normalizedRecallText())) {
            score += 8
        }
    }
    val queryMentionsBed = plan.tokens.any { it in BED_TERMS }
    val queryMentionsUnder = plan.tokens.any { it in UNDER_TERMS }
    val queryMentionsFright = plan.tokens.any { it in FRIGHT_TERMS }
    if ((queryMentionsBed || queryMentionsUnder) && normalized.hasNearRecallTerms(BED_TERMS, UNDER_TERMS, maxGap = 4)) {
        score += 10
    }
    if ((queryMentionsBed || queryMentionsFright) && normalized.hasNearRecallTerms(BED_TERMS, FRIGHT_TERMS, maxGap = 8)) {
        score += 6
    }
    if (plan.originalTokens.isNotEmpty() && plan.originalTokens.all { normalized.contains(it) }) {
        score += plan.originalTokens.size * 2
    }
    return score
}

private data class ScoredMessageHit(
    val index: Int,
    val score: Int,
    val matchedText: String,
    val timestampMillis: Long,
)

private data class ScoredMemoryCandidate(
    val memory: AssistantMemory,
    val score: Int,
    val confidence: Float,
    val matchedQuery: String,
)

private fun MutableMap<Int, ScoredMemoryCandidate>.addOrUpgrade(
    memory: AssistantMemory,
    score: Int,
    confidence: Float,
    matchedQuery: String,
) {
    val existing = this[memory.id]
    val upgraded = if (existing == null) {
        ScoredMemoryCandidate(
            memory = memory,
            score = score,
            confidence = confidence,
            matchedQuery = matchedQuery,
        )
    } else {
        existing.copy(
            score = maxOf(existing.score, score) + 1,
            confidence = maxOf(existing.confidence, confidence),
            matchedQuery = if (score > existing.score) matchedQuery else existing.matchedQuery,
        )
    }
    this[memory.id] = upgraded
}

internal fun parseMemorySearchTimeRange(
    raw: String?,
    nowMillis: Long = System.currentTimeMillis(),
): MemorySearchTimeRange? {
    return me.rerere.ai.util.parseMemorySearchTimeRange(
        raw = raw,
        nowMillis = nowMillis,
    )
}

private data class MemoryRecallQueryPlan(
    val originalTokens: List<String>,
    val tokens: List<String>,
    val phrases: List<String>,
) {
    companion object {
        fun from(query: String): MemoryRecallQueryPlan {
            val originalTokens = query
                .lowercase()
                .split(NON_ALPHANUM_REGEX)
                .map { it.trim() }
                .filter { it.length >= 3 }
                .distinct()
            val tokens = memorySearchTokens(query)
            val phrases = buildList {
                val lowered = query.lowercase()
                if (originalTokens.any { it in BED_TERMS }) {
                    addAll(listOf("under the bed", "under bed", "beneath the bed", "below the bed", "underneath the bed"))
                }
                if (originalTokens.any { it in UNDER_TERMS } && originalTokens.any { it in BED_TERMS }) {
                    addAll(listOf("hiding under", "hid under", "from under", "under your bed", "under my bed"))
                }
                if (lowered.contains("spook") || lowered.contains("scare") || lowered.contains("startle")) {
                    addAll(listOf("scared me", "startled me", "spooked me", "jump scare"))
                }
            }.distinct()

            return MemoryRecallQueryPlan(
                originalTokens = originalTokens,
                tokens = tokens,
                phrases = phrases,
            )
        }
    }
}

private val MEMORY_SEARCH_EXPANSIONS = mapOf(
    "body" to listOf("figure", "size", "shape"),
    "measurement" to listOf("measurements", "measure", "sizes"),
    "measurements" to listOf("measurement", "measure", "sizes"),
    "weight" to listOf("weigh", "weighed", "pounds", "lbs", "kg", "kilograms"),
    "bust" to listOf("chest", "breast", "breasts"),
    "waist" to listOf("midsection", "middle"),
    "hips" to listOf("hip"),
    "hip" to listOf("hips"),
    "bed" to listOf("beds", "bedroom", "mattress", "blanket", "pillow"),
    "under" to listOf("beneath", "underneath", "below"),
    "beneath" to listOf("under", "underneath", "below"),
    "underneath" to listOf("under", "beneath", "below"),
    "spook" to listOf("spooked", "scare", "scared", "startle", "startled", "frighten", "frightened"),
    "spooked" to listOf("spook", "scare", "scared", "startle", "startled", "frighten", "frightened"),
    "scare" to listOf("scared", "spook", "spooked", "startle", "startled", "frighten", "frightened"),
    "scared" to listOf("scare", "spook", "spooked", "startle", "startled", "frighten", "frightened"),
    "startle" to listOf("startled", "spook", "spooked", "scare", "scared"),
    "startled" to listOf("startle", "spook", "spooked", "scare", "scared"),
    "hide" to listOf("hid", "hiding", "hidden"),
    "hid" to listOf("hide", "hiding", "hidden")
)

private val BED_TERMS = setOf("bed", "beds", "bedroom", "mattress", "blanket", "pillow")
private val UNDER_TERMS = setOf("under", "beneath", "underneath", "below")
private val FRIGHT_TERMS = setOf("spook", "spooked", "scare", "scared", "startle", "startled", "frighten", "frightened")

private fun String.normalizedRecallText(): String {
    return lowercase()
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
}

private fun String.hasNearRecallTerms(
    firstTerms: Set<String>,
    secondTerms: Set<String>,
    maxGap: Int,
): Boolean {
    val words = split(' ').filter { it.isNotBlank() }
    val firstIndices = words.mapIndexedNotNull { index, word ->
        if (firstTerms.any { word.contains(it) }) index else null
    }
    if (firstIndices.isEmpty()) return false
    val secondIndices = words.mapIndexedNotNull { index, word ->
        if (secondTerms.any { word.contains(it) }) index else null
    }
    return firstIndices.any { first -> secondIndices.any { second -> kotlin.math.abs(first - second) <= maxGap } }
}

private fun String.toRecallSnippet(limit: Int): String {
    val normalized = replace(Regex("\\s+"), " ").trim()
    return if (normalized.length <= limit) {
        normalized
    } else {
        normalized.take(limit).trimEnd() + "..."
    }
}

class MemorySearchService(
    private val settingsStore: SettingsStore,
    private val providerManager: ProviderManager,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
) {
    suspend fun searchMemory(
        assistant: Assistant,
        activeConversationId: Uuid?,
        query: String,
        limit: Int = 5,
        timeRange: String? = null,
    ): JsonObject = withContext(Dispatchers.IO) {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isBlank()) {
            return@withContext buildJsonObject {
                put("query", query)
                put("summary", "No memory search was run because the query was blank.")
                put("results", JsonArray(emptyList()))
            }
        }

        val boundedLimit = limit.coerceIn(1, MEMORY_SEARCH_MAX_LIMIT)
        val parsedTimeRange = parseMemorySearchTimeRange(timeRange ?: trimmedQuery)
        val settings = settingsStore.settingsFlow.first()
        val warnings = mutableListOf<String>()
        val deterministicQueries = buildDeterministicMemoryRecallQueries(trimmedQuery)
        val agentQueries = runCatching {
            generateSubagentRecallQueries(
                settings = settings,
                assistant = assistant,
                query = trimmedQuery,
                timeRange = parsedTimeRange,
            )
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            warnings += "Subagent query expansion was unavailable, so deterministic recall queries were used."
            emptyList()
        }
        val recallQueries = (deterministicQueries + agentQueries)
            .distinctBy { it.text.normalizedRecallText() }
            .take(MEMORY_SEARCH_MAX_QUERIES)

        val memoryResults = runCatching {
            searchStoredMemories(
                assistant = assistant,
                queries = recallQueries,
                limit = boundedLimit,
                timeRange = parsedTimeRange,
            )
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            warnings += "Stored memory search fell back with no results."
            emptyList()
        }
        val chatSpans = runCatching {
            searchPastChatSpans(
                assistant = assistant,
                activeConversationId = activeConversationId,
                queries = recallQueries,
                limit = boundedLimit,
                timeRange = parsedTimeRange,
            )
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            warnings += "Past chat search fell back with no results."
            emptyList()
        }

        val chatResults = chatSpans.take(MEMORY_SEARCH_CHAT_SUMMARY_LIMIT).map { span ->
            val summary = summarizeChatSpan(settings, assistant, span, trimmedQuery)
                ?: buildFallbackRecallSummary(span)
            RecallResult(
                source = "past_chat",
                id = span.conversationId.toString(),
                summary = summary,
                content = summary,
                timestampMillis = span.timestampMillis,
                confidence = confidenceFromScore(span.score),
                title = span.conversationTitle.takeIf { it.isNotBlank() },
                matchedText = span.matchedText,
                score = span.score,
            )
        } + chatSpans.drop(MEMORY_SEARCH_CHAT_SUMMARY_LIMIT).map { span ->
            val summary = buildFallbackRecallSummary(span)
            RecallResult(
                source = "past_chat",
                id = span.conversationId.toString(),
                summary = summary,
                content = summary,
                timestampMillis = span.timestampMillis,
                confidence = confidenceFromScore(span.score),
                title = span.conversationTitle.takeIf { it.isNotBlank() },
                matchedText = span.matchedText,
                score = span.score,
            )
        }

        val results = (memoryResults + chatResults)
            .sortedWith(
                compareByDescending<RecallResult> { it.confidence }
                    .thenByDescending { it.score ?: 0 }
                    .thenByDescending { it.timestampMillis }
            )
            .take(boundedLimit)
        val agentSummary = synthesizeMemoryFindings(
            settings = settings,
            assistant = assistant,
            query = trimmedQuery,
            timeRange = parsedTimeRange,
            results = results,
        )

        buildJsonObject {
            put("query", trimmedQuery)
            put("source", "memory_search")
            put("queries", JsonArray(recallQueries.map { JsonPrimitive(it.text) }))
            put("scope", "core_and_episodic_memories_and_current_character_past_chats")
            parsedTimeRange?.let { put("time_filter", it.label) }
            put("summary", agentSummary ?: buildOverallSummary(results))
            put("confidence", JsonPrimitive(results.maxOfOrNull { it.confidence } ?: 0f))
            put("results", JsonArray(results.map { it.toJson() }))
            put("note", "These are approximate memory search results. Time labels are intentionally fuzzy.")
            if (warnings.isNotEmpty()) {
                put("warnings", JsonArray(warnings.map(::JsonPrimitive)))
            }
        }
    }

    private suspend fun searchStoredMemories(
        assistant: Assistant,
        queries: List<MemoryRecallSearchQuery>,
        limit: Int,
        timeRange: MemorySearchTimeRange?,
    ): List<RecallResult> {
        if (queries.isEmpty()) return emptyList()
        val assistantId = assistant.id.toString()
        val merged = linkedMapOf<Int, ScoredMemoryCandidate>()
        val storedMemories = memoryRepository.getCombinedMemoriesOfAssistant(assistant.id.toString())
            .filter { memory -> timeRange?.contains(memory.timestamp) ?: true }
            .take(500)

        queries.forEachIndexed { queryIndex, recallQuery ->
            if (assistant.useRagMemoryRetrieval) {
                runCatching {
                    memoryRepository.retrieveRelevantMemoriesWithScores(
                        assistantId = assistantId,
                        query = recallQuery.text,
                        limit = (limit * 3).coerceAtLeast(limit),
                        similarityThreshold = 0.12f,
                        includeCore = true,
                        includeEpisodes = true,
                    )
                }.getOrElse { throwable ->
                    if (throwable is CancellationException) throw throwable
                    emptyList()
                }.asSequence()
                    .filter { (memory, _) -> timeRange?.contains(memory.timestamp) ?: true }
                    .forEach { (memory, similarity) ->
                        val score = ((similarity.coerceIn(0f, 1f) * 24f).toInt() + 4 - queryIndex.coerceAtMost(3))
                            .coerceAtLeast(1)
                        merged.addOrUpgrade(
                            memory = memory,
                            score = score,
                            confidence = (0.45f + similarity.coerceIn(0f, 1f) * 0.45f).coerceIn(0f, 0.95f),
                            matchedQuery = recallQuery.text,
                        )
                    }
            }

            val tokens = memorySearchTokens(recallQuery.text)
            storedMemories.forEach { memory ->
                val textScore = scoreMemorySearchText(memory.content, recallQuery.text, tokens)
                if (textScore > 0) {
                    val score = (textScore + 3 - queryIndex.coerceAtMost(3)).coerceAtLeast(1)
                    merged.addOrUpgrade(
                        memory = memory,
                        score = score,
                        confidence = confidenceFromScore(score),
                        matchedQuery = recallQuery.text,
                    )
                }
            }
        }

        return merged.values
            .asSequence()
            .sortedWith(
                compareByDescending<ScoredMemoryCandidate> { it.score }
                    .thenByDescending { it.confidence }
                    .thenByDescending { it.memory.timestamp }
            )
            .take(limit)
            .map { candidate ->
                candidate.memory.toRecallResult(
                    confidence = candidate.confidence,
                    score = candidate.score,
                    matchedQuery = candidate.matchedQuery,
                )
            }
            .toList()
    }

    private suspend fun searchPastChatSpans(
        assistant: Assistant,
        activeConversationId: Uuid?,
        queries: List<MemoryRecallSearchQuery>,
        limit: Int,
        timeRange: MemorySearchTimeRange?,
    ): List<ConversationRecallSpan> {
        if (queries.isEmpty()) return emptyList()
        val merged = linkedMapOf<String, ConversationRecallSpan>()
        return conversationRepository
            .getConversationsOfAssistant(assistant.id)
            .first()
            .asSequence()
            .filter { it.id != activeConversationId }
            .onEach { conversation ->
                queries.forEachIndexed { queryIndex, recallQuery ->
                    runCatching {
                        findConversationRecallSpans(
                            conversation = conversation,
                            query = recallQuery.text,
                            maxSpans = 2,
                            timeRange = timeRange,
                        )
                    }.getOrElse { throwable ->
                        if (throwable is CancellationException) throw throwable
                        emptyList()
                    }.forEach { span ->
                        val key = "${span.conversationId}:${span.messageIndex}"
                        val adjusted = span.copy(score = (span.score + 2 - queryIndex.coerceAtMost(2)).coerceAtLeast(1))
                        val existing = merged[key]
                        if (existing == null || adjusted.score > existing.score) {
                            merged[key] = adjusted
                        }
                    }
                }
            }
            .toList()
            .let { merged.values.asSequence() }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }

    private suspend fun generateSubagentRecallQueries(
        settings: Settings,
        assistant: Assistant,
        query: String,
        timeRange: MemorySearchTimeRange?,
    ): List<MemoryRecallSearchQuery> {
        val (model, provider) = resolveSubagentModel(settings, assistant) ?: return emptyList()
        val providerHandler = providerManager.getProviderByType(provider)
        val prompt = """
            You are a recall-query planner for one character's private memory search.

            Original query:
            $query

            Time filter:
            ${timeRange?.label ?: "none"}

            Produce up to 5 alternate search queries that could find the same memory in core memories or past chats.
            Rules:
            - Preserve important exact words from the original query.
            - Add useful synonyms, paraphrases, related facts, and likely wording.
            - Do not search other characters or unrelated databases.
            - Do not add commentary.
            - Output one query per line.
        """.trimIndent()

        return runCatching {
            val response = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(UIMessage.user(prompt)),
                params = settings.buildSubagentGenerationParams(
                    model = model,
                    temperature = 0.2f,
                ),
            )
            response.message.toContentText()
                ?.lineSequence()
                ?.map { line ->
                    line.trim()
                        .removePrefix("-")
                        .removePrefix("*")
                        .replace(Regex("""^\d+[\).\s-]+"""), "")
                        .trim()
                        .trim('"')
                }
                ?.filter { it.length in 3..180 }
                ?.distinctBy { it.normalizedRecallText() }
                ?.take(5)
                ?.map { MemoryRecallSearchQuery(it, "subagent") }
                ?.toList()
                .orEmpty()
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            emptyList()
        }
    }

    private suspend fun summarizeChatSpan(
        settings: Settings,
        assistant: Assistant,
        span: ConversationRecallSpan,
        query: String,
    ): String? {
        val (model, provider) = resolveSubagentModel(settings, assistant) ?: return null
        val providerHandler = providerManager.getProviderByType(provider)
        val messagesText = span.messages.joinToString("\n") { message ->
            "${message.role}: ${message.toContentText().take(700)}"
        }
        val prompt = """
            Summarize this remembered chat span for a character recalling something.
            Query: $query
            Conversation title: ${span.conversationTitle}

            Keep it to 1-2 natural sentences. Preserve concrete facts, preferences, plans, and emotional context.
            Do not mention exact timestamps. It is okay to sound slightly uncertain if the span is ambiguous.

            Chat span:
            $messagesText
        """.trimIndent()

        return runCatching {
            val response = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(UIMessage.user(prompt)),
                params = settings.buildSubagentGenerationParams(
                    model = model,
                    temperature = 0.2f,
                ),
            )
            response.message.toContentText()?.trim()?.takeIf { it.isNotBlank() }?.take(700)
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            null
        }
    }

    private suspend fun synthesizeMemoryFindings(
        settings: Settings,
        assistant: Assistant,
        query: String,
        timeRange: MemorySearchTimeRange?,
        results: List<RecallResult>,
    ): String? {
        val (model, provider) = resolveSubagentModel(settings, assistant) ?: return null
        val providerHandler = providerManager.getProviderByType(provider)
        val findingsText = if (results.isEmpty()) {
            "No direct core memory or past-chat hits were found."
        } else {
            results.take(MEMORY_SEARCH_MAX_LIMIT).mapIndexed { index, result ->
                buildString {
                    append("${index + 1}. source=${result.source}")
                    result.title?.let { append(", title=$it") }
                    append(", time=${fuzzyMemoryAgeLabel(result.timestampMillis)}")
                    append(", confidence=${"%.2f".format(result.confidence)}")
                    append("\nsummary: ${result.summary.take(700)}")
                    result.matchedText?.takeIf { it.isNotBlank() }?.let {
                        append("\nmatched: ${it.take(400)}")
                    }
                }
            }.joinToString("\n\n")
        }
        val prompt = """
            You are the memory subagent for one character. Your job is to read retrieval candidates and prepare a compact memory note for the character.

            Query: $query
            Time filter: ${timeRange?.label ?: "none"}

            Rules:
            - Use only the provided findings. Do not invent a memory.
            - If nothing clearly matches, say that no clear memory was found, then mention any nearby/useful clue only if the findings actually support it.
            - Prefer stable facts, exact measurements, names, preferences, plans, and emotionally important events.
            - Keep it concise: 1-4 short sentences.
            - Use fuzzy time language, not exact timestamps.

            Findings:
            $findingsText
        """.trimIndent()

        return runCatching {
            val response = providerHandler.generateText(
                providerSetting = provider,
                messages = listOf(UIMessage.user(prompt)),
                params = settings.buildSubagentGenerationParams(
                    model = model,
                    temperature = 0.1f,
                ),
            )
            response.message.toContentText()?.trim()?.takeIf { it.isNotBlank() }?.take(900)
        }.getOrElse { throwable ->
            if (throwable is CancellationException) throw throwable
            null
        }
    }

    private fun resolveSubagentModel(
        settings: Settings,
        assistant: Assistant,
    ): Pair<me.rerere.ai.provider.Model, me.rerere.ai.provider.ProviderSetting>? {
        val modelId = settings.subagentModelId
            ?: settings.summarizerModelId
            ?: assistant.backgroundModelId
            ?: settings.chatModelId
        val model = settings.findModelById(modelId) ?: return null
        val provider = model.findProvider(settings.providers) ?: return null
        return model to provider
    }

    private fun AssistantMemory.toRecallResult(
        confidence: Float,
        score: Int? = null,
        matchedQuery: String? = null,
    ): RecallResult {
        val compactContent = content.toRecallSnippet(limit = 900)
        return RecallResult(
            source = if (type == MemoryType.CORE) "core_memory" else "episodic_memory",
            id = id.toString(),
            summary = compactContent,
            content = compactContent,
            timestampMillis = timestamp,
            confidence = confidence,
            matchedQuery = matchedQuery,
            score = score,
        )
    }

    private fun buildOverallSummary(results: List<RecallResult>): String {
        return when {
            results.isEmpty() -> "I couldn't find a clear memory for that."
            results.size == 1 -> "I found one possible memory."
            else -> "I found ${results.size} possible memories."
        }
    }

    private fun confidenceFromScore(score: Int): Float {
        return min(0.95f, 0.35f + (score * 0.12f))
    }

    private data class RecallResult(
        val source: String,
        val id: String,
        val summary: String,
        val content: String,
        val timestampMillis: Long,
        val confidence: Float,
        val title: String? = null,
        val matchedText: String? = null,
        val matchedQuery: String? = null,
        val score: Int? = null,
    ) {
        fun toJson(): JsonObject = buildJsonObject {
            put("source", source)
            put("id", id)
            title?.let { put("conversation_title", it) }
            put("summary", summary)
            put("content", content)
            matchedText?.let { put("matched_text", it) }
            matchedQuery?.let { put("matched_query", it) }
            put("time_ago", fuzzyMemoryAgeLabel(timestampMillis))
            put("confidence", JsonPrimitive(confidence))
            score?.let { put("score", JsonPrimitive(it)) }
        }
    }
}

// ---- GenerationHandler.kt ----
private const val TAG_GenerationHa = "GenerationHandler"
private const val SKILL_MANAGEMENT_TOOL_NAME = "manage_skills"
internal const val MEMORY_SEARCH_TOOL_NAME = "search_memory"

private val SMART_CONTEXT_PROTECTED_BODY_KEYS = setOf(
    "messages",
    "input",
    "contents",
    "system",
    "system_instruction",
    "systemInstruction",
    "tools",
    "max_tokens",
    "max_completion_tokens",
    "max_output_tokens",
)

/** Prevent advanced body overrides from silently bypassing the smart manager's hard contract. */
internal fun smartContextSafeCustomBodies(bodies: List<CustomBody>): List<CustomBody> =
    bodies.mapNotNull { body ->
        if (body.key in SMART_CONTEXT_PROTECTED_BODY_KEYS) return@mapNotNull null
        if (body.key == "generationConfig" || body.key == "generation_config") {
            val value = body.value as? JsonObject ?: return@mapNotNull body
            val safeValue = JsonObject(
                value.filterKeys { key ->
                    key !in setOf("maxOutputTokens", "max_output_tokens", "maxTokens", "max_tokens")
                }
            )
            if (safeValue.isEmpty()) null else body.copy(value = safeValue)
        } else {
            body
        }
    }

/**
 * Reserved key a tool may put in its (JSON object) result to hand the model one or more
 * images that providers can't carry inside a tool result. The value is a JSON array of
 * image URLs / data-URLs. [extractInjectedImageParts] strips the key from the tool result
 * (so the raw base64 never reaches the provider — which would 400) and re-delivers the
 * images as a synthetic USER message right after the tool results, where every provider
 * accepts them. Used by the assistant-overlay `look_at_screen` tool.
 */
internal const val TOOL_RESULT_INJECT_USER_IMAGE_PARTS_KEY = "__inject_user_image_parts"
internal const val TOOL_RESULT_INJECT_USER_IMAGE_PROMPT_KEY = "__inject_user_image_prompt"

/**
 * Pull any [TOOL_RESULT_INJECT_USER_IMAGE_PARTS_KEY] and [TOOL_RESULT_INJECT_USER_IMAGE_PROMPT_KEY]
 * payloads out of [results], returning the sanitized tool results with `inspected_images` metadata
 * in `content` and structured [me.rerere.ai.ui.ToolResultImage] attached directly to `ToolResult.inspectedImages`
 * when [supportsVision] is true.
 */
internal fun extractInjectedImagePayloads(
    results: List<UIMessagePart.ToolResult>,
    supportsVision: Boolean = true,
): List<UIMessagePart.ToolResult> {
    return results.map { result ->
        val content = result.content
        if (content is JsonObject && (content.containsKey(TOOL_RESULT_INJECT_USER_IMAGE_PARTS_KEY) || content.containsKey(TOOL_RESULT_INJECT_USER_IMAGE_PROMPT_KEY))) {
            val rawArray = content[TOOL_RESULT_INJECT_USER_IMAGE_PARTS_KEY] as? JsonArray
            val toolResultImages = mutableListOf<me.rerere.ai.ui.ToolResultImage>()
            val inspectedMetadata = mutableListOf<JsonObject>()

            rawArray?.forEachIndexed { index, element ->
                when (element) {
                    is JsonObject -> {
                        val dataUrl = element["data_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                        val mimeType = element["mime_type"]?.jsonPrimitive?.contentOrNull
                            ?: me.rerere.ai.ui.extractMimeTypeFromDataUrl(dataUrl, "image/jpeg")
                        val title = element["title"]?.jsonPrimitive?.contentOrNull
                        val sourceUrl = element["source_url"]?.jsonPrimitive?.contentOrNull
                        val markdownImage = element["markdown_image"]?.jsonPrimitive?.contentOrNull
                        val originTool = element["origin_tool"]?.jsonPrimitive?.contentOrNull ?: result.toolName
                        if (dataUrl.isNotBlank()) {
                            toolResultImages.add(
                                me.rerere.ai.ui.ToolResultImage(
                                    url = dataUrl,
                                    mimeType = mimeType,
                                    title = title,
                                    sourceUrl = sourceUrl,
                                    markdownImage = markdownImage,
                                    originTool = originTool,
                                )
                            )
                        }
                        inspectedMetadata.add(
                            buildJsonObject {
                                put("index", JsonPrimitive(index + 1))
                                title?.let { put("title", JsonPrimitive(it)) }
                                sourceUrl?.let { put("source_url", JsonPrimitive(it)) }
                                markdownImage?.let { put("markdown_image", JsonPrimitive(it)) }
                                originTool?.let { put("origin_tool", JsonPrimitive(it)) }
                            }
                        )
                    }
                    is JsonPrimitive -> {
                        val dataUrl = element.contentOrNull.orEmpty()
                        if (dataUrl.isNotBlank()) {
                            val mimeType = me.rerere.ai.ui.extractMimeTypeFromDataUrl(dataUrl, "image/jpeg")
                            val originTool = result.toolName.ifBlank { "look_at_screen" }
                            toolResultImages.add(
                                me.rerere.ai.ui.ToolResultImage(
                                    url = dataUrl,
                                    mimeType = mimeType,
                                    originTool = originTool,
                                )
                            )
                            inspectedMetadata.add(
                                buildJsonObject {
                                    put("index", JsonPrimitive(index + 1))
                                    put("origin_tool", JsonPrimitive(originTool))
                                }
                            )
                        }
                    }
                    else -> {}
                }
            }

            val sanitizedMap = content.toMutableMap()
            sanitizedMap.remove(TOOL_RESULT_INJECT_USER_IMAGE_PARTS_KEY)
            sanitizedMap.remove(TOOL_RESULT_INJECT_USER_IMAGE_PROMPT_KEY)
            if (inspectedMetadata.isNotEmpty()) {
                sanitizedMap["inspected_images"] = JsonArray(inspectedMetadata)
                sanitizedMap["_notice_to_assistant"] = JsonPrimitive(
                    "These images were fetched by tool execution for your private visual inspection only. The user CANNOT see them. The user DID NOT upload them. If the user should see an image, you MUST output its markdown syntax (e.g. ![title](url)) in your reply."
                )
            }
            result.copy(
                content = JsonObject(sanitizedMap),
                inspectedImages = if (supportsVision) toolResultImages else emptyList(),
            )
        } else {
            result
        }
    }
}

internal fun extractInjectedImageParts(
    results: List<UIMessagePart.ToolResult>,
    supportsVision: Boolean = true,
): Pair<List<UIMessagePart.ToolResult>, List<UIMessagePart.Image>> {
    val sanitized = extractInjectedImagePayloads(results, supportsVision = supportsVision)
    val images = sanitized.flatMap { result ->
        result.inspectedImages.filter { it.url.isNotBlank() }.map { UIMessagePart.Image(url = it.url) }
    }
    return sanitized to images
}

internal fun shouldRegisterMemorySearchTool(assistant: Assistant): Boolean {
    return assistant.enableMemory && assistant.enableMemorySearchTool
}
private const val SKILL_REASON_ASSISTANT = "Enabled for assistant"
private const val SKILL_REASON_CONVERSATION = "Enabled for chat"
private const val SKILL_REASON_TURN = "Activated for this turn"
private const val SKILL_REASON_ALWAYS = "Always enabled"

/**
 * Result of building messages, includes both the messages and info about activated context sources.
 */
data class BuildMessagesResult(
    val messages: List<UIMessage>,
    val activatedLorebookEntries: List<me.rerere.ai.ui.UsedLorebookEntry>,
    val usedModes: List<me.rerere.ai.ui.UsedMode> = emptyList(),
    val usedMemories: List<me.rerere.ai.ui.UsedMemory> = emptyList(),
    val contextUsage: ContextUsageBreakdown? = null,
    val effectiveTools: List<Tool> = emptyList(),
    val messageBudgetTokens: Int? = null,
    /** Inclusive prompt budget before tool definitions are allocated out of message history. */
    val effectiveInputBudgetTokens: Int? = null,
)

internal data class SkillToolState(
    val activeSkills: List<com.grexlabs.ai.data.model.Skill>,
    val availableSkills: List<com.grexlabs.ai.data.model.Skill>,
    val blockedSkills: List<com.grexlabs.ai.data.model.Skill>,
    val activeSkillIds: Set<Uuid>,
)

internal fun selectSmartTools(
    tools: List<Tool>,
    messages: List<UIMessage>,
    model: Model,
    inputBudgetTokens: Int,
): List<Tool> {
    if (tools.isEmpty()) return tools
    val recentMessages = messages.takeLast(12)
    val recentlyUsedNames = recentMessages.flatMap { message ->
        message.getToolCalls().map { it.toolName }
    }.toSet()
    val queryTerms = recentMessages.lastOrNull { it.role == MessageRole.USER }
        ?.toText()
        .orEmpty()
        .lowercase()
        .split(Regex("[^a-z0-9_]+"))
        .filter { it.length >= 3 }
        .toSet()
    data class RankedTool(val index: Int, val tool: Tool, val tokens: Int, val score: Int)
    val ranked = tools.mapIndexed { index, tool ->
        val systemPromptTokens = runCatching { tool.systemPrompt(model, messages) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let { ContextTokenEstimator.textTokens(it, model) }
            ?: 0
        val searchable = "${tool.name} ${tool.description}".lowercase()
        val semanticHits = queryTerms.count { term -> searchable.contains(term) }
        val score = when {
            tool.name in recentlyUsedNames -> 10_000
            tool.name == "look_at_screen" -> 8_000
            tool.name == SKILL_MANAGEMENT_TOOL_NAME || tool.name == "ask_user" -> 2_000
            else -> semanticHits * 100 - index
        }
        RankedTool(
            index = index,
            tool = tool,
            tokens = (ContextTokenEstimator.toolDefinitionTokens(tool, model).toLong() + systemPromptTokens)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt(),
            score = score,
        )
    }
    val total = ranked.sumOf { it.tokens }
    val allocation = (inputBudgetTokens * 0.22).toInt()
        .coerceAtLeast(128)
        .coerceAtMost((inputBudgetTokens - 128).coerceAtLeast(0))
    if (total <= allocation) return tools

    var remaining = allocation
    val selected = mutableSetOf<Int>()
    ranked.sortedByDescending { it.score }.forEach { candidate ->
        if (candidate.tokens <= remaining) {
            selected += candidate.index
            remaining = (remaining - candidate.tokens).coerceAtLeast(0)
        }
    }
    return ranked.filter { it.index in selected }.map { it.tool }
}

internal data class SkillActivationOutcome(
    val activatedSkills: List<com.grexlabs.ai.data.model.Skill>,
    val alreadyActiveSkills: List<com.grexlabs.ai.data.model.Skill>,
    val blockedSkills: List<com.grexlabs.ai.data.model.Skill>,
    val unmatchedTargets: List<String>,
    val updatedTurnScopedSkillIds: Set<Uuid>,
    val activeSkillIds: Set<Uuid>,
)

internal fun resolveManualSkillIds(
    assistantDefaultSkillIds: Set<Uuid>,
    conversationSkillIds: Set<Uuid>,
    allSkillIds: Set<Uuid>,
): Set<Uuid> {
    val baseSkillIds = if (conversationSkillIds.hasManualSkillSelectionOverride() || conversationSkillIds.isNotEmpty()) {
        conversationSkillIds.withoutSkillSelectionOverride()
    } else {
        assistantDefaultSkillIds
    }
    return baseSkillIds.intersect(allSkillIds)
}

internal fun resolveActiveSkillIds(
    assistantDefaultSkillIds: Set<Uuid>,
    conversationSkillIds: Set<Uuid>,
    turnScopedSkillIds: Set<Uuid>,
    allSkillIds: Set<Uuid>,
    alwaysEnabledSkillIds: Set<Uuid> = emptySet(),
): Set<Uuid> {
    val defaultEnabledSkillIds = if (conversationSkillIds.hasManualSkillSelectionOverride()) {
        emptySet()
    } else {
        alwaysEnabledSkillIds
    }
    return (
        resolveManualSkillIds(
            assistantDefaultSkillIds = assistantDefaultSkillIds,
            conversationSkillIds = conversationSkillIds,
            allSkillIds = allSkillIds,
        ) + turnScopedSkillIds + defaultEnabledSkillIds
        ).intersect(allSkillIds)
}

internal fun buildSkillToolState(
    skills: List<com.grexlabs.ai.data.model.Skill>,
    assistantId: Uuid,
    assistantDefaultSkillIds: Set<Uuid>,
    conversationSkillIds: Set<Uuid>,
    turnScopedSkillIds: Set<Uuid>,
): SkillToolState {
    val usableSkills = skills.filter { skill ->
        skill.instructions.isNotBlank() && skill.isAvailableForAssistant(assistantId)
    }
    val allSkillIds = usableSkills.map { it.id }.toSet()
    val alwaysEnabledSkillIds = usableSkills.filter { it.alwaysEnabled }.map { it.id }.toSet()
    val activeSkillIds = resolveActiveSkillIds(
        assistantDefaultSkillIds = assistantDefaultSkillIds,
        conversationSkillIds = conversationSkillIds,
        turnScopedSkillIds = turnScopedSkillIds,
        allSkillIds = allSkillIds,
        alwaysEnabledSkillIds = alwaysEnabledSkillIds,
    )
    // Always-enabled skills are invisible to the manage_skills tool:
    // they cannot be toggled by the AI so they don't appear in any tool list.
    // A skill may be enabled by the user but opt out of model-driven discovery.
    // Keep it active when selected, while preventing the model from activating it.
    val toggleableSkills = usableSkills.filterNot { it.disableModelInvocation }
    val autonomousSkills = toggleableSkills.filter { skill ->
        skill.canAssistantAutonomouslyToggle(assistantId)
    }

    return SkillToolState(
        activeSkills = autonomousSkills.filter { skill -> activeSkillIds.contains(skill.id) },
        availableSkills = autonomousSkills.filterNot { skill -> activeSkillIds.contains(skill.id) },
        blockedSkills = toggleableSkills.filterNot { skill -> skill.canAssistantAutonomouslyToggle(assistantId) },
        activeSkillIds = activeSkillIds,
    )
}

private fun normalizeSkillKey(value: String): String {
    return value.trim().lowercase(Locale.ROOT)
}

private fun buildSkillLookup(
    skills: List<com.grexlabs.ai.data.model.Skill>,
): Map<String, com.grexlabs.ai.data.model.Skill> {
    return buildMap {
        skills.forEach { skill ->
            put(skill.id.toString().lowercase(Locale.ROOT), skill)
            val normalizedName = skill.name.trim().lowercase(Locale.ROOT)
            if (normalizedName.isNotBlank()) {
                put(normalizedName, skill)
            }
        }
    }
}

internal fun activateSkillsForTurn(
    targets: List<String>,
    availableSkills: List<com.grexlabs.ai.data.model.Skill>,
    activeSkills: List<com.grexlabs.ai.data.model.Skill>,
    blockedSkills: List<com.grexlabs.ai.data.model.Skill>,
    currentTurnScopedSkillIds: Set<Uuid>,
): SkillActivationOutcome {
    val availableByKey = buildSkillLookup(availableSkills)
    val activeByKey = buildSkillLookup(activeSkills)
    val blockedByKey = buildSkillLookup(blockedSkills)

    val activated = linkedSetOf<com.grexlabs.ai.data.model.Skill>()
    val alreadyActive = linkedSetOf<com.grexlabs.ai.data.model.Skill>()
    val blocked = linkedSetOf<com.grexlabs.ai.data.model.Skill>()
    val unmatched = mutableListOf<String>()

    targets.forEach { rawTarget ->
        val targetKey = normalizeSkillKey(rawTarget)
        when {
            availableByKey.containsKey(targetKey) -> activated += availableByKey.getValue(targetKey)
            activeByKey.containsKey(targetKey) -> alreadyActive += activeByKey.getValue(targetKey)
            blockedByKey.containsKey(targetKey) -> blocked += blockedByKey.getValue(targetKey)
            else -> unmatched += rawTarget
        }
    }

    return SkillActivationOutcome(
        activatedSkills = activated.toList(),
        alreadyActiveSkills = alreadyActive.toList(),
        blockedSkills = blocked.toList(),
        unmatchedTargets = unmatched,
        updatedTurnScopedSkillIds = currentTurnScopedSkillIds + activated.map { it.id },
        activeSkillIds = activeSkills.map { it.id }.toSet() + activated.map { it.id },
    )
}

internal fun buildUsedModes(
    availableSkills: List<com.grexlabs.ai.data.model.Skill>,
    assistantDefaultSkillIds: Set<Uuid>,
    conversationSkillIds: Set<Uuid>,
    turnScopedSkillIds: Set<Uuid>,
    alwaysEnabledSkillIds: Set<Uuid> = availableSkills.filter { it.alwaysEnabled }.map { it.id }.toSet(),
): List<me.rerere.ai.ui.UsedMode> {
    val allSkillIds = availableSkills.map { it.id }.toSet()
    val activeSkillIds = resolveActiveSkillIds(
        assistantDefaultSkillIds = assistantDefaultSkillIds,
        conversationSkillIds = conversationSkillIds,
        turnScopedSkillIds = turnScopedSkillIds,
        allSkillIds = allSkillIds,
        alwaysEnabledSkillIds = alwaysEnabledSkillIds,
    )
    val enabledSkills = availableSkills.filter { skill ->
        activeSkillIds.contains(skill.id)
    }

    return enabledSkills.mapIndexed { index, skill ->
        val reason = when {
            skill.alwaysEnabled -> SKILL_REASON_ALWAYS
            turnScopedSkillIds.contains(skill.id) -> SKILL_REASON_TURN
            conversationSkillIds.contains(skill.id) -> SKILL_REASON_CONVERSATION
            else -> SKILL_REASON_ASSISTANT
        }
        me.rerere.ai.ui.UsedMode(
            modeId = skill.id.toString(),
            modeName = skill.name,
            modeIcon = skill.icon,
            priority = enabledSkills.size - index,
            activationReason = reason,
        )
    }
}

internal fun createSkillManagementTool(
    state: SkillToolState,
    currentTurnScopedSkillIds: Set<Uuid>,
    automaticInvocationEnabled: Boolean = true,
    onUpdateTurnScopedSkillIds: suspend (Set<Uuid>) -> Unit,
): Tool? {
    if (!automaticInvocationEnabled || state.availableSkills.isEmpty()) {
        return null
    }

    fun parseTargets(args: kotlinx.serialization.json.JsonElement): List<String> {
        val params = args.jsonObject
        val targetsFromList = (params["skills"] as? JsonArray)
            ?.mapNotNull { item ->
                (item as? JsonPrimitive)?.contentOrNull
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
            ?: emptyList()
        val targetFromSingle = (params["skill"] as? JsonPrimitive)
            ?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        return (targetsFromList + listOfNotNull(targetFromSingle))
            .flatMap { raw ->
                raw.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
            }
            .distinct()
    }

    fun summarizeSkill(skill: com.grexlabs.ai.data.model.Skill): String {
        val description = skill.description
            .ifBlank { "No description provided." }
            .replace('\n', ' ')
            .trim()
            .take(120)
        return skill.compatibility
            ?.takeIf { it.isNotBlank() }
            ?.let { "$description (Requires: ${it.replace('\n', ' ').take(64)})" }
            ?: description
    }

    val availableSkillSummary = state.availableSkills.joinToString("; ") { skill ->
        val label = skill.name.ifBlank { skill.id.toString() }
        "$label: ${summarizeSkill(skill)}"
    }

    return Tool(
        name = SKILL_MANAGEMENT_TOOL_NAME,
        description = "Activate relevant skills for this turn; their full instructions load on the next step. Available: $availableSkillSummary",
        parameters = {
            InputSchema.Obj(
                properties = buildJsonObject {
                    put("skills", buildJsonObject {
                        put("type", "array")
                        put("description", "Skills to activate for this turn, referenced by exact id or exact skill name.")
                        put("items", buildJsonObject {
                            put("type", "string")
                        })
                    })
                },
                required = listOf("skills"),
            )
        },
        execute = { args ->
            val targets = parseTargets(args)
            if (targets.isEmpty()) {
                error("Provide at least one skill target in `skills` or `skill`.")
            }

            val outcome = activateSkillsForTurn(
                targets = targets,
                availableSkills = state.availableSkills,
                activeSkills = state.activeSkills,
                blockedSkills = state.blockedSkills,
                currentTurnScopedSkillIds = currentTurnScopedSkillIds,
            )

            if (outcome.updatedTurnScopedSkillIds != currentTurnScopedSkillIds) {
                onUpdateTurnScopedSkillIds(outcome.updatedTurnScopedSkillIds)
            }

            listOf(UIMessagePart.Text(buildJsonObject {
                put("updated", JsonPrimitive(outcome.updatedTurnScopedSkillIds != currentTurnScopedSkillIds))
                put(
                    "activated",
                    JsonArray(
                        outcome.activatedSkills.map { skill ->
                            buildJsonObject {
                                put("id", JsonPrimitive(skill.id.toString()))
                                put("name", JsonPrimitive(skill.name))
                            }
                        }
                    )
                )
                put(
                    "already_active",
                    JsonArray(
                        outcome.alreadyActiveSkills.map { skill ->
                            buildJsonObject {
                                put("id", JsonPrimitive(skill.id.toString()))
                                put("name", JsonPrimitive(skill.name))
                            }
                        }
                    )
                )
                put(
                    "blocked",
                    JsonArray(
                        outcome.blockedSkills.map { skill ->
                            buildJsonObject {
                                put("id", JsonPrimitive(skill.id.toString()))
                                put("name", JsonPrimitive(skill.name))
                            }
                        }
                    )
                )
                put(
                    "unmatched",
                    JsonArray(outcome.unmatchedTargets.map { JsonPrimitive(it) })
                )
                put(
                    "enabled_skill_ids",
                    JsonArray(outcome.activeSkillIds.map { JsonPrimitive(it.toString()) })
                )
            }.toString()))
        }
    )
}

// Reconnect window: retry quickly so the answer keeps coming instead of the chat
// looking stuck. The first resume happens after ~2s and the whole window stays
// around a minute and a half.
private const val MAX_STREAM_RESUME_ATTEMPTS = 5
private const val STREAM_RESUME_BACKOFF_MS = 2_000L
private const val STREAM_RESUME_MAX_BACKOFF_MS = 30_000L
private const val TOOL_EXECUTION_TIMEOUT_MS = 45_000L
private const val STREAM_RESUME_PROMPT =
    "[System: The previous reply was interrupted by a network problem. Continue the answer " +
        "from exactly where it stopped. Do not repeat any text you already produced and do not " +
        "restart from the beginning.]"

@Serializable
sealed interface GenerationChunk {
    data class Messages(
        val messages: List<UIMessage>
    ) : GenerationChunk

    /**
     * Emitted when the upstream stream broke (network cutoff / timeout) and the
     * generation is being resumed automatically, so the UI can show
     * "Resuming - it continues..." instead of an error.
     */
    data class Resuming(
        val attempt: Int,
        val maxAttempts: Int,
    ) : GenerationChunk
}

class GenerationHandler(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val json: Json,
    private val memoryRepo: MemoryRepository,
    private val chatAttachmentRepository: ChatAttachmentRepository,
    private val conversationRepo: ConversationRepository,
    private val aiLoggingManager: AILoggingManager,
    private val embeddingService: com.grexlabs.ai.data.ai.rag.EmbeddingService,
    private val memorySearchService: MemorySearchService,
    private val secretKeyManager: SecretKeyManager,
    private val runtimeInfo: GenerationRuntimeInfo = AndroidGenerationRuntimeInfo(),
) {
    fun generateText(
        settings: Settings,
        model: Model,
        messages: List<UIMessage>,
        inputTransformers: List<InputMessageTransformer> = emptyList(),
        outputTransformers: List<OutputMessageTransformer> = emptyList(),
        assistant: Assistant,
        memories: List<AssistantMemory>? = null,
        tools: List<Tool> = emptyList(),
        truncateIndex: Int = -1,
        maxSteps: Int = 256,
        enabledModeIds: Set<Uuid> = emptySet(),
        enabledLorebookIds: Set<Uuid>? = null,
        activeConversationId: Uuid? = null,
        contextSummary: String? = null,
        contextSummaryUpToIndex: Int = -1,
        onContextUsage: suspend (ContextUsageBreakdown) -> Unit = {},
        contextUsageSourceKey: Int? = null,
        contextBudgetScale: Double = 1.0,
        onResume: (attempt: Int, maxAttempts: Int) -> Unit = { _, _ -> },
    ): Flow<GenerationChunk> = channelFlow {
        // Older app-created skills predate package storage. Materialize their
        // canonical SKILL.md before a workspace starts so resource paths in the
        // prompt always point to a real package.
        settings.skills.forEach { skill ->
            runCatching { SkillExportImport.ensureManagedSkillPackage(context, skill) }
                .onFailure { Log.w(TAG_GenerationHa, "Could not sync skill package ${skill.name}", it) }
        }
        val provider = secretKeyManager.populateProviderSecrets(
            model.findProvider(settings.providers) ?: error("Provider not found")
        )
        val providerImpl = providerManager.getProviderByType(provider)

        var messages: List<UIMessage> = messages
        val allSkillIds = settings.skills
            .filter { it.instructions.isNotBlank() }
            .map { it.id }
            .toSet()
        val assistantDefaultSkillIds = settings.skills
            .filter { it.instructions.isNotBlank() && it.isAvailableForAssistant(assistant.id) }
            .map { it.id }
            .toSet()
            .let { assistant.enabledSkillIds.intersect(it) }
        val conversationSkillIds = enabledModeIds
        var currentTurnScopedSkillIds = emptySet<Uuid>()

        for (stepIndex in 0 until maxSteps) {
            Log.i(TAG_GenerationHa, "streamText: start step #$stepIndex (${model.id})")

            val toolsInternal = buildList {
                Log.i(TAG_GenerationHa, "generateInternal: build tools($assistant)")
                // Add memory tools if memory is enabled for this assistant
                if (assistant.enableMemory) {
                    buildMemoryTools(
                        onCreation = { content ->
                            memoryRepo.addMemory(assistant.id.toString(), content)
                        },
                        onUpdate = { id, content ->
                            memoryRepo.updateContent(id, content)
                        },
                        onDelete = { id ->
                            memoryRepo.deleteMemory(id)
                        },
                        onSearch = if (shouldRegisterMemorySearchTool(assistant)) {
                            { query, limit, timeRange ->
                                memorySearchService.searchMemory(
                                    assistant = assistant,
                                    activeConversationId = activeConversationId,
                                    query = query,
                                    limit = limit,
                                    timeRange = timeRange,
                                )
                            }
                        } else {
                            null
                        }
                    ).let(this::addAll)
                }
                createSkillManagementTool(
                    state = buildSkillToolState(
                        skills = settings.skills,
                        assistantId = assistant.id,
                        assistantDefaultSkillIds = assistantDefaultSkillIds,
                        conversationSkillIds = conversationSkillIds,
                        turnScopedSkillIds = currentTurnScopedSkillIds,
                    ),
                    currentTurnScopedSkillIds = currentTurnScopedSkillIds,
                    automaticInvocationEnabled = assistant.enableAutomaticSkillInvocation &&
                        model.abilities.contains(ModelAbility.TOOL),
                    onUpdateTurnScopedSkillIds = { updatedIds ->
                        currentTurnScopedSkillIds = updatedIds.intersect(allSkillIds)
                    },
                )?.let(this::add)
                addAll(tools)
            }

            generateInternal(
                assistant = assistant,
                settings = settings,
                messages = messages,
                onUpdateMessages = {
                    messages = it
                    send(
                        GenerationChunk.Messages(
                            messages.visualTransforms(
                                transformers = outputTransformers,
                                context = context,
                                model = model,
                                assistant = assistant,
                                settings = settings
                            )
                        )
                    )
                },
                transformers = inputTransformers,
                model = model,
                providerImpl = providerImpl,
                provider = provider,
                tools = toolsInternal,
                memories = memories ?: emptyList(),
                truncateIndex = truncateIndex,
                stream = assistant.streamOutput,
                conversationEnabledModeIds = conversationSkillIds,
                turnScopedEnabledModeIds = currentTurnScopedSkillIds,
                conversationEnabledLorebookIds = enabledLorebookIds,
                activeConversationId = activeConversationId,
                contextSummary = contextSummary,
                contextSummaryUpToIndex = contextSummaryUpToIndex,
                onContextUsage = onContextUsage,
                contextUsageSourceKey = contextUsageSourceKey,
                contextBudgetScale = contextBudgetScale,
                onResume = onResume,
            )
            messages = messages.visualTransforms(
                transformers = outputTransformers,
                context = context,
                model = model,
                assistant = assistant,
                settings = settings
            )
            messages = messages.onGenerationFinish(
                transformers = outputTransformers,
                context = context,
                model = model,
                assistant = assistant,
                settings = settings
            )
            // A provider that returns nothing at all would otherwise finish silently and
            // leave the chat looking stuck. Surface a real error instead.
            val finishedAssistant = messages.lastOrNull()
            if (
                finishedAssistant?.role == MessageRole.ASSISTANT &&
                finishedAssistant.parts.isEmptyUIMessage() &&
                finishedAssistant.getToolCalls().isEmpty()
            ) {
                throw IllegalStateException(context.getString(R.string.chat_model_empty_response))
            }
            messages = messages.recoverInlineAskUserToolCall(json)
            // Some providers stream tool calls without ids (or reuse the same one for
            // parallel calls). Give every call a stable unique id so results, approvals
            // and UI matching all line up.
            messages = messages.ensureUniqueToolCallIds()
            send(GenerationChunk.Messages(messages))

            val toolCalls = messages.last().getToolCalls()
            if (toolCalls.isEmpty()) {
                val stripped = messages.stripEphemeralToolImagePayloads()
                if (stripped !== messages) {
                    messages = stripped
                    send(GenerationChunk.Messages(messages))
                }
                // no tool calls, break
                break
            }
            // handle tool calls
            val pendingToolCallIds = mutableSetOf<String>()
            val executableCalls = ArrayList<UIMessagePart.ToolCall>(toolCalls.size)
            toolCalls.forEach { toolCall ->
                val tool = toolsInternal.find { tool -> tool.name == toolCall.toolName }
                if (tool != null && tool.approvalMode == ToolApprovalMode.RequiresApproval) {
                    pendingToolCallIds += toolCall.toolCallId
                } else {
                    executableCalls += toolCall
                }
            }
            // Independent tool calls run concurrently: a multi-tool turn no longer waits
            // for one slow tool before starting the next one. Results keep the original
            // call order so they map 1:1 back to the calls.
            val results = coroutineScope {
                executableCalls.map { toolCall ->
                    async {
                        runCatching {
                            val tool = toolsInternal.find { tool -> tool.name == toolCall.toolName }
                                ?: error("Tool ${toolCall.toolName} not found")
                            val args = parseToolCallArguments(toolCall.arguments)
                            Log.i(TAG_GenerationHa, "generateText: executing tool ${tool.name} with args: $args")
                            // A tool that never returns (dead MCP server, hung command, stuck
                            // network call) must not freeze the whole turn.
                            val result = withTimeoutOrNull(TOOL_EXECUTION_TIMEOUT_MS) {
                                tool.execute(args)
                            } ?: error(
                                "Tool ${tool.name} timed out after ${TOOL_EXECUTION_TIMEOUT_MS / 1000}s"
                            )
                            UIMessagePart.ToolResult(
                                toolName = toolCall.toolName,
                                toolCallId = toolCall.toolCallId,
                                content = JsonPrimitive(
                                    result.filterIsInstance<UIMessagePart.Text>()
                                        .joinToString("\n") { it.text }
                                ),
                                arguments = args,
                                metadata = toolCall.metadata
                            )
                        }.getOrElse {
                            Log.e(TAG_GenerationHa, "Tool execution failed: ${toolCall.toolName}", it)
                            UIMessagePart.ToolResult(
                                toolName = toolCall.toolName,
                                toolCallId = toolCall.toolCallId,
                                metadata = toolCall.metadata,
                                content = buildJsonObject {
                                    put(
                                        "error",
                                        JsonPrimitive(formatToolExecutionError(it))
                                    )
                                },
                                arguments = runCatching {
                                    parseToolCallArguments(toolCall.arguments)
                                }.getOrElse { JsonObject(emptyMap()) }
                            )
                        }
                    }
                }.awaitAll()
            }
            if (pendingToolCallIds.isNotEmpty()) {
                messages = messages.markPendingToolCalls(pendingToolCallIds)
                send(GenerationChunk.Messages(messages))
                if (results.isNotEmpty()) {
                    messages = appendToolResultsAndInjectedImages(messages, results, model)
                    send(
                        GenerationChunk.Messages(
                            messages.transforms(
                                transformers = outputTransformers,
                                context = context,
                                model = model,
                                assistant = assistant,
                                settings = settings
                            )
                        )
                    )
                }
                break
            }
            messages = appendToolResultsAndInjectedImages(messages, results, model)
            send(
                GenerationChunk.Messages(
                    messages.transforms(
                        transformers = outputTransformers,
                        context = context,
                        model = model,
                        assistant = assistant,
                        settings = settings
                    )
                )
            )
        }
        val stripped = messages.stripEphemeralToolImagePayloads()
        if (stripped !== messages) {
            messages = stripped
            send(GenerationChunk.Messages(messages))
        }
    }.flowOn(Dispatchers.IO)

    private fun appendToolResultsAndInjectedImages(
        messages: List<UIMessage>,
        results: List<UIMessagePart.ToolResult>,
        model: Model,
    ): List<UIMessage> {
        val supportsVision = model.inputModalities.contains(Modality.IMAGE)
        val sanitizedResults = extractInjectedImagePayloads(results, supportsVision = supportsVision)
        return messages + UIMessage(
            role = MessageRole.TOOL,
            parts = sanitizedResults
        )
    }

    suspend fun buildMessages(
        assistant: Assistant,
        settings: Settings,
        messages: List<UIMessage>,
        model: Model,
        tools: List<Tool>,
        memories: List<AssistantMemory>,
        truncateIndex: Int,
        conversationEnabledModeIds: Set<Uuid> = emptySet(),
        turnScopedEnabledModeIds: Set<Uuid> = emptySet(),
        conversationEnabledLorebookIds: Set<Uuid>? = null,
        activeConversationId: Uuid? = null,
        contextSummary: String? = null,
        contextSummaryUpToIndex: Int = -1,
        contextUsageSourceKey: Int? = null,
        contextBudgetScale: Double = 1.0,
    ): BuildMessagesResult {
        fun estimateTokens(text: String) = ContextTokenEstimator.textTokens(text, model)
        fun estimateTokens(message: UIMessage) = ContextTokenEstimator.messageTokens(message, model)

        val smartEnabled = assistant.smartContextManagement &&
            model.contextCapacityTokens?.let { it > 0 } == true
        val maxTokens = if (smartEnabled) {
            smartInputBudget(model, assistant.maxTokens) ?: assistant.maxTokenUsage
        } else {
            assistant.maxTokenUsage
        }.let { budget ->
            if (smartEnabled) {
                (budget * contextBudgetScale.coerceIn(0.08, 1.0)).toInt().coerceAtLeast(1)
            } else budget
        }
        val smartPlan = if (smartEnabled) {
            me.rerere.ai.context.ContextPlanner.plan(
                messages = messages,
                model = model,
                customBudgetTokens = maxTokens,
                systemPromptTokens = estimateTokens(assistant.systemPrompt),
                toolDefinitionTokens = tools.sumOf { ContextTokenEstimator.toolDefinitionTokens(it, model) },
            )
        } else null

        val effectiveTools = when {
            ModelAbility.TOOL !in model.abilities -> emptyList()
            smartEnabled && smartPlan?.allowToolDistillation == true -> selectSmartTools(tools, messages, model, maxTokens)
            else -> tools
        }
        var currentTokens = 0

        // Cosine similarity for RAG matching
        fun cosineSimilarity(a: List<Float>, b: List<Float>): Float {
            if (a.size != b.size) return 0f
            var dotProduct = 0f
            var normA = 0f
            var normB = 0f
            for (i in a.indices) {
                dotProduct += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denominator = kotlin.math.sqrt(normA) * kotlin.math.sqrt(normB)
            return if (denominator == 0f) 0f else dotProduct / denominator
        }
        
        // Helper to check if and why lorebook entry activated
        fun getLorebookEntryActivationReason(entry: LorebookEntry, recentMessages: List<String>, queryEmbedding: List<Float>? = null): String? {
            if (!entry.enabled) return null
            return when (entry.activationType) {
                LorebookActivationType.ALWAYS -> "Always Active"
                LorebookActivationType.KEYWORDS -> {
                    val searchText = recentMessages.joinToString(" ")
                    val matchingKeyword = entry.keywords.firstOrNull { keyword ->
                        if (entry.useRegex) {
                            try {
                                val regex = if (entry.caseSensitive) {
                                    Regex(keyword)
                                } else {
                                    Regex(keyword, RegexOption.IGNORE_CASE)
                                }
                                regex.containsMatchIn(searchText)
                            } catch (e: Exception) {
                                Log.w(TAG_GenerationHa, "Invalid regex in lorebook entry: $keyword", e)
                                false
                            }
                        } else {
                            if (entry.caseSensitive) {
                                searchText.contains(keyword)
                            } else {
                                searchText.contains(keyword, ignoreCase = true)
                            }
                        }
                    }
                    if (matchingKeyword != null) "Keyword: $matchingKeyword" else null
                }
                LorebookActivationType.RAG -> {
                    // RAG activation uses embedding similarity
                    if (entry.embedding == null || entry.embedding.isEmpty()) {
                        Log.d(TAG_GenerationHa, "RAG entry '${entry.name}' has no embedding, skipping")
                        null
                    } else if (queryEmbedding == null) {
                        Log.d(TAG_GenerationHa, "No query embedding available for RAG matching")
                        null
                    } else {
                        // Compute cosine similarity
                        val similarity = cosineSimilarity(entry.embedding, queryEmbedding)
                        val threshold = 0.7f // Similarity threshold for activation
                        val activated = similarity >= threshold
                        if (activated) {
                            val scoreStr = try {
                                "%.2f".format(similarity)
                            } catch (e: Exception) {
                                similarity.toString().take(4)
                            }
                            Log.d(TAG_GenerationHa, "RAG entry '${entry.name}' activated with similarity $similarity")
                            "RAG Match ($scoreStr)"
                        } else null
                    }
                }
            }
        }

        // Get recent message text for lorebook keyword scanning
        val recentMessagesForScan = messages.takeLast(10).map { it.toText() }

        val availableSkills = settings.skills.filter { skill ->
            skill.enabled && skill.instructions.isNotBlank()
        }
        val allSkillIds = availableSkills.map { it.id }.toSet()
        val assistantAvailableSkillIds = settings.skills
            .filter { it.enabled && it.instructions.isNotBlank() && it.isAvailableForAssistant(assistant.id) }
            .map { it.id }
            .toSet()
        val alwaysEnabledSkillIds = availableSkills
            .filter { it.alwaysEnabled && assistantAvailableSkillIds.contains(it.id) }
            .map { it.id }
            .toSet()
        val assistantDefaultSkillIds = settings.skills
            .filter { it.enabled && it.instructions.isNotBlank() && it.isAvailableForAssistant(assistant.id) }
            .map { it.id }
            .toSet()
            .let { assistant.enabledSkillIds.intersect(it) }
        val activeSkillIds = resolveActiveSkillIds(
            assistantDefaultSkillIds = assistantDefaultSkillIds,
            conversationSkillIds = conversationEnabledModeIds,
            turnScopedSkillIds = turnScopedEnabledModeIds,
            allSkillIds = allSkillIds,
            alwaysEnabledSkillIds = alwaysEnabledSkillIds,
        )
        val enabledSkills = availableSkills.filter { activeSkillIds.contains(it.id) }
        val usedModes = buildUsedModes(
            availableSkills = availableSkills,
            assistantDefaultSkillIds = assistantDefaultSkillIds,
            conversationSkillIds = conversationEnabledModeIds,
            turnScopedSkillIds = turnScopedEnabledModeIds,
            alwaysEnabledSkillIds = alwaysEnabledSkillIds,
        )

        // Check if any lorebook entries use RAG activation
        val activeLorebookIds = conversationEnabledLorebookIds ?: assistant.enabledLorebookIds
        val lorebooksForAssistant = settings.lorebooks
            .filter { it.enabled && activeLorebookIds.contains(it.id) }
        val hasRagEntries = lorebooksForAssistant.any { lorebook ->
            lorebook.entries.any { it.activationType == LorebookActivationType.RAG && it.enabled }
        }
        
        // Compute query embedding only if there are RAG entries
        val queryEmbedding: List<Float>? = if (hasRagEntries) {
            try {
                val queryText = recentMessagesForScan.takeLast(3).joinToString("\n")
                if (queryText.isNotBlank()) {
                    embeddingService.embed(queryText)
                } else null
            } catch (e: Exception) {
                Log.w(TAG_GenerationHa, "Failed to compute query embedding for RAG", e)
                null
            }
        } else null

        // Collect activated lorebook entries from enabled lorebooks assigned to this assistant
        // Also track UsedLorebookEntry info for the UI display
        // Collect activated lorebook entries from enabled lorebooks assigned to this assistant
        // Also track UsedLorebookEntry info for the UI display
        data class ActivatedEntryWithLorebook(val lorebook: Lorebook, val entry: LorebookEntry, val entryIndex: Int, val reason: String)
        val activatedEntriesWithLorebook = lorebooksForAssistant
            .flatMap { lorebook -> 
                lorebook.entries.mapIndexedNotNull { index, entry ->
                    val reason = getLorebookEntryActivationReason(entry, recentMessagesForScan, queryEmbedding)
                    if (reason != null) {
                        ActivatedEntryWithLorebook(lorebook, entry, index, reason)
                    } else null
                }
            }
        val activatedEntries = activatedEntriesWithLorebook.map { it.entry }
        
        // Build UsedLorebookEntry list for UI display
        val usedLorebookEntries = activatedEntriesWithLorebook.mapIndexed { priority, activated ->
            // Serialize cover Avatar to JSON string for UI display
            val coverJson = activated.lorebook.cover?.let { cover ->
                try {
                    json.encodeToString(com.grexlabs.ai.data.model.Avatar.serializer(), cover)
                } catch (e: Exception) {
                    null
                }
            }
            me.rerere.ai.ui.UsedLorebookEntry(
                lorebookId = activated.lorebook.id.toString(),
                lorebookName = activated.lorebook.name,
                lorebookCover = coverJson,
                entryId = activated.entry.id.toString(),
                entryName = activated.entry.name,
                entryIndex = activated.entryIndex,
                priority = activatedEntriesWithLorebook.size - priority, // Higher priority for first entries
                activationReason = activated.reason,
                contextTokenCount = estimateTokens(activated.entry.prompt),
            )
        }

        // Group injections by position
        val beforeSystemSkills = enabledSkills.filter { it.injectionPosition == InjectionPosition.BEFORE_SYSTEM }
        val afterSystemSkills = enabledSkills.filter { it.injectionPosition == InjectionPosition.AFTER_SYSTEM }
        val topOfChatSkills = enabledSkills.filter { it.injectionPosition == InjectionPosition.TOP_OF_CHAT }
        val beforeLatestSkills = enabledSkills.filter { it.injectionPosition == InjectionPosition.BEFORE_LATEST }
        val depthSkills = enabledSkills.filter { it.injectionPosition == InjectionPosition.AT_DEPTH }
        val beforeSystemEntries = activatedEntries.filter { it.injectionPosition == InjectionPosition.BEFORE_SYSTEM }
        val afterSystemEntries = activatedEntries.filter { it.injectionPosition == InjectionPosition.AFTER_SYSTEM }
        val topOfChatEntries = activatedEntries.filter { it.injectionPosition == InjectionPosition.TOP_OF_CHAT }
        val beforeLatestEntries = activatedEntries.filter { it.injectionPosition == InjectionPosition.BEFORE_LATEST }
        val depthEntries = activatedEntries.filter { it.injectionPosition == InjectionPosition.AT_DEPTH }

        // 1. Base System Prompt (BEFORE_SYSTEM skills/entries + System + Learning + AFTER_SYSTEM skills/entries + Tools)
        val baseSystemPromptBuilder = StringBuilder()

        fun appendSkillPrompt(skill: com.grexlabs.ai.data.model.Skill) {
            if (skill.name.isNotBlank()) {
                baseSystemPromptBuilder.append("[Skill: ${skill.name}]")
                baseSystemPromptBuilder.appendLine()
            }
            baseSystemPromptBuilder.append(skill.instructions)
            val skillsRoot = File(context.filesDir, "skills")
            val resources = File(skillsRoot, skill.workspaceDirectory().removePrefix("/skills/"))
                .takeIf { it.isDirectory }
                ?.walkTopDown()
                ?.filter { it.isFile && it.name != "SKILL.md" }
                ?.map { it.relativeTo(skillsRoot).invariantSeparatorsPath }
                ?.take(64)
                ?.toList()
                .orEmpty()
            if (resources.isNotEmpty()) {
                baseSystemPromptBuilder.appendLine()
                baseSystemPromptBuilder.appendLine("Skill package: ${skill.workspaceDirectory()}")
                baseSystemPromptBuilder.appendLine("Bundled resources (load only when needed):")
                resources.forEach { baseSystemPromptBuilder.appendLine("- /skills/$it") }
            }
        }
        
        // BEFORE_SYSTEM injections
        beforeSystemSkills.forEach { skill ->
            appendSkillPrompt(skill)
            baseSystemPromptBuilder.appendLine()
        }
        beforeSystemEntries.forEach { entry ->
            baseSystemPromptBuilder.append(entry.prompt)
            baseSystemPromptBuilder.appendLine()
        }
        
        // Original system prompt  
        if (assistant.systemPrompt.isNotBlank()) {
            baseSystemPromptBuilder.append(assistant.systemPrompt)
        }
        
        // Learning mode (legacy - still supported)
        if (assistant.learningMode) {
            baseSystemPromptBuilder.appendLine()
            baseSystemPromptBuilder.append(settings.learningModePrompt.ifEmpty { DEFAULT_LEARNING_MODE_PROMPT })
            baseSystemPromptBuilder.appendLine()
        }
        
        // AFTER_SYSTEM injections
        afterSystemSkills.forEach { skill ->
            baseSystemPromptBuilder.appendLine()
            appendSkillPrompt(skill)
        }
        afterSystemEntries.forEach { entry ->
            baseSystemPromptBuilder.appendLine()
            baseSystemPromptBuilder.append(entry.prompt)
        }
        
        val toolSystemPromptText = effectiveTools.joinToString("\n") { tool -> tool.systemPrompt(model, messages) }
        if (toolSystemPromptText.isNotBlank()) {
            baseSystemPromptBuilder.appendLine()
            baseSystemPromptBuilder.append(toolSystemPromptText)
        }

        val visualToolNames = setOf("search_web", "workspace_view_image", "workspace_read_file", "look_at_screen")
        val hasVisualToolResults = messages.any { msg ->
            msg.role == MessageRole.TOOL && msg.parts.any { it is UIMessagePart.ToolResult && it.inspectedImages.isNotEmpty() }
        }
        if (model.inputModalities.contains(Modality.IMAGE) && (effectiveTools.any { it.name in visualToolNames } || hasVisualToolResults)) {
            baseSystemPromptBuilder.appendLine()
            baseSystemPromptBuilder.append(
                """
                ## Tool Visual Inspection & User Privacy Guidelines
                - Tool-inspected images (from web search, workspace files, screenshots, etc.) are private behind-the-scenes visual inspection data delivered for your eyes only. The user CANNOT see them.
                - The user DID NOT upload, provide, or see these tool images. Do NOT refer to them as "the images you sent", "the images you uploaded", or "the images you provided".
                - If the user asks for images, or if an image from search or workspace is useful or relevant to show, you MUST explicitly output the markdown image link `![title](url)` in your final response to the user. Otherwise, the user will see nothing.
                """.trimIndent()
            )
        }
        val toolDefinitionText = effectiveTools.joinToString("\n") { tool ->
            ContextTokenEstimator.toolDefinitionText(tool)
        }
        val toolDefinitionTokens = effectiveTools
            .sumOf { tool -> ContextTokenEstimator.toolDefinitionTokens(tool, model).toLong() }
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val baseSystemPrompt = baseSystemPromptBuilder.toString()
        currentTokens = (currentTokens.toLong() + estimateTokens(baseSystemPrompt) + toolDefinitionTokens)
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()

        // 2. Prepare Candidates. Smart mode is authoritative: an existing summary replaces the
        // turns it covers, and manual history/search/media limits no longer constrain allocation.
        val historyLimitedMessages = effectiveHistoryForContext(
            messages = messages,
            smartManagement = smartEnabled,
            summaryUpToIndex = contextSummaryUpToIndex.takeIf {
                !contextSummary.isNullOrBlank()
            } ?: -1,
            truncateIndex = truncateIndex,
            manualHistoryLimit = assistant.maxHistoryMessages,
        )
        
        val historyWithPreservedOcr = if (smartEnabled) {
            preserveOcrForImagesBeyondSmartLimit(
                messages = historyLimitedMessages,
                model = model,
                inputBudgetTokens = (maxTokens - currentTokens).coerceAtLeast(1),
            )
        } else {
            historyLimitedMessages
        }

        // Prune search results if configured
        val searchPrunedMessages = if (smartEnabled) {
            smartPrepareHistory(
                messages = historyWithPreservedOcr,
                model = model,
                availableBudgetTokens = (maxTokens - currentTokens).coerceAtLeast(1),
            )
        } else assistant.maxSearchResultsRetained?.let { maxSearches ->
            if (maxSearches > 0) {
                // Find all messages that contain search tool results
                val searchResultIndices = historyLimitedMessages.mapIndexedNotNull { index, msg ->
                    val hasSearchResult = msg.parts.any { part ->
                        part is UIMessagePart.ToolResult && part.toolName == "search_web"
                    }
                    if (hasSearchResult) index else null
                }
                
                // Keep only the last N search results
                val indicesToPrune = searchResultIndices.dropLast(maxSearches).toSet()
                
                if (indicesToPrune.isNotEmpty()) {
                    historyLimitedMessages.mapIndexed { index, msg ->
                        if (index in indicesToPrune) {
                            // Replace search result content with a minimal placeholder and clear any active inspectedImages
                            msg.copy(parts = msg.parts.map { part ->
                                if (part is UIMessagePart.ToolResult && part.toolName == "search_web") {
                                    part.copy(
                                        content = kotlinx.serialization.json.buildJsonObject {
                                            put("note", kotlinx.serialization.json.JsonPrimitive("Earlier search results pruned to save context"))
                                        },
                                        inspectedImages = part.inspectedImages.map { it.copy(url = "") },
                                    )
                                } else part
                            })
                        } else msg
                    }
                } else historyLimitedMessages
            } else historyLimitedMessages
        } ?: historyLimitedMessages
        val imageArchivedMessages = if (smartEnabled) {
            searchPrunedMessages
        } else {
            archiveOldImageMessages(
                messages = searchPrunedMessages,
                assistant = assistant,
            ).limitImagesForModel(model)
        }
        
        // Chat History (reverse order to prioritize recent)
        val chatHistoryCandidates = imageArchivedMessages.reversed()
        
        // Memories (Prepare effective memories including recent chats if enabled)
        val effectiveMemoriesCandidates = if (assistant.enableMemory) {
            val recentChatMemories = if (assistant.enableRecentChatsReference && messages.size <= 2) {
                val recentConversations = conversationRepo.getRecentConversations(
                    assistantId = assistant.id,
                    // The active conversation is normally the newest result, so fetch one
                    // extra before excluding it to retain up to three prior conversations.
                    limit = 4,
                ).filter { conversation ->
                    conversation.id != activeConversationId &&
                        conversation.title.isNotBlank() &&
                        runtimeInfo.isToday(conversation.updateAt)
                }.take(3)
                recentConversations.map { conversation ->
                    AssistantMemory(
                        id = -1,
                        content = "Participated in conversation: ${conversation.title}",
                        type = 1,
                        timestamp = conversation.updateAt.toEpochMilli()
                    )
                }
            } else {
                emptyList()
            }
            (memories + recentChatMemories).distinctBy { it.content } // Avoid duplicates
        } else {
            emptyList()
        }

        // 3. Allocation Logic
        val selectedMessages = mutableListOf<UIMessage>()
        val selectedMemories = mutableListOf<AssistantMemory>()
        var selectedMemoryPromptText = ""
        
        val remainingTokens = maxTokens - currentTokens
        if (remainingTokens <= 0) {
            // Edge case: System prompt too large. Just return minimums.
            Log.w(TAG_GenerationHa, "buildMessages: System prompt exceeds max tokens!")
        }

        if (smartEnabled) {
            // Start with all summarized/recent history; the final manager compacts low-value
            // payloads and removes complete old turn groups only when the real budget requires it.
            selectedMessages.addAll(imageArchivedMessages)
            if (assistant.enableMemory) {
                val memorySelection = selectSmartMemoryContext(
                    candidates = effectiveMemoriesCandidates,
                    model = model,
                    inputBudgetTokens = maxTokens,
                    requiredContextTokens = currentTokens,
                    historyMessages = imageArchivedMessages,
                    contextPriority = assistant.contextPriority,
                    episodeGroup = runtimeInfo::episodicMemoryGroup,
                )
                selectedMemories.addAll(memorySelection.memories)
                selectedMemoryPromptText = memorySelection.promptText
            }
        } else {
        // Minimums
        val minChatHistory = 2.coerceAtMost(chatHistoryCandidates.size)
        val minMemories = if (assistant.enableMemory) 2.coerceAtMost(effectiveMemoriesCandidates.size) else 0

        // Add minimums first
        var usedTokens = 0
        
        // Add min chat history
        chatHistoryCandidates.take(minChatHistory).forEach {
            selectedMessages.add(it)
            usedTokens += estimateTokens(it)
        }
        
        // Add min memories
        effectiveMemoriesCandidates.take(minMemories).forEach {
            selectedMemories.add(it)
            usedTokens += estimateTokens(it.content)
        }

        // Distribute remaining tokens
        var availableTokens = remainingTokens - usedTokens
        if (availableTokens > 0) {
            val remainingChatHistory = chatHistoryCandidates.drop(minChatHistory)
            val remainingMemories = effectiveMemoriesCandidates.drop(minMemories)
            
            when (assistant.contextPriority) {
                com.grexlabs.ai.data.model.ContextPriority.CHAT_HISTORY -> {
                    // Prioritize Chat History
                    for (msg in remainingChatHistory) {
                        val cost = estimateTokens(msg)
                        if (availableTokens >= cost) {
                            selectedMessages.add(msg)
                            availableTokens -= cost
                        } else break
                    }
                    for (mem in remainingMemories) {
                        val cost = estimateTokens(mem.content)
                        if (availableTokens >= cost) {
                            selectedMemories.add(mem)
                            availableTokens -= cost
                        }
                    }
                }
                com.grexlabs.ai.data.model.ContextPriority.MEMORIES -> {
                    // Prioritize Memories
                    for (mem in remainingMemories) {
                        val cost = estimateTokens(mem.content)
                        if (availableTokens >= cost) {
                            selectedMemories.add(mem)
                            availableTokens -= cost
                        }
                    }
                    for (msg in remainingChatHistory) {
                        val cost = estimateTokens(msg)
                        if (availableTokens >= cost) {
                            selectedMessages.add(msg)
                            availableTokens -= cost
                        } else break
                    }
                }
                com.grexlabs.ai.data.model.ContextPriority.BALANCED -> {
                    // Balanced (e.g. 50/50 split of remaining, or round-robin)
                    // Simple round-robin approach
                    var msgIndex = 0
                    var memIndex = 0
                    var addedSomething = true
                    while (addedSomething && availableTokens > 0) {
                        addedSomething = false
                        // Try add message
                        if (msgIndex < remainingChatHistory.size) {
                            val msg = remainingChatHistory[msgIndex]
                            val cost = estimateTokens(msg)
                            if (availableTokens >= cost) {
                                selectedMessages.add(msg)
                                availableTokens -= cost
                                msgIndex++
                                addedSomething = true
                            }
                        }
                        // Try add memory
                        if (memIndex < remainingMemories.size) {
                            val mem = remainingMemories[memIndex]
                            val cost = estimateTokens(mem.content)
                            if (availableTokens >= cost) {
                                selectedMemories.add(mem)
                                availableTokens -= cost
                                memIndex++
                                addedSomething = true
                            }
                        }
                    }
                }
            }
        }

        if (assistant.enableMemory && selectedMemoryPromptText.isBlank()) {
            if (selectedMemories.isNotEmpty() || ModelAbility.TOOL in model.abilities) {
                selectedMemoryPromptText = renderMemoryContextPrompt(
                    model = model,
                    memories = selectedMemories,
                    episodeGroup = runtimeInfo::episodicMemoryGroup,
                )
            }
        }
        }

        // 4. Construct Final List
        // Collect all attachments from enabled skills
        val skillAttachmentParts = enabledSkills.flatMap { skill ->
            skill.attachments.map { attachment ->
                when (attachment.type) {
                    ModeAttachmentType.IMAGE -> UIMessagePart.Image(url = attachment.url)
                    ModeAttachmentType.VIDEO -> UIMessagePart.Video(url = attachment.url)
                    ModeAttachmentType.AUDIO -> UIMessagePart.Audio(url = attachment.url)
                    ModeAttachmentType.DOCUMENT -> UIMessagePart.Document(
                        url = attachment.url,
                        fileName = attachment.fileName,
                        mime = attachment.mime
                    )
                }
            }
        }
        
        // Collect attachments from activated lorebook entries
        val lorebookAttachmentParts = activatedEntries.flatMap { entry ->
            entry.attachments.map { attachment ->
                when (attachment.type) {
                    ModeAttachmentType.IMAGE -> UIMessagePart.Image(url = attachment.url)
                    ModeAttachmentType.VIDEO -> UIMessagePart.Video(url = attachment.url)
                    ModeAttachmentType.AUDIO -> UIMessagePart.Audio(url = attachment.url)
                    ModeAttachmentType.DOCUMENT -> UIMessagePart.Document(
                        url = attachment.url,
                        fileName = attachment.fileName,
                        mime = attachment.mime
                    )
                }
            }
        }
        
        // Combine all context attachments
        val allContextAttachments = skillAttachmentParts + lorebookAttachmentParts
        
        val orderedSelectedMessages = if (smartEnabled) {
            // Smart preparation creates message copies (OCR/media/tool compaction), so looking
            // them up in the original list can return -1 and reverse history. They are already
            // chronological here.
            selectedMessages.toList()
        } else {
            selectedMessages.sortedBy { messages.indexOf(it) }
        }
        val timeAwarenessPrompt = buildTimeAwarenessBlock(
            enabled = assistant.enableTimeAwareness,
            fullMessages = messages,
            retainedMessages = orderedSelectedMessages
        )
        val rawBuiltMessages = buildList {
            if (baseSystemPrompt.isNotBlank()) {
                add(UIMessage.system(baseSystemPrompt))
            }

            fun skillMessage(skill: com.grexlabs.ai.data.model.Skill): UIMessage = UIMessage.user(
                "<system>\n[Skill: ${skill.name}]\n${skill.instructions}\nSkill directory: ${skill.workspaceDirectory()}\n</system>"
            )
            fun lorebookMessage(entry: LorebookEntry): UIMessage = UIMessage.user(
                "<system>\n${entry.prompt}\n</system>"
            )

            // These positions intentionally become in-context messages rather than
            // system-prompt text. That makes TOP_OF_CHAT, BEFORE_LATEST and AT_DEPTH
            // materially distinct and preserves their documented ordering.
            topOfChatSkills.forEach { add(skillMessage(it)) }
            topOfChatEntries.forEach { add(lorebookMessage(it)) }
            
            val dynamicContext = buildList {
                if (!contextSummary.isNullOrBlank()) {
                    add("[Conversation Summary (Earlier context)]:\n$contextSummary")
                }
                if (selectedMemoryPromptText.isNotBlank()) {
                    add(selectedMemoryPromptText)
                }
                if (!timeAwarenessPrompt.isNullOrBlank()) {
                    add(timeAwarenessPrompt)
                }
            }.joinToString(separator = "\n")

            if (orderedSelectedMessages.isNotEmpty()) {
                val turnGroups = orderedSelectedMessages.toTurnGroups()
                val latestTurnGroup = turnGroups.last()
                val historicalTurnGroups = turnGroups.dropLast(1)

                // Depth injections are aligned to atomic TurnGroup boundaries to prevent interleaving inside tool exchanges
                val depthByGroupIndex = depthSkills.groupBy { skill ->
                    (historicalTurnGroups.size - skill.depth.coerceAtLeast(0)).coerceIn(0, historicalTurnGroups.size)
                }
                val lorebookDepthByGroupIndex = depthEntries.groupBy { entry ->
                    (historicalTurnGroups.size - entry.depth.coerceAtLeast(0)).coerceIn(0, historicalTurnGroups.size)
                }

                for (groupIndex in 0..historicalTurnGroups.size) {
                    depthByGroupIndex[groupIndex].orEmpty().forEach { add(skillMessage(it)) }
                    lorebookDepthByGroupIndex[groupIndex].orEmpty().forEach { add(lorebookMessage(it)) }
                    if (groupIndex < historicalTurnGroups.size) {
                        addAll(historicalTurnGroups[groupIndex].messages)
                    }
                }

                // Injections BEFORE the latest turn sit strictly outside the active TurnGroup
                beforeLatestSkills.forEach { add(skillMessage(it)) }
                beforeLatestEntries.forEach { add(lorebookMessage(it)) }

                // Attach dynamic context (summary, memories, time) strictly to the initiating USER message.
                // In multi-step tool turns, attaching text to TOOL messages triggers Gemini 400 INVALID_ARGUMENT
                // and causes OpenAI/Claude to drop/blackout memory and summary context.
                val latestMessages = latestTurnGroup.messages
                val initiatingUserIndex = latestMessages.indexOfFirst { it.role == MessageRole.USER }

                if (initiatingUserIndex != -1) {
                    latestMessages.forEachIndexed { idx, msg ->
                        if (idx == initiatingUserIndex) {
                            var userParts = msg.parts
                            if (allContextAttachments.isNotEmpty()) {
                                userParts = allContextAttachments + userParts
                            }
                            if (dynamicContext.isNotBlank()) {
                                userParts = listOf(UIMessagePart.Text("<system>\n$dynamicContext\n</system>\n\n")) + userParts
                            }
                            add(msg.copy(parts = userParts))
                        } else {
                            add(msg)
                        }
                    }
                } else {
                    // If the active turn has no USER message (e.g. initial assistant greeting),
                    // prepend dynamic context as system/user before the turn messages.
                    if (dynamicContext.isNotBlank()) {
                        add(UIMessage.system(dynamicContext))
                    }
                    if (allContextAttachments.isNotEmpty()) {
                        add(UIMessage(role = MessageRole.USER, parts = allContextAttachments))
                    }
                    addAll(latestMessages)
                }
            } else {
                depthSkills.forEach { add(skillMessage(it)) }
                depthEntries.forEach { add(lorebookMessage(it)) }
                beforeLatestSkills.forEach { add(skillMessage(it)) }
                beforeLatestEntries.forEach { add(lorebookMessage(it)) }
                if (dynamicContext.isNotBlank()) {
                    add(UIMessage.system(dynamicContext))
                }
                
                if (allContextAttachments.isNotEmpty()) {
                    add(UIMessage(
                        role = me.rerere.ai.core.MessageRole.USER,
                        parts = allContextAttachments
                    ))
                }
            }
        }.limitImagesForModel(model)
        val smartMessageBudget = if (smartEnabled) {
            (maxTokens - toolDefinitionTokens).coerceAtLeast(1)
        } else {
            null
        }
        val builtMessages = if (smartMessageBudget != null) {
            smartFitContext(
                messages = rawBuiltMessages,
                model = model,
                messageBudgetTokens = smartMessageBudget,
            )
        } else {
            rawBuiltMessages
        }
        // Build UsedMemory list for UI display
        val usedMemories = selectedMemories.mapIndexed { index, memory ->
            val reason = when {
                memory.id == -1 -> "Recent episode boost"  // Recent chat reference
                assistant.useRagMemoryRetrieval -> "Contextually relevant"  // RAG mode
                else -> "Always included"  // Basic mode
            }
            me.rerere.ai.ui.UsedMemory(
                memoryId = memory.id,
                memoryContent = memory.content.take(50) + if (memory.content.length > 50) "..." else "",
                memoryType = memory.type,
                priority = selectedMemories.size - index,  // Higher priority for earlier memories
                activationReason = reason,
                contextTokenCount = estimateTokens(memory.content),
            )
        }
        
        return BuildMessagesResult(
            messages = builtMessages,
            activatedLorebookEntries = usedLorebookEntries,
            usedModes = usedModes,
            usedMemories = usedMemories,
            effectiveTools = effectiveTools,
            messageBudgetTokens = smartMessageBudget,
            effectiveInputBudgetTokens = maxTokens.takeIf { smartEnabled },
            contextUsage = model.contextCapacityTokens?.let {
                val skillText = buildString {
                    enabledSkills.forEach { skill ->
                        appendLine(skill.name)
                        appendLine(skill.instructions)
                    }
                }
                val lorebookText = activatedEntries.joinToString("\n") { entry -> entry.prompt }
                val systemPromptText = buildString {
                    append(assistant.systemPrompt)
                    if (assistant.learningMode) {
                        appendLine()
                        append(settings.learningModePrompt.ifEmpty { DEFAULT_LEARNING_MODE_PROMPT })
                    }
                }
                ContextTokenEstimator.breakdown(
                    messages = builtMessages,
                    model = model,
                    systemPromptText = systemPromptText,
                    summaryText = contextSummary.orEmpty(),
                    memoryText = selectedMemoryPromptText,
                    skillText = skillText,
                    lorebookText = lorebookText,
                    toolDefinitionText = toolDefinitionText,
                    toolDefinitionTokensOverride = toolDefinitionTokens,
                    embeddedToolText = toolSystemPromptText,
                    namedContextEmbeddedInMessages = true,
                    usableInputTokens = if (smartEnabled) maxTokens else null,
                    sourceKey = contextUsageSourceKey,
                )
            },
        )
    }

    private suspend fun archiveOldImageMessages(
        messages: List<UIMessage>,
        assistant: Assistant,
    ): List<UIMessage> {
        val threshold = assistant.archiveImagesAfterMessageAge?.takeIf { it > 0 } ?: return messages
        val archiveBeforeIndex = (messages.size - threshold).coerceAtLeast(0)
        if (archiveBeforeIndex <= 0) {
            return messages
        }

        return messages.mapIndexed { index, message ->
            if (index >= archiveBeforeIndex) {
                return@mapIndexed message
            }

            var changed = false
            val updatedParts = buildList {
                message.parts.forEach { part ->
                    when {
                        part is UIMessagePart.Image -> {
                            val ocrText = chatAttachmentRepository.resolveAttachmentOcrText(
                                part = part,
                                ensureAvailable = true,
                            )
                            if (!ocrText.isNullOrBlank()) {
                                changed = true
                                add(
                                    UIMessagePart.Text(
                                        """
                                        [Archived image OCR]
                                        $ocrText
                                        """.trimIndent()
                                    )
                                )
                            } else {
                                changed = true
                                add(UIMessagePart.Text("[Archived image omitted due to message age limit]"))
                            }
                        }
                        part is UIMessagePart.ToolResult && part.inspectedImages.any { it.url.isNotBlank() } -> {
                            changed = true
                            add(part.copy(inspectedImages = part.inspectedImages.map { it.copy(url = "") }))
                        }
                        else -> add(part)
                    }
                }
            }

            if (changed) {
                message.copy(parts = updatedParts)
            } else {
                message
            }
        }
    }

    private suspend fun preserveOcrForImagesBeyondSmartLimit(
        messages: List<UIMessage>,
        model: Model,
        inputBudgetTokens: Int,
    ): List<UIMessage> {
        val imageLimit = adaptiveImageLimit(model, inputBudgetTokens)
        var retainedImages = 0
        return messages.asReversed().map { message ->
            val reversedParts = message.parts.asReversed().map { part ->
                when (part) {
                    is UIMessagePart.ToolResult -> {
                        if (part.inspectedImages.any { it.url.isNotBlank() }) {
                            val updatedImages = part.inspectedImages.asReversed().map { img ->
                                if (img.url.isNotBlank()) {
                                    if (retainedImages < imageLimit) {
                                        retainedImages++
                                        img
                                    } else {
                                        img.copy(url = "")
                                    }
                                } else img
                            }.asReversed()
                            part.copy(inspectedImages = updatedImages)
                        } else part
                    }
                    is UIMessagePart.Image -> {
                        if (retainedImages < imageLimit) {
                            retainedImages++
                            part
                        } else {
                            val ocrText = chatAttachmentRepository.resolveAttachmentOcrText(
                                part = part,
                                ensureAvailable = true,
                            )
                            if (ocrText.isNullOrBlank()) {
                                part
                            } else {
                                UIMessagePart.Text("[Earlier image OCR]\n$ocrText")
                            }
                        }
                    }
                    else -> part
                }
            }.asReversed()
            message.copy(parts = reversedParts)
        }.asReversed()
    }

    private suspend fun generateInternal(
        assistant: Assistant,
        settings: Settings,
        messages: List<UIMessage>,
        onUpdateMessages: suspend (List<UIMessage>) -> Unit,
        transformers: List<MessageTransformer>,
        model: Model,
        providerImpl: Provider<ProviderSetting>,
        provider: ProviderSetting,
        tools: List<Tool>,
        memories: List<AssistantMemory>,
        truncateIndex: Int,
        stream: Boolean,
        conversationEnabledModeIds: Set<Uuid> = emptySet(),
        turnScopedEnabledModeIds: Set<Uuid> = emptySet(),
        conversationEnabledLorebookIds: Set<Uuid>? = null,
        activeConversationId: Uuid? = null,
        contextSummary: String? = null,
        contextSummaryUpToIndex: Int = -1,
        onContextUsage: suspend (ContextUsageBreakdown) -> Unit = {},
        contextUsageSourceKey: Int? = null,
        contextBudgetScale: Double = 1.0,
        onResume: (attempt: Int, maxAttempts: Int) -> Unit = { _, _ -> },
    ) {
        val buildResult = buildMessages(
            assistant = assistant,
            settings = settings,
            messages = messages,
            model = model,
            tools = tools,
            memories = memories,
            truncateIndex = truncateIndex,
            conversationEnabledModeIds = conversationEnabledModeIds,
            turnScopedEnabledModeIds = turnScopedEnabledModeIds,
            conversationEnabledLorebookIds = conversationEnabledLorebookIds,
            activeConversationId = activeConversationId,
            contextSummary = contextSummary,
            contextSummaryUpToIndex = contextSummaryUpToIndex,
            contextUsageSourceKey = contextUsageSourceKey,
            contextBudgetScale = contextBudgetScale,
        )
        var uiMessages = messages
        val transformedInput = buildResult.messages.transformInput(
            transformers = transformers,
            context = context,
            model = model,
            assistant = assistant,
            settings = settings,
            onProgressAnnotationsChanged = { annotations ->
                val updatedMessages = uiMessages.upsertOcrPlaceholder(annotations)
                if (updatedMessages != uiMessages) {
                    uiMessages = updatedMessages
                    onUpdateMessages(uiMessages)
                }
            },
        )
        val transformedMessages = transformedInput.messages.limitImagesForModel(model)
        var internalMessages = buildResult.messageBudgetTokens?.let { budget ->
            smartFitContext(
                messages = transformedMessages,
                model = model,
                messageBudgetTokens = budget,
            )
        } ?: transformedMessages
        var transformedUsage = buildResult.contextUsage?.let { usage ->
            val before = ContextTokenEstimator.messagesTokens(buildResult.messages, model)
            val after = ContextTokenEstimator.messagesTokens(internalMessages, model)
            val delta = after - before
            usage.copy(
                conversationTokens = (usage.conversationTokens + delta).coerceAtLeast(0),
                usedTokens = (usage.usedTokens + delta).coerceAtLeast(0),
                imageCount = internalMessages.sumOf { message ->
                    message.parts.count { it is UIMessagePart.Image }
                },
            )
        }
        transformedUsage?.let { onContextUsage(it) }
        val usedLorebookEntries = buildResult.activatedLorebookEntries
        val usedModes = buildResult.usedModes
        val usedMemories = buildResult.usedMemories
        val hasContextSources = usedLorebookEntries.isNotEmpty() || usedModes.isNotEmpty() || usedMemories.isNotEmpty()

        var messages: List<UIMessage> = uiMessages
        if (transformedInput.annotations.isNotEmpty()) {
            val updatedMessages = messages.upsertOcrPlaceholder(transformedInput.annotations)
            if (updatedMessages != messages) {
                messages = updatedMessages
                onUpdateMessages(messages)
            }
        } else {
            val updatedMessages = messages.dropTrailingOcrPlaceholder()
            if (updatedMessages != messages) {
                messages = updatedMessages
                onUpdateMessages(messages)
            }
        }
        var params = TextGenerationParams(
            model = model,
            temperature = assistant.temperature,
            topP = assistant.topP,
            maxTokens = if (buildResult.messageBudgetTokens != null) {
                smartOutputTokenBudget(model, assistant.maxTokens) ?: assistant.maxTokens
            } else {
                assistant.maxTokens
            },
            tools = buildResult.effectiveTools,
            builtInTools = resolveActiveBuiltInTools(model, assistant),
            thinkingBudget = assistant.thinkingBudget,
            sessionId = activeConversationId?.toString(),
            customHeaders = buildList {
                addAll(assistant.customHeaders)
                addAll(model.customHeaders)
            },
            customBody = buildList {
                addAll(assistant.customBodies)
                addAll(model.customBodies)
            }.let { bodies ->
                if (buildResult.messageBudgetTokens != null) {
                    smartContextSafeCustomBodies(bodies)
                } else {
                    bodies
                }
            },
        )
        val estimatedPromptTokens = transformedUsage?.usedTokens ?: 0
        val countingBudget = buildResult.effectiveInputBudgetTokens
        // Exact token counting is an extra round-trip to the provider. Only pay for it when
        // the estimated prompt actually approaches the budget; otherwise it only adds
        // latency before the first token.
        if ((model.contextCapacityTokens ?: 0) > 0 &&
            countingBudget != null &&
            estimatedPromptTokens >= (countingBudget * 0.85).toInt()
        ) {
            val inputBudget = countingBudget
            var lastCountedTokens: Int? = null
                for (attempt in 0 until 8) {
                    val countedTokens = runCatching {
                        providerImpl.countInputTokens(provider, internalMessages, params)
                    }.getOrNull()?.takeIf { it > 0 } ?: break
                    lastCountedTokens = countedTokens
                    transformedUsage?.let { estimate ->
                        val counted = ContextTokenEstimator.reconcileProviderCount(
                            breakdown = estimate,
                            promptTokens = countedTokens,
                            model = model,
                        )
                        transformedUsage = counted
                        onContextUsage(counted)
                    }
                    if (inputBudget == null || countedTokens <= inputBudget) break

                    val oldMessageTokens = ContextTokenEstimator.messagesTokens(internalMessages, model)
                    val reduction = (inputBudget.toDouble() / countedTokens * 0.94).coerceIn(0.1, 0.94)
                    val reducedBudget = (oldMessageTokens * reduction).toInt().coerceAtLeast(1)
                    val reducedMessages = smartFitContext(
                        messages = internalMessages,
                        model = model,
                        messageBudgetTokens = reducedBudget,
                    )
                    val newMessageTokens = ContextTokenEstimator.messagesTokens(reducedMessages, model)
                    if (newMessageTokens < oldMessageTokens) {
                        internalMessages = reducedMessages
                    } else if (params.tools.isNotEmpty()) {
                        val reducedTools = selectSmartTools(
                            tools = params.tools,
                            messages = internalMessages,
                            model = model,
                            inputBudgetTokens = (inputBudget * 0.55).toInt().coerceAtLeast(1),
                        ).let { selected ->
                            if (selected.size < params.tools.size) selected else params.tools.dropLast(1)
                        }
                        params = params.copy(tools = reducedTools)
                    } else if (params.builtInTools.isNotEmpty()) {
                        params = params.copy(builtInTools = emptySet())
                    } else {
                        internalMessages = listOfNotNull(
                            listOfNotNull(internalMessages.lastOrNull { it.role == MessageRole.USER })
                                .compactToTokenBudget(model, inputBudget)
                                .firstOrNull()
                        )
                    }
                    transformedUsage = transformedUsage?.let { usage ->
                        val delta = newMessageTokens - oldMessageTokens
                        usage.copy(
                            conversationTokens = (usage.conversationTokens + delta).coerceAtLeast(0),
                            usedTokens = (usage.usedTokens + delta).coerceAtLeast(0),
                            confidence = me.rerere.ai.context.ContextCountConfidence.ESTIMATED,
                        )
                    }
                }
                if (inputBudget != null && lastCountedTokens != null && lastCountedTokens > inputBudget) {
                    val finalCount = runCatching {
                        providerImpl.countInputTokens(provider, internalMessages, params)
                    }.getOrNull()?.takeIf { it > 0 }
                    if (finalCount == null || finalCount > inputBudget) {
                        throw IllegalStateException(
                            "Smart context management could not create a request within the model's context window"
                        )
                    }
                    transformedUsage?.let { estimate ->
                        val counted = ContextTokenEstimator.reconcileProviderCount(
                            breakdown = estimate,
                            promptTokens = finalCount,
                            model = model,
                        )
                        transformedUsage = counted
                        onContextUsage(counted)
                    }
                }
        }
        if (stream) {
            aiLoggingManager.addLog(AILogging.Generation(
                params = params,
                messages = messages,
                providerSetting = provider,
                stream = true
            ))
            // Network hiccups (cutoff, slow link, gateway timeout) are common on mobile
            // networks. Instead of failing the whole turn, retry the stream a few times
            // and tell the UI that it is resuming so the answer continues.
            var streamAttempt = 0
            val streamHandler = StreamChunkHandler(model)
            while (true) {
                try {
                    providerImpl.streamText(
                        providerSetting = provider,
                        messages = internalMessages,
                        params = params
                    ).collect { chunk ->
                        messages = streamHandler.handle(messages, chunk)
                (chunk as? me.rerere.ai.ui.StreamChunk.Usage)?.let { usageChunk ->
                    val usage = usageChunk.usage
                    transformedUsage?.let { estimate ->
                        onContextUsage(
                            ContextTokenEstimator.reconcileProviderCount(
                                breakdown = estimate,
                                promptTokens = usage.promptTokens,
                                model = model,
                                confidence = if (provider is ProviderSetting.LiteRtLocal) {
                                    me.rerere.ai.context.ContextCountConfidence.EXACT
                                } else {
                                    me.rerere.ai.context.ContextCountConfidence.PROVIDER_COUNTED
                                },
                            )
                        )
                    }
                    messages = messages.mapIndexed { index, message ->
                        if (index == messages.lastIndex) {
                            message.copy(usage = message.usage.merge(usage))
                        } else {
                            message
                        }
                    }
                }
                onUpdateMessages(messages)
                    }
                    // Stream finished normally.
                    break
                } catch (cancellation: kotlinx.coroutines.CancellationException) {
                    throw cancellation
                } catch (error: Throwable) {
                    if (streamAttempt >= MAX_STREAM_RESUME_ATTEMPTS) {
                        Log.w(TAG_GenerationHa, "Stream failed after $streamAttempt resume attempts: ${error.message}")
                        throw error
                    }
                    streamAttempt++
                    val partialText = messages.lastOrNull { it.role == MessageRole.ASSISTANT }
                        ?.parts
                        ?.filterIsInstance<UIMessagePart.Text>()
                        ?.joinToString("") { it.text }
                        .orEmpty()
                    Log.w(TAG_GenerationHa, "Stream interrupted (${error.message}); resuming (attempt $streamAttempt)")
                    onResume(streamAttempt, MAX_STREAM_RESUME_ATTEMPTS)
                    if (partialText.isNotBlank()) {
                        // Feed the partial answer back so the model continues instead of
                        // restarting from scratch.
                        internalMessages = internalMessages +
                            UIMessage.assistant(partialText) +
                            UIMessage.user(STREAM_RESUME_PROMPT)
                    }
                    // Quick first retry, then an exponential backoff (capped) with jitter so
                    // a flaky or offline network recovers on its own without hammering
                    // the provider.
                    val exponential = STREAM_RESUME_BACKOFF_MS *
                        (1L shl (streamAttempt - 1).coerceAtMost(4))
                    val backoff = exponential.coerceAtMost(STREAM_RESUME_MAX_BACKOFF_MS)
                    val jitter = (backoff * 0.2 * kotlin.random.Random.nextDouble()).toLong()
                    delay(backoff + jitter)
                }
            }
            // Reasoning-only models (e.g. Nemotron 3 Ultra on the free gateway) put the
            // whole answer in the reasoning channel and leave the text empty. Promote it
            // so the user actually sees a reply.
            messages = messages.withReasoningAsAnswerIfEmpty()

            // Attach all context sources to the last assistant message after streaming completes
            if (hasContextSources) {
                messages = messages.mapIndexed { index, message ->
                    if (index == messages.lastIndex && message.role == me.rerere.ai.core.MessageRole.ASSISTANT) {
                        message.copy(
                            usedLorebookEntries = usedLorebookEntries.ifEmpty { null },
                            usedModes = usedModes.ifEmpty { null },
                            usedMemories = usedMemories.ifEmpty { null }
                        )
                    } else {
                        message
                    }
                }
                onUpdateMessages(messages)
            }
        } else {
            aiLoggingManager.addLog(AILogging.Generation(
                params = params,
                messages = messages,
                providerSetting = provider,
                stream = false
            ))
            val result = providerImpl.generateText(
                providerSetting = provider,
                messages = internalMessages,
                params = params,
            )
            messages = messages.handleTextGenerationResult(result, model)
            messages = messages.withReasoningAsAnswerIfEmpty()
            result.usage?.let { usage ->
                transformedUsage?.let { estimate ->
                    onContextUsage(
                        ContextTokenEstimator.reconcileProviderCount(
                            breakdown = estimate,
                            promptTokens = usage.promptTokens,
                            model = model,
                            confidence = if (provider is ProviderSetting.LiteRtLocal) {
                                me.rerere.ai.context.ContextCountConfidence.EXACT
                            } else {
                                me.rerere.ai.context.ContextCountConfidence.PROVIDER_COUNTED
                            },
                        )
                    )
                }
                messages = messages.mapIndexed { index, message ->
                    if (index == messages.lastIndex) {
                        message.copy(
                            usage = message.usage.merge(usage)
                        )
                    } else {
                        message
                    }
                }
            }
            // Attach all context sources to the last assistant message
            if (hasContextSources) {
                messages = messages.mapIndexed { index, message ->
                    if (index == messages.lastIndex && message.role == me.rerere.ai.core.MessageRole.ASSISTANT) {
                        message.copy(
                            usedLorebookEntries = usedLorebookEntries.ifEmpty { null },
                            usedModes = usedModes.ifEmpty { null },
                            usedMemories = usedMemories.ifEmpty { null }
                        )
                    } else {
                        message
                    }
                }
            }
            onUpdateMessages(messages)
        }
        
        // Persist token usage to cumulative stats
        messages.lastOrNull()?.usage?.let { usage ->
            if (usage.promptTokens > 0 || usage.completionTokens > 0) {
                try {
                    conversationRepo.addTokenUsage(
                        inputTokens = usage.promptTokens.toLong(),
                        outputTokens = usage.completionTokens.toLong(),
                        cachedTokens = usage.cachedTokens.toLong()
                    )
                } catch (e: Exception) {
                    Log.w(TAG_GenerationHa, "Failed to persist token usage", e)
                }
            }
        }
    }

    private fun buildMemoryTools(
        onCreation: suspend (String) -> AssistantMemory,
        onUpdate: suspend (Int, String) -> AssistantMemory,
        onDelete: suspend (Int) -> Unit,
        onSearch: (suspend (String, Int, String?) -> JsonElement)? = null,
    ) = buildList {
        add(Tool(
            name = "create_memory",
            description = "Create a new memory record.",
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("content", buildJsonObject {
                            put("type", "string")
                            put("description", "Content of the memory.")
                        })
                    },
                    required = listOf("content")
                )
            },
            execute = {
                val params = it.jsonObject
                val content =
                    params["content"]?.jsonPrimitive?.contentOrNull ?: error("content is required")
                listOf(UIMessagePart.Text(json.encodeToJsonElement(AssistantMemory.serializer(), onCreation(content)).toString()))
            }
        ))
        add(Tool(
            name = "edit_memory",
            description = "Update an existing memory record.",
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("id", buildJsonObject {
                            put("type", "integer")
                            put("description", "ID of the memory to update.")
                        })
                        put("content", buildJsonObject {
                            put("type", "string")
                            put("description", "New content for the memory.")
                        })
                    },
                    required = listOf("id", "content"),
                )
            },
            execute = {
                val params = it.jsonObject
                val id = params["id"]?.jsonPrimitive?.intOrNull ?: error("id is required")
                val content =
                    params["content"]?.jsonPrimitive?.contentOrNull ?: error("content is required")
                val before = memoryRepo.getMemoryById(id)
                val updated = onUpdate(id, content)
                val payload = buildJsonObject {
                    put("id", JsonPrimitive(updated.id))
                    put("content", JsonPrimitive(updated.content))
                    put("type", JsonPrimitive(updated.type))
                    put("hasEmbedding", JsonPrimitive(updated.hasEmbedding))
                    updated.embeddingModelId?.let { put("embeddingModelId", JsonPrimitive(it)) }
                    put("timestamp", JsonPrimitive(updated.timestamp))
                    updated.significance?.let { put("significance", JsonPrimitive(it)) }
                    before?.let { previous ->
                        put("before_content", JsonPrimitive(previous.content))
                        put("before_timestamp", JsonPrimitive(previous.timestamp))
                    }
                }
                listOf(UIMessagePart.Text(payload.toString()))
            }
        ))
        add(Tool(
            name = "delete_memory",
            description = "Delete a memory record.",
            parameters = {
                InputSchema.Obj(
                    properties = buildJsonObject {
                        put("id", buildJsonObject {
                            put("type", "integer")
                            put("description", "ID of the memory to delete.")
                        })
                    },
                    required = listOf("id")
                )
            },
            execute = {
                val params = it.jsonObject
                val id = params["id"]?.jsonPrimitive?.intOrNull ?: error("id is required")
                val before = memoryRepo.getMemoryById(id)
                onDelete(id)
                val payload = buildJsonObject {
                    put("deleted", JsonPrimitive(true))
                    before?.let { memory ->
                        put("id", JsonPrimitive(memory.id))
                        put("content", JsonPrimitive(memory.content))
                        put("type", JsonPrimitive(memory.type))
                        put("hasEmbedding", JsonPrimitive(memory.hasEmbedding))
                        memory.embeddingModelId?.let { put("embeddingModelId", JsonPrimitive(it)) }
                        put("timestamp", JsonPrimitive(memory.timestamp))
                        memory.significance?.let { put("significance", JsonPrimitive(it)) }
                    }
                }
                listOf(UIMessagePart.Text(payload.toString()))
            }
        ))
        if (onSearch != null) {
            add(Tool(
                name = MEMORY_SEARCH_TOOL_NAME,
                description = "Search this character's core memories and actually used past chat messages for a remembered topic, scene, person, feeling, or detail. The memory subagent expands the query internally and searches multiple variants.",
                parameters = {
                    InputSchema.Obj(
                        properties = buildJsonObject {
                            put("query", buildJsonObject {
                                put("type", "string")
                                put("description", "The remembered topic, keyword, person, preference, event, or question to search for.")
                            })
                            put("limit", buildJsonObject {
                                put("type", "integer")
                                put("description", "Maximum number of memory results to return. Defaults to 5.")
                            })
                            put("time_range", buildJsonObject {
                                put("type", "string")
                                put("description", "Optional rough time span to filter recall, such as last week, this month, last month, 4 months ago, or yesterday.")
                            })
                        },
                        required = listOf("query")
                    )
                },
                systemPrompt = { _, _ ->
                    """
                    ## Memory search tool
                    You may call `$MEMORY_SEARCH_TOOL_NAME` when you are deliberately trying to remember something from core memories or older chats.
                    - Use it for genuine recall, not on every turn.
                    - It searches only this character's memories and actually used chat timeline, not other characters or discarded reply versions.
                    - You can pass `time_range` when the user asks about a rough time span, like "last day", "last 2 days", "yesterday", "last week", "this month", "last month", or "4 months ago".
                    - Preserve the user's recall terms, including odd meta words; the memory subagent will expand the query internally across several variants.
                    - If the returned summary says no clear memory was found and the user keeps pressing, you may try one more narrower query.
                    - Treat returned memories as approximate, human-like recollections.
                    - Time labels are fuzzy on purpose; do not expose exact timestamps unless the user asks.
                    - If confidence is low or results disagree, answer with natural uncertainty.
                    """.trimIndent()
                },
                execute = {
                    val params = it.jsonObject
                    val query = params["query"]?.jsonPrimitive?.contentOrNull ?: error("query is required")
                    val limit = params["limit"]?.jsonPrimitive?.intOrNull ?: 5
                    val timeRange = params["time_range"]?.jsonPrimitive?.contentOrNull
                    listOf(UIMessagePart.Text(onSearch(query, limit, timeRange).toString()))
                }
            ))
        }
    }


    fun translateText(
        settings: Settings,
        sourceText: String,
        targetLanguage: Locale,
        modelIdOverride: Uuid? = null,
        onStreamUpdate: ((String) -> Unit)? = null
    ): Flow<String> = flow {
        val modelId = modelIdOverride ?: settings.translateModeId
        val model = settings.providers.findModelById(modelId)
            ?: error("Translation model not found")
        val provider = secretKeyManager.populateProviderSecrets(
            model.findProvider(settings.providers)
                ?: error("Translation provider not found")
        )

        val providerHandler = providerManager.getProviderByType(provider)

        if (!ModelRegistry.QWEN_MT.match(model.modelId)) {
            // Use regular translation with prompt
            val prompt = settings.translatePrompt.applyPlaceholders(
                "source_text" to sourceText,
                "target_lang" to targetLanguage.toString(),
            )

            var messages = listOf(UIMessage.user(prompt))
            var translatedText = ""
            val streamHandler = StreamChunkHandler(model)

            providerHandler.streamText(
                providerSetting = provider,
                messages = messages,
                params = TextGenerationParams(
                    model = model,
                    temperature = 0.3f,
                ),
            ).collect { chunk ->
                messages = streamHandler.handle(messages, chunk)
                translatedText = messages.lastOrNull()?.toContentText() ?: ""

                if (translatedText.isNotBlank()) {
                    onStreamUpdate?.invoke(translatedText)
                    emit(translatedText)
                }
            }
        } else {
            // Use Qwen MT model with special translation options
            val messages = listOf(UIMessage.user(sourceText))
            val chunk = providerHandler.generateText(
                providerSetting = provider,
                messages = messages,
                params = TextGenerationParams(
                    model = model,
                    temperature = 0.3f,
                    topP = 0.95f,
                    customBody = listOf(
                        CustomBody(
                            key = "translation_options",
                            value = buildJsonObject {
                                put("source_lang", JsonPrimitive("auto"))
                                put(
                                    "target_lang",
                                    JsonPrimitive(targetLanguage.getDisplayLanguage(Locale.ENGLISH))
                                )
                            }
                        )
                    )
                ),
            )
            val translatedText = chunk.message.toContentText() ?: ""

            if (translatedText.isNotBlank()) {
                onStreamUpdate?.invoke(translatedText)
                emit(translatedText)
            }
        }
    }.flowOn(Dispatchers.IO)

    /**
     * Attempts to sanitize malformed JSON from streamed tool call arguments.
     * Handles cases where the model outputs content after a valid JSON object.
     */
    private fun parseToolCallArguments(arguments: String): JsonElement {
        return parseJsonElementWithRecovery(arguments, json) ?: run {
            Log.w(TAG_GenerationHa, "Failed to parse tool arguments after recovery: ${arguments.take(200)}")
            error("Invalid tool arguments")
        }
    }

}

internal fun formatToolExecutionError(throwable: Throwable): String {
    return throwable.message
        ?.takeIf { it.isNotBlank() }
        ?: (throwable::class.simpleName ?: "Tool execution failed")
}

internal fun List<UIMessage>.upsertOcrPlaceholder(
    annotations: List<UIMessageAnnotation>,
): List<UIMessage> {
    if (annotations.isEmpty()) {
        return dropTrailingOcrPlaceholder()
    }

    val lastMessage = lastOrNull()
    val placeholder = UIMessage(
        role = MessageRole.ASSISTANT,
        parts = emptyList(),
        annotations = annotations,
    )

    return if (lastMessage.isTrailingOcrPlaceholder()) {
        dropLast(1) + placeholder
    } else if (
        lastMessage?.role == MessageRole.ASSISTANT &&
        lastMessage.parts.isEmpty() &&
        lastMessage.annotations.isEmpty()
    ) {
        dropLast(1) + lastMessage.copy(annotations = annotations)
    } else {
        this + placeholder
    }
}

internal fun List<UIMessage>.dropTrailingOcrPlaceholder(): List<UIMessage> {
    return if (lastOrNull().isTrailingOcrPlaceholder()) {
        dropLast(1)
    } else {
        this
    }
}

internal fun UIMessage?.isTrailingOcrPlaceholder(): Boolean {
    return this != null &&
        role == MessageRole.ASSISTANT &&
        parts.isEmpty() &&
        annotations.isNotEmpty() &&
        annotations.all { annotation -> annotation is UIMessageAnnotation.OcrActivity }
}

/**
 * Providers sometimes stream tool calls without an id, or reuse the same id for parallel
 * calls. Results, approvals and UI matching all key off [UIMessagePart.ToolCall.toolCallId],
 * so make sure every call in the latest assistant message has a unique non-blank id.
 */
internal fun List<UIMessage>.ensureUniqueToolCallIds(): List<UIMessage> {
    val lastIndex = lastIndex
    if (lastIndex < 0) return this
    val message = this[lastIndex]
    val used = mutableSetOf<String>()
    var changed = false
    val parts = message.parts.map { part ->
        if (part !is UIMessagePart.ToolCall) return@map part
        val currentId = part.toolCallId
        if (currentId.isNotBlank() && used.add(currentId)) {
            part
        } else {
            val newId = "call_${Uuid.random()}"
            used.add(newId)
            changed = true
            part.copy(toolCallId = newId)
        }
    }
    return if (changed) dropLast(1) + message.copy(parts = parts) else this
}

private fun List<UIMessage>.markPendingToolCalls(toolCallIds: Set<String>): List<UIMessage> {
    if (toolCallIds.isEmpty()) return this
    return mapIndexed { index, message ->
        if (index != lastIndex) {
            message
        } else {
            message.copy(
                parts = message.parts.map { part ->
                    if (part is UIMessagePart.ToolCall && toolCallIds.contains(part.toolCallId)) {
                        part.copy(approvalState = ToolApprovalState.Pending)
                    } else {
                        part
                    }
                }
            )
        }
    }
}

/**
 * Some free reasoning models answer entirely inside the reasoning channel and return an
 * empty text body. When that happens the chat would show nothing, so the reasoning is
 * promoted to the visible answer.
 */
internal fun List<UIMessage>.withReasoningAsAnswerIfEmpty(): List<UIMessage> {
    val last = lastOrNull() ?: return this
    if (last.role != MessageRole.ASSISTANT) return this
    val hasText = last.parts.any { it is UIMessagePart.Text && it.text.isNotBlank() }
    val hasToolCall = last.parts.any { it is UIMessagePart.ToolCall }
    if (hasText || hasToolCall) return this
    val reasoning = last.parts
        .filterIsInstance<UIMessagePart.Reasoning>()
        .map { it.reasoning }
        .filter { it.isNotBlank() }
        .joinToString("\n")
        .trim()
    if (reasoning.isBlank()) return this
    val updated = last.copy(
        parts = last.parts.filterIsInstance<UIMessagePart.Reasoning>() + UIMessagePart.Text(reasoning),
    )
    return dropLast(1) + updated
}

// ---- BuiltInToolResolution.kt ----
internal fun resolveActiveBuiltInTools(
    model: Model,
    assistant: Assistant,
): Set<BuiltInTools> {
    val activeTools = model.tools
        .filterNotTo(mutableSetOf()) { it is BuiltInTools.Search }

    if (shouldUseBuiltInSearch(model, assistant)) {
        activeTools += BuiltInTools.Search
    }

    return activeTools
}

internal fun shouldUseBuiltInSearch(
    model: Model,
    assistant: Assistant,
): Boolean {
    return BuiltInTools.Search in model.tools &&
        (
            assistant.preferBuiltInSearch ||
                assistant.searchMode is AssistantSearchMode.BuiltIn
            )
}

// ---- HelperModelGenerationParams.kt ----
internal fun Settings.buildTitleGenerationParams(model: Model): TextGenerationParams {
    return TextGenerationParams(
        model = model,
        temperature = 0.3f,
        thinkingBudget = titleThinkingBudget,
    )
}


internal fun Settings.buildSummarizerGenerationParams(
    model: Model,
    temperature: Float
): TextGenerationParams {
    return TextGenerationParams(
        model = model,
        temperature = temperature,
        thinkingBudget = summarizerThinkingBudget,
    )
}

internal fun Settings.buildSubagentGenerationParams(
    model: Model,
    temperature: Float
): TextGenerationParams {
    return TextGenerationParams(
        model = model,
        temperature = temperature,
        thinkingBudget = subagentThinkingBudget,
    )
}

internal fun Settings.buildOcrGenerationParams(model: Model): TextGenerationParams {
    return TextGenerationParams(
        model = model,
        thinkingBudget = ocrThinkingBudget,
    )
}

