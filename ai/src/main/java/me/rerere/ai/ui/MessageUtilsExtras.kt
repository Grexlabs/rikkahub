package me.rerere.ai.ui

import kotlinx.serialization.Serializable
import me.rerere.ai.core.TokenUsage
import me.rerere.ai.provider.Model
import kotlinx.serialization.json.intOrNull
import me.rerere.ai.core.MessageRole
import me.rerere.common.http.jsonPrimitiveOrNull
import kotlin.time.Clock


@Serializable
data class MessageChunk(
    val id: String,
    val model: String,
    val choices: List<UIMessageChoice>,
    val usage: TokenUsage? = null,
)

@Serializable
data class UIMessageChoice(
    val index: Int,
    val delta: UIMessage?,
    val message: UIMessage?,
    val finishReason: String?
)


@Serializable
data class UsedLorebookEntry(
    val lorebookId: String,  // UUID as string for serialization compatibility
    val lorebookName: String,
    val lorebookCover: String? = null,  // Avatar serialized as string or null
    val entryId: String,  // UUID as string
    val entryName: String,
    val entryIndex: Int,  // Position in the lorebook's entry list
    val priority: Int = 0,  // Higher = more priority (for sorting display)
    val activationReason: String? = null, // e.g. "Always Active", "Keywords: foo, bar", "RAG (0.85)"
    /** Full injected prompt cost, retained because [entryName] alone cannot reconstruct it. */
    val contextTokenCount: Int? = null,
)

/**
 * Represents a mode that was used when generating a message.
 */
@Serializable
data class UsedMode(
    val modeId: String,  // UUID as string for serialization compatibility
    val modeName: String,
    val modeIcon: String? = null,  // Material icon name
    val priority: Int = 0,  // Position in mode list (higher = more priority)
    val activationReason: String? = null  // "Activated by user" or "Default enabled"
)

/**
 * Represents a memory that was used when generating a message.
 */
@Serializable
data class UsedMemory(
    val memoryId: Int,  // Negative IDs for episodic memories
    val memoryContent: String,  // First line/truncated content for display
    val memoryType: Int,  // 0 = CORE, 1 = EPISODIC
    val priority: Int = 0,
    val activationReason: String? = null,  // "Contextually relevant", "Always included", "Recent episode boost"
    /** Full injected size retained for accurate future context previews without storing raw memory. */
    val contextTokenCount: Int? = null,
)


private fun UIMessage.appendChunk(chunk: MessageChunk): UIMessage {
    val choice = chunk.choices.getOrNull(0)
    return choice?.delta?.let { delta ->
        // Handle Parts
        var newParts = delta.parts.fold(parts) { acc, deltaPart ->
            when (deltaPart) {
                is UIMessagePart.Text -> {
                    val existingTextPart =
                        acc.find { it is UIMessagePart.Text } as? UIMessagePart.Text
                    if (existingTextPart != null) {
                        acc.map { part ->
                            if (part is UIMessagePart.Text) {
                                val combined = existingTextPart.text + deltaPart.text
                                UIMessagePart.Text(if (existingTextPart.text.isEmpty()) combined.trimStart() else combined)
                            } else part
                        }
                    } else {
                        acc + deltaPart.copy(text = deltaPart.text.trimStart())
                    }
                }

                is UIMessagePart.Image -> {
                    val existingImagePart =
                        acc.find { it is UIMessagePart.Image } as? UIMessagePart.Image
                    if (existingImagePart != null) {
                        acc.map { part ->
                            if (part is UIMessagePart.Image) {
                                UIMessagePart.Image(
                                    url = existingImagePart.url + deltaPart.url,
                                )
                            } else part
                        }
                    } else {
                        acc + UIMessagePart.Image(
                            url = "data:image/png;base64,${deltaPart.url}",
                        )
                    }
                }

                is UIMessagePart.Reasoning -> {
                    val existingReasoningPart =
                        acc.find { it is UIMessagePart.Reasoning } as? UIMessagePart.Reasoning
                    if (existingReasoningPart != null) {
                        val reasoning = existingReasoningPart.reasoning + deltaPart.reasoning
                        acc.map { part ->
                            if (part is UIMessagePart.Reasoning) {
                                UIMessagePart.Reasoning(
                                    reasoning = reasoning,
                                    createdAt = existingReasoningPart.createdAt,
                                    finishedAt = null,
                                    metadata = deltaPart.metadata ?: existingReasoningPart.metadata,
                                ).also {
                                    if (deltaPart.metadata != null) {
                                        it.metadata = deltaPart.metadata // 更新metadata
                                    }
                                }
                            } else part
                        }
                    } else {
                        acc + deltaPart.copy()
                    }
                }

                is UIMessagePart.ToolCall -> {
                    if (deltaPart.toolCallId.isBlank()) {
                        val incomingIndex = deltaPart.streamToolCallIndex()
                        if (incomingIndex != null) {
                            // Providers that stream parallel calls send a stable index per
                            // call (0, 1, 2...). Merge by index so a second parallel call is
                            // never appended into the first one.
                            val indexedToolCall = acc.lastOrNull {
                                it is UIMessagePart.ToolCall &&
                                    it.streamToolCallIndex() == incomingIndex
                            } as? UIMessagePart.ToolCall
                            if (indexedToolCall == null) {
                                acc + deltaPart.copy()
                            } else {
                                acc.map { part ->
                                    if (part == indexedToolCall && part is UIMessagePart.ToolCall) {
                                        part.merge(deltaPart)
                                    } else part
                                }
                            }
                        } else {
                            val lastToolCall =
                                acc.lastOrNull { it is UIMessagePart.ToolCall } as? UIMessagePart.ToolCall
                            if (lastToolCall != null && (lastToolCall == acc.lastOrNull() || !lastToolCall.toolCallId.isBlank())) {
                                if (shouldStartNewBlankIdToolCall(lastToolCall, deltaPart)) {
                                    acc + deltaPart.copy()
                                } else {
                                    acc.map { part ->
                                        if (part == lastToolCall && part is UIMessagePart.ToolCall) {
                                            part.merge(deltaPart)
                                        } else part
                                    }
                                }
                            } else {
                                acc + deltaPart.copy()
                            }
                        }
                    } else {
                        // insert or update
                        val existsPart = acc.find {
                            it is UIMessagePart.ToolCall && it.toolCallId == deltaPart.toolCallId
                        } as? UIMessagePart.ToolCall
                        // Some gateways reuse one id for parallel calls. A different tool
                        // name means this is a new call, not a continuation.
                        val isDistinctCall = existsPart != null &&
                            existsPart.toolName.isNotBlank() &&
                            deltaPart.toolName.isNotBlank() &&
                            existsPart.toolName != deltaPart.toolName
                        if (existsPart == null || isDistinctCall) {
                            // insert
                            acc + deltaPart.copy()
                        } else {
                            // update
                            acc.map { part ->
                                if (part is UIMessagePart.ToolCall && part.toolCallId == deltaPart.toolCallId) {
                                    part.merge(deltaPart)
                                } else part
                            }
                        }
                    }
                }

                else -> {
                    println("delta part append not supported: $deltaPart")
                    acc
                }
            }
        }
        // Handle Reasoning End
        if (parts.filterIsInstance<UIMessagePart.Reasoning>()
                .isNotEmpty() && delta.parts.filterIsInstance<UIMessagePart.Reasoning>()
                .isEmpty()
        ) {
            newParts = newParts.map { part ->
                if (part is UIMessagePart.Reasoning && part.finishedAt == null) {
                    part.copy(finishedAt = Clock.System.now())
                } else part
            }
        }
        // Handle annotations
        val newAnnotations = if (delta.annotations.isEmpty()) {
            annotations
        } else {
            (annotations + delta.annotations).distinct()
        }
        copy(
            parts = newParts,
            annotations = newAnnotations,
        )
    } ?: this
}

operator fun UIMessage.plus(chunk: MessageChunk): UIMessage = appendChunk(chunk)

fun List<UIMessage>.handleMessageChunk(chunk: MessageChunk, model: Model? = null): List<UIMessage> {
    require(this.isNotEmpty()) {
        "messages must not be empty"
    }
    val choice = chunk.choices.getOrNull(0) ?: return this
    val message = choice.delta ?: choice.message ?: return this
    if (this.last().role != message.role) {
        return this + message.copy(modelId = model?.id)
    } else {
        val last = this.last() + chunk
        return this.dropLast(1) + last
    }
}


fun List<UIMessage>.truncate(index: Int): List<UIMessage> {
    if (index < 0 || index > this.lastIndex) return this
    return this.subList(index, this.size)
}


fun List<UIMessage>.stripEphemeralToolImagePayloads(): List<UIMessage> {
    var changed = false
    val updated = map { message ->
        var messageChanged = false
        val newParts = message.parts.map { part ->
            if (part is UIMessagePart.ToolResult && part.inspectedImages.any { it.url.isNotBlank() }) {
                messageChanged = true
                changed = true
                part.copy(
                    inspectedImages = part.inspectedImages.map { img ->
                        if (img.url.isNotBlank()) img.copy(url = "") else img
                    }
                )
            } else {
                part
            }
        }
        if (messageChanged) message.copy(parts = newParts) else message
    }
    return if (changed) updated else this
}


private fun UIMessagePart.ToolCall.streamToolCallIndex(): Int? {
    return metadata?.get("tool_call_index")?.jsonPrimitiveOrNull?.intOrNull
}


private fun shouldStartNewBlankIdToolCall(
    existing: UIMessagePart.ToolCall,
    incoming: UIMessagePart.ToolCall,
): Boolean {
    return existing.toolCallId.isBlank() &&
        incoming.toolCallId.isBlank() &&
        existing.toolName.isNotBlank() &&
        incoming.toolName.isNotBlank() &&
        existing.arguments.isCompleteJsonElementString() &&
        incoming.arguments.isCompleteJsonElementString()
}


private fun String.isCompleteJsonElementString(): Boolean {
    val input = trim()
    if (input.isBlank()) return false

    val opener = input.first()
    val expectedCloser = when (opener) {
        '{' -> '}'
        '[' -> ']'
        else -> return false
    }

    val stack = ArrayDeque<Char>()
    var inString = false
    var escaping = false

    input.forEachIndexed { index, char ->
        if (escaping) {
            escaping = false
            return@forEachIndexed
        }

        when (char) {
            '\\' -> if (inString) {
                escaping = true
            }

            '"' -> inString = !inString
            else -> {
                if (inString) return@forEachIndexed

                when (char) {
                    '{' -> stack.addLast('}')
                    '[' -> stack.addLast(']')
                    '}', ']' -> {
                        if (stack.isEmpty() || stack.removeLast() != char) return false
                        if (stack.isEmpty()) {
                            return char == expectedCloser && input.substring(index + 1).isBlank()
                        }
                    }
                }
            }
        }
    }

    return false
}


fun List<UIMessage>.coalesceConsecutiveToolMessages(): List<UIMessage> {
    if (size <= 1) return this
    val result = ArrayList<UIMessage>(size)
    var i = 0
    var changed = false
    while (i < size) {
        val current = this[i]
        if (current.role == MessageRole.TOOL) {
            val toolMessages = mutableListOf<UIMessage>()
            while (i < size && this[i].role == MessageRole.TOOL) {
                toolMessages.add(this[i])
                i++
            }
            if (toolMessages.size > 1) {
                changed = true
                val mergedParts = toolMessages.flatMap { it.parts }
                result.add(toolMessages.first().copy(parts = mergedParts))
            } else {
                result.add(toolMessages.first())
            }
        } else {
            result.add(current)
            i++
        }
    }
    return if (changed) result else this
}

fun UIMessage.getToolCalls() = parts.filterIsInstance<UIMessagePart.ToolCall>()

fun UIMessage.getToolResults() = parts.filterIsInstance<UIMessagePart.ToolResult>()
