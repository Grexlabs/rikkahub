package com.grexlabs.ai.ui.components.chat

import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay

import kotlinx.coroutines.SupervisorJob

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.grexlabs.ai.ui.context.LocalChatAnimationsEnabled
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.verticalScroll

import androidx.compose.material3.HorizontalDivider

import androidx.compose.material3.ModalBottomSheet

import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale

import androidx.compose.ui.graphics.Brush

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow

import androidx.compose.material3.IconButton

import androidx.compose.material3.Surface


import androidx.compose.material.icons.rounded.Download

import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInNew

import androidx.compose.foundation.shape.RoundedCornerShape



import androidx.compose.runtime.rememberCoroutineScope

import android.net.Uri


import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize


import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.core.net.toUri
import androidx.core.net.toFile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import me.rerere.ai.core.MessageRole
import me.rerere.ai.core.TokenUsage
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.ToolApprovalState
import me.rerere.ai.ui.UIMessage
import me.rerere.ai.ui.UIMessageAnnotation
import me.rerere.ai.ui.UIMessagePart
import com.grexlabs.ai.R
import com.grexlabs.ai.Screen
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.AssistantAffectScope
import com.grexlabs.ai.data.model.ChatAttachmentState
import me.rerere.ai.ui.MessageNode
import com.grexlabs.ai.data.model.chatAttachmentDisplayName
import com.grexlabs.ai.data.model.chatAttachmentMimeHint
import com.grexlabs.ai.data.model.chatAttachmentState
import com.grexlabs.ai.data.model.replacePersonaPlaceholders
import com.grexlabs.ai.data.model.replaceRegexes
import me.rerere.ai.ui.versionSelectionIndices
import com.grexlabs.ai.data.ai.tools.parseJsonElementWithRecovery
import com.grexlabs.ai.ui.components.message.ChatMessageActionButtons
import com.grexlabs.ai.ui.components.message.ChatMessageActionsSheet
import com.grexlabs.ai.ui.components.message.ChatMessageCopySheet
import com.grexlabs.ai.ui.components.richtext.buildMarkdownPreviewHtml
import com.grexlabs.ai.ui.components.richtext.MarkdownBlock
import com.grexlabs.ai.ui.components.richtext.ZoomableAsyncImage
import com.grexlabs.ai.ui.components.ui.UIAvatar
import com.grexlabs.ai.ui.context.LocalNavController
import com.grexlabs.ai.ui.hooks.HapticPattern
import com.grexlabs.ai.utils.openOwnedUriInputStream
import com.grexlabs.ai.utils.saveToDownloads
import com.grexlabs.ai.ui.hooks.rememberPremiumHaptics
import com.grexlabs.ai.data.model.Avatar
import com.grexlabs.ai.ui.context.LocalSettings
import com.grexlabs.ai.utils.base64Encode
import com.grexlabs.ai.utils.copyMessageToClipboard
import com.grexlabs.ai.utils.downloadFileToSystem
import com.grexlabs.ai.utils.formatNumber
import com.grexlabs.ai.data.files.FileUtils.getFileMimeType
import com.grexlabs.ai.data.files.FileUtils.getFileNameFromUri
import com.grexlabs.ai.utils.jsonPrimitiveOrNull
import com.grexlabs.ai.utils.openAttachmentUri
import com.grexlabs.ai.data.datastore.getEffectiveDisplaySetting
import com.grexlabs.ai.data.datastore.getEffectiveTTSProvider
import me.rerere.ai.core.MessageRole as AIMessageRole

/**
 * Represents a group of consecutive messages from the same role.
 * For assistant messages, this groups all consecutive assistant nodes together.
 */
@Immutable
data class MessageTurnGroup(
    val nodes: List<MessageNode>,
    val role: MessageRole
) {
    val firstNode get() = nodes.first()
    val lastNode get() = nodes.last()
    
    /** Node with the most distinct message versions - used for version switching controls */
    val nodeWithMostVersions by lazy { nodes.maxByOrNull { it.versionSelectionIndices().size } ?: lastNode }
    
    /** The active versionTag from the first node's current message */
    val activeVersionTag: String? by lazy { firstNode.currentMessage.versionTag }
    
    /** 
     * Nodes filtered to only include those with a message matching the active versionTag.
     * For backwards compatibility, if no versionTag exists on the active version, 
     * we show nodes that have at least one null-tagged message (pre-versioning nodes).
     * 
     * IMPORTANT: This returns nodes with their selectIndex adjusted to point to the 
     * message matching the active versionTag, not the original currentMessage.
     */
    val filteredNodes: List<MessageNode> by lazy {
        val tag = activeVersionTag
        val selectedNodes = nodes.mapNotNull { node ->
            val currentIndexMatchesTag = node.messages
                .getOrNull(node.selectIndex)
                ?.versionTag == tag
            val matchingIndex = if (currentIndexMatchesTag) {
                // Keep the node's active selection when it already matches this turn's tag.
                node.selectIndex
            } else {
                // Fall back to the newest matching message (important for same-tag edits).
                node.messages.indexOfLast { it.versionTag == tag }
            }

            if (matchingIndex != -1) {
                node.copy(selectIndex = matchingIndex)
            } else {
                null
            }
        }
        val activeToolCallIds = selectedNodes
            .flatMap { node -> node.currentMessage.getToolCalls() }
            .map { it.toolCallId }
            .toSet()
        if (activeToolCallIds.isEmpty()) {
            selectedNodes
        } else {
            val selectedNodeIds = selectedNodes.map { it.id }.toSet()
            val matchingToolResultNodes = nodes.mapNotNull { node ->
                if (node.id in selectedNodeIds || node.role != MessageRole.TOOL) {
                    null
                } else {
                    val matchingIndex = node.messages.indexOfLast { message ->
                        message.getToolResults().any { result -> result.toolCallId in activeToolCallIds }
                    }
                    if (matchingIndex >= 0) {
                        node.copy(selectIndex = matchingIndex)
                    } else {
                        null
                    }
                }
            }

            (selectedNodes + matchingToolResultNodes).sortedBy { node ->
                nodes.indexOfFirst { it.id == node.id }.takeIf { it >= 0 } ?: Int.MAX_VALUE
            }
        }
    }
    
    /** All message parts from filtered nodes in the group */
    val allParts: List<UIMessagePart> by lazy { filteredNodes.flatMap { it.currentMessage.parts } }

    /** All annotations from filtered nodes in the group */
    val allAnnotations: List<UIMessageAnnotation> by lazy { filteredNodes.flatMap { it.currentMessage.annotations } }
    
    /** Combined token usage for filtered messages in the group */
    val combinedUsage: TokenUsage? by lazy {
        val usages = filteredNodes.mapNotNull { it.currentMessage.usage }
        if (usages.isEmpty()) {
            null
        } else {
            TokenUsage(
                promptTokens = usages.sumOf { it.promptTokens },
                completionTokens = usages.sumOf { it.completionTokens },
                totalTokens = usages.sumOf { it.totalTokens },
                cachedTokens = usages.sumOf { it.cachedTokens }
            )
        }
    }
    
    /** Combined generation duration for filtered assistant messages in the group */
    val combinedGenerationDurationMs: Long? by lazy {
        val durations = filteredNodes.mapNotNull { it.currentMessage.generationDurationMs }
        if (durations.isNotEmpty()) durations.sum() else null
    }
}

/**
 * Group consecutive messages by role into MessageTurnGroups.
 * TOOL messages are treated as part of the ASSISTANT turn (they're tool results).
 */
fun List<MessageNode>.groupIntoTurns(
    previousGroups: List<MessageTurnGroup>? = null
): List<MessageTurnGroup> {
    if (isEmpty()) return emptyList()
    
    val groups = mutableListOf<MessageTurnGroup>()
    var currentGroup = mutableListOf<MessageNode>()
    var currentGroupRole: MessageRole? = null  // The "logical" role for grouping
    
    // Helper to determine the logical role for grouping:
    // TOOL messages belong to ASSISTANT turn, others are their own role
    fun getGroupingRole(role: MessageRole): MessageRole = when (role) {
        MessageRole.TOOL -> MessageRole.ASSISTANT
        else -> role
    }

    fun finishCurrentGroup() {
        if (currentGroup.isNotEmpty() && currentGroupRole != null) {
            val role = currentGroupRole!!
            val groupIdx = groups.size
            val prev = previousGroups?.getOrNull(groupIdx)
            if (prev != null &&
                prev.role == role &&
                prev.nodes.size == currentGroup.size &&
                prev.nodes.indices.all { i -> prev.nodes[i] === currentGroup[i] }
            ) {
                groups.add(prev)
            } else {
                groups.add(MessageTurnGroup(currentGroup.toList(), role))
            }
            currentGroup = mutableListOf()
        }
    }
    
    forEach { node ->
        val nodeRole = node.currentMessage.role
        val logicalRole = getGroupingRole(nodeRole)
        
        // Start a new group if logical role changes
        if (currentGroup.isNotEmpty() && (logicalRole != currentGroupRole || node.forceTurnBreakBefore)) {
            finishCurrentGroup()
        }
        currentGroup.add(node)
        currentGroupRole = logicalRole
    }
    
    finishCurrentGroup()
    
    return groups
}

private const val SIGNATURE_OFFSET = -3750763034362895579L
private const val SIGNATURE_PRIME = 1099511628211L

private fun Long.mix(value: Int): Long {
    return (this xor value.toLong()) * SIGNATURE_PRIME
}

private fun Long.mix(value: Long): Long {
    return (this xor value) * SIGNATURE_PRIME
}

private fun sampledStringHash(value: String?): Int {
    if (value.isNullOrEmpty()) return 0
    if (value.length <= 256) return value.hashCode()

    var hash = value.length
    hash = 31 * hash + value.substring(0, 64).hashCode()
    val middleStart = (value.length / 2 - 32).coerceIn(0, value.length - 64)
    hash = 31 * hash + value.substring(middleStart, middleStart + 64).hashCode()
    hash = 31 * hash + value.substring(value.length - 64, value.length).hashCode()
    return hash
}

private fun JsonElement.lightSignature(depth: Int = 0): Int {
    return when (this) {
        is JsonObject -> {
            var hash = size
            entries.forEach { (key, value) ->
                hash = 31 * hash + sampledStringHash(key)
                hash = 31 * hash + if (depth < 1) value.lightSignature(depth + 1) else value::class.hashCode()
            }
            hash
        }

        is JsonArray -> {
            var hash = size
            firstOrNull()?.let { hash = 31 * hash + it.lightSignature(depth + 1) }
            lastOrNull()?.let { hash = 31 * hash + it.lightSignature(depth + 1) }
            hash
        }

        else -> sampledStringHash(jsonPrimitiveOrNull?.contentOrNull)
    }
}

internal fun MessageTurnGroup.activityStateSignature(
    loading: Boolean,
    includeReasoningText: Boolean = false,
): Long {
    var hash = SIGNATURE_OFFSET
        .mix(role.hashCode())
        .mix(activeVersionTag.hashCode())
        .mix(if (loading) 1 else 0)

    filteredNodes.forEach { node ->
        val message = node.currentMessage
        hash = hash
            .mix(node.id.hashCode())
            .mix(node.selectIndex)
            .mix(message.id.hashCode())
            .mix(message.parts.size)
            .mix(message.annotations.size)

        message.annotations.forEach { annotation ->
            hash = when (annotation) {
                is UIMessageAnnotation.OcrActivity -> hash
                    .mix(annotation.source.hashCode())
                    .mix(sampledStringHash(annotation.fileName))
                    .mix(annotation.pageNumbers.size)

                else -> hash.mix(annotation::class.hashCode())
            }
        }

        message.parts.forEach { part ->
            hash = when (part) {
                is UIMessagePart.Text -> hash
                    .mix(1)
                    .mix(if (part.text.isBlank()) 1 else 0)

                is UIMessagePart.Reasoning -> {
                    hash = hash
                        .mix(2)
                        .mix(part.createdAt.toEpochMilliseconds())
                        .mix(part.finishedAt?.toEpochMilliseconds() ?: -1L)
                        .mix(sampledStringHash(part.title))
                    if (includeReasoningText) {
                        hash = hash
                            .mix(part.reasoning.length)
                            .mix(sampledStringHash(part.reasoning))
                    } else {
                        hash = hash.mix(if (part.reasoning.isBlank()) 1 else 0)
                    }
                    hash
                }

                is UIMessagePart.ToolCall -> hash
                    .mix(3)
                    .mix(sampledStringHash(part.toolCallId))
                    .mix(sampledStringHash(part.toolName))
                    .mix(part.arguments.length)
                    .mix(sampledStringHash(part.arguments))
                    .mix(part.approvalState.hashCode())

                is UIMessagePart.ToolResult -> hash
                    .mix(4)
                    .mix(sampledStringHash(part.toolCallId))
                    .mix(sampledStringHash(part.toolName))

                else -> hash.mix(part::class.hashCode())
            }
        }
    }

    return hash
}

internal fun MessageTurnGroup.timelineEntriesSignature(loading: Boolean): Long {
    var hash = activityStateSignature(loading, includeReasoningText = true)

    filteredNodes.forEach { node ->
        node.currentMessage.parts.forEach { part ->
            if (part is UIMessagePart.ToolResult) {
                hash = hash
                    .mix(part.arguments.lightSignature())
                    .mix(part.content.lightSignature())
            }
        }
    }

    return hash
}

private fun MessageTurnGroup.attachmentsSignature(): Long {
    var hash = SIGNATURE_OFFSET
        .mix(activeVersionTag.hashCode())
        .mix(filteredNodes.size)

    filteredNodes.forEach { node ->
        hash = hash
            .mix(node.id.hashCode())
            .mix(node.selectIndex)
            .mix(node.currentMessage.id.hashCode())

        node.currentMessage.parts.forEach { part ->
            hash = when (part) {
                is UIMessagePart.Image -> hash
                    .mix(1)
                    .mix(sampledStringHash(part.url))
                    .mix(part.chatAttachmentState().hashCode())
                    .mix(sampledStringHash(part.chatAttachmentDisplayName()))
                    .mix(sampledStringHash(part.chatAttachmentMimeHint()))

                is UIMessagePart.Document -> hash
                    .mix(2)
                    .mix(sampledStringHash(part.url))
                    .mix(sampledStringHash(part.fileName))
                    .mix(sampledStringHash(part.mime))
                    .mix(part.chatAttachmentState().hashCode())
                    .mix(sampledStringHash(part.chatAttachmentDisplayName()))
                    .mix(sampledStringHash(part.chatAttachmentMimeHint()))

                is UIMessagePart.Video -> hash
                    .mix(3)
                    .mix(sampledStringHash(part.url))
                    .mix(part.chatAttachmentState().hashCode())
                    .mix(sampledStringHash(part.chatAttachmentDisplayName()))
                    .mix(sampledStringHash(part.chatAttachmentMimeHint()))

                is UIMessagePart.Audio -> hash
                    .mix(4)
                    .mix(sampledStringHash(part.url))
                    .mix(part.chatAttachmentState().hashCode())
                    .mix(sampledStringHash(part.chatAttachmentDisplayName()))
                    .mix(sampledStringHash(part.chatAttachmentMimeHint()))

                else -> hash
            }
        }
    }

    return hash
}

private sealed interface RenderableAttachment {
    data class Image(
        val url: String,
        val archived: Boolean,
        val label: String,
    ) : RenderableAttachment

    data class File(
        val url: String,
        val fileName: String,
        val mimeType: String?,
        val archived: Boolean,
    ) : RenderableAttachment

    data class Placeholder(
        val fileName: String,
        val mimeType: String?,
    ) : RenderableAttachment
}

private fun collectRenderableAttachments(
    context: Context,
    parts: List<UIMessagePart>,
    fallbackVideoLabel: String,
    fallbackAudioLabel: String,
): List<RenderableAttachment> {
    return buildList {
        parts.forEach { part ->
            val attachmentState = part.chatAttachmentState()
            when (part) {
                is UIMessagePart.Image -> {
                    if (part.url.isNotBlank()) {
                        add(
                            RenderableAttachment.Image(
                                url = part.url,
                                archived = attachmentState != ChatAttachmentState.ACTIVE,
                                label = part.chatAttachmentDisplayName().orEmpty().ifBlank {
                                    resolveAttachmentDisplayName(
                                        context = context,
                                        url = part.url,
                                        fallbackLabel = context.getString(R.string.attachment_image_fallback),
                                    )
                                },
                            )
                        )
                    } else {
                        add(
                            RenderableAttachment.Placeholder(
                                fileName = buildString {
                                    append(part.chatAttachmentDisplayName().orEmpty().ifBlank { "Image" })
                                    append(
                                        when (attachmentState) {
                                            ChatAttachmentState.ARCHIVED -> " (archived)"
                                            else -> ""
                                        }
                                    )
                                },
                                mimeType = part.chatAttachmentMimeHint() ?: "image/*",
                            )
                        )
                    }
                }

                is UIMessagePart.Document -> {
                    if (part.url.isNotBlank() || attachmentState != ChatAttachmentState.ACTIVE) {
                        add(
                            RenderableAttachment.File(
                                url = part.url,
                                fileName = part.chatAttachmentDisplayName().orEmpty().ifBlank {
                                    part.fileName.ifBlank {
                                        resolveAttachmentDisplayName(
                                            context = context,
                                            url = part.url,
                                            fallbackLabel = context.getString(R.string.attachment_file_fallback),
                                        )
                                    }
                                },
                                mimeType = part.chatAttachmentMimeHint() ?: part.mime,
                                archived = attachmentState != ChatAttachmentState.ACTIVE,
                            )
                        )
                    }
                }

                is UIMessagePart.Video -> {
                    if (part.url.isNotBlank() || attachmentState != ChatAttachmentState.ACTIVE) {
                        add(
                            RenderableAttachment.File(
                                url = part.url,
                                fileName = part.chatAttachmentDisplayName().orEmpty().ifBlank {
                                    resolveAttachmentDisplayName(
                                        context = context,
                                        url = part.url,
                                        fallbackLabel = fallbackVideoLabel,
                                    )
                                },
                                mimeType = part.chatAttachmentMimeHint()
                                    ?: context.getFileMimeType(part.url.toUri())
                                    ?: "video/*",
                                archived = attachmentState != ChatAttachmentState.ACTIVE,
                            )
                        )
                    }
                }

                is UIMessagePart.Audio -> {
                    if (part.url.isNotBlank() || attachmentState != ChatAttachmentState.ACTIVE) {
                        add(
                            RenderableAttachment.File(
                                url = part.url,
                                fileName = part.chatAttachmentDisplayName().orEmpty().ifBlank {
                                    resolveAttachmentDisplayName(
                                        context = context,
                                        url = part.url,
                                        fallbackLabel = fallbackAudioLabel,
                                    )
                                },
                                mimeType = part.chatAttachmentMimeHint()
                                    ?: context.getFileMimeType(part.url.toUri())
                                    ?: "audio/*",
                                archived = attachmentState != ChatAttachmentState.ACTIVE,
                            )
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}

private fun resolveAttachmentDisplayName(
    context: Context,
    url: String,
    fallbackLabel: String,
): String {
    val uri = runCatching { url.toUri() }.getOrNull() ?: return fallbackLabel
    val candidate = context.getFileNameFromUri(uri)
        ?.takeIf { it.isNotBlank() }
        ?.takeUnless(::looksLikeGeneratedUploadName)
    return candidate ?: fallbackLabel
}

private fun looksLikeGeneratedUploadName(fileName: String): Boolean {
    val baseName = fileName.substringBeforeLast('.', fileName)
    return Regex(
        pattern = "^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$"
    ).matches(baseName)
}

/**
 * Saves a chat attachment (any type) into the device Downloads folder.
 * HTTP(S) attachments go through the system DownloadManager.
 */
internal fun downloadAttachmentToDownloads(context: Context, url: String, fileName: String) {
    if (url.isBlank()) return
    context.downloadFileToSystem(url, fileName)
}

@Composable
private fun MarkdownPreviewSheet(
    markdown: String,
    onDismissRequest: () -> Unit,
) {
    val context = LocalContext.current
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.markdown_preview),
                    style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = {
                    context.copyMessageToClipboard(
                        me.rerere.ai.ui.UIMessage.assistant(markdown)
                    )
                }) {
                    Text(stringResource(R.string.copy))
                }
            }
            HorizontalDivider()
            // Rendered with the app's own markdown renderer (no WebView, no JS needed).
            com.grexlabs.ai.ui.components.richtext.MarkdownBlock(
                content = markdown,
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            )
        }
    }
}


private data class ChatFileBrand(
    val label: String,
    val start: Color,
    val end: Color,
    val content: Color = Color.White,
)

private val chatImageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "heic")

private fun chatFileExtension(fileName: String): String =
    fileName.substringAfterLast('.', "").lowercase()

private fun chatFileBrand(extension: String, isFolder: Boolean): ChatFileBrand {
    if (isFolder) {
        return ChatFileBrand(
            label = "DIR",
            start = Color(0xFFF9A825),
            end = Color(0xFFFBC02D),
            content = Color(0xFF3E2723),
        )
    }
    return when (extension) {
        "html", "htm" -> ChatFileBrand("HTML", Color(0xFFE44D26), Color(0xFFF16529))
        "css" -> ChatFileBrand("CSS", Color(0xFF1572B6), Color(0xFF33A9DC))
        "js", "mjs", "cjs" -> ChatFileBrand("JS", Color(0xFFF0DB4F), Color(0xFFF7DF1E), Color(0xFF1E1E1E))
        "jsx" -> ChatFileBrand("JSX", Color(0xFF149ECA), Color(0xFF61DAFB), Color(0xFF06283D))
        "ts", "tsx" -> ChatFileBrand("TS", Color(0xFF007ACC), Color(0xFF3178C6))
        "php" -> ChatFileBrand("PHP", Color(0xFF7377AD), Color(0xFF9A9ED1))
        "py" -> ChatFileBrand("PY", Color(0xFF2C5F8A), Color(0xFF3776AB))
        "java" -> ChatFileBrand("JAVA", Color(0xFF007396), Color(0xFF5382A1))
        "kt", "kts" -> ChatFileBrand("KT", Color(0xFF7F52FF), Color(0xFFA97BFF))
        "swift" -> ChatFileBrand("SWIFT", Color(0xFFF05138), Color(0xFFFF7A5C))
        "go" -> ChatFileBrand("GO", Color(0xFF00ADD8), Color(0xFF5DC9E2), Color(0xFF06283D))
        "rs" -> ChatFileBrand("RS", Color(0xFFB7410E), Color(0xFFDEA584), Color(0xFF2B1206))
        "c", "h" -> ChatFileBrand("C", Color(0xFF283593), Color(0xFF5C6BC0))
        "cpp", "cc", "cxx", "hpp" -> ChatFileBrand("C++", Color(0xFF00599C), Color(0xFF3D8FD1))
        "cs" -> ChatFileBrand("C#", Color(0xFF512BD4), Color(0xFF7B5BE6))
        "rb" -> ChatFileBrand("RB", Color(0xFFCC342D), Color(0xFFE05A4F))
        "vue" -> ChatFileBrand("VUE", Color(0xFF41B883), Color(0xFF35495E))
        "sql" -> ChatFileBrand("SQL", Color(0xFF336791), Color(0xFF4A7FA5))
        "sh", "bash", "zsh" -> ChatFileBrand("SH", Color(0xFF4EAA25), Color(0xFF7BC043))
        "yml", "yaml" -> ChatFileBrand("YAML", Color(0xFFC1272D), Color(0xFF6CBE45))
        "json" -> ChatFileBrand("JSON", Color(0xFF3C3C3C), Color(0xFF5A5A5A))
        "xml" -> ChatFileBrand("XML", Color(0xFFF1662A), Color(0xFFFF8A50))
        "md", "markdown" -> ChatFileBrand("MD", Color(0xFF083FA1), Color(0xFF2A5FC4))
        "txt", "log" -> ChatFileBrand("TXT", Color(0xFF607D8B), Color(0xFF90A4AE))
        "pdf" -> ChatFileBrand("PDF", Color(0xFFB30B00), Color(0xFFE53935))
        "zip", "rar", "7z", "tar", "gz" -> ChatFileBrand("ZIP", Color(0xFFBF7F00), Color(0xFFFFB300), Color(0xFF3E2723))
        "doc", "docx" -> ChatFileBrand("DOC", Color(0xFF2B579A), Color(0xFF4A7FC1))
        "xls", "xlsx", "csv" -> ChatFileBrand("XLS", Color(0xFF217346), Color(0xFF4CAF7D))
        "ppt", "pptx" -> ChatFileBrand("PPT", Color(0xFFD24726), Color(0xFFF07B5A))
        "svg" -> ChatFileBrand("SVG", Color(0xFFFFB13B), Color(0xFFFFD54F), Color(0xFF4A2C00))
        "apk" -> ChatFileBrand("APK", Color(0xFF2E7D32), Color(0xFF66BB6A))
        "mp3", "wav", "m4a", "ogg", "flac" -> ChatFileBrand("AUDIO", Color(0xFF00897B), Color(0xFF4DB6AC))
        "mp4", "mkv", "mov", "webm" -> ChatFileBrand("VIDEO", Color(0xFFC2185B), Color(0xFFF06292))
        else -> if (extension in chatImageExtensions) {
            ChatFileBrand("IMG", Color(0xFF7E57C2), Color(0xFFB39DDB))
        } else {
            ChatFileBrand(
                extension.uppercase().take(4).ifBlank { "FILE" },
                Color(0xFF546E7A),
                Color(0xFF78909C),
            )
        }
    }
}

/**
 * A premium file card for a file (or folder) produced by the AI in this turn.
 * Tapping the card opens a preview sheet; the action pill downloads it.
 */
@Composable
private fun ChatGeneratedFileChip(
    file: ChatGeneratedFile,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberPremiumHaptics()
    val extension = remember(file.name) { chatFileExtension(file.name) }
    val brand = remember(extension, file.isFolder) { chatFileBrand(extension, file.isFolder) }
    val sizeLabel = remember(file.uri, file.isFolder) {
        if (file.isFolder) null else context.displayFileSize(file.uri)
    }
    val mimeType = remember(extension) {
        extension.takeIf { it.isNotBlank() }?.let {
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
        }
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 900f),
        label = "generatedFilePress",
    )
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        onClick = {
            haptics.perform(HapticPattern.Pop)
            onOpen()
        },
        modifier = modifier.scale(pressScale),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        interactionSource = interactionSource,
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        listOf(
                            brand.start.copy(alpha = 0.06f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.0f),
                        )
                    )
                )
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(brand.start, brand.end))),
                contentAlignment = Alignment.Center,
            ) {
                if (file.isFolder) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = brand.content,
                        modifier = Modifier.size(24.dp),
                    )
                } else {
                    Text(
                        text = brand.label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        color = brand.content,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = buildString {
                        append(brand.label)
                        append(if (file.isFolder) " folder" else " file")
                        sizeLabel?.let {
                            append("  •  ")
                            append(it)
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    letterSpacing = 0.2.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!file.isFolder) {
                Surface(
                    onClick = {
                        haptics.perform(HapticPattern.Pop)
                        context.downloadFileToSystem(file.uri, file.name, mimeType)
                    },
                    shape = RoundedCornerShape(30.dp),
                    color = accent.copy(alpha = 0.12f),
                    contentColor = accent,
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.common_download),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatFilePreviewSheet(
    file: ChatGeneratedFile,
    onDismissRequest: () -> Unit,
    onOpenExternally: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = rememberPremiumHaptics()
    val extension = remember(file.name) { chatFileExtension(file.name) }
    val brand = remember(extension, file.isFolder) { chatFileBrand(extension, file.isFolder) }
    val mimeType = remember(extension) {
        extension.takeIf { it.isNotBlank() }?.let {
            android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it)
        }
    }
    val isImage = !file.isFolder && extension in chatImageExtensions
    val isHtml = !file.isFolder && extension in setOf("html", "htm")
    val isMarkdown = !file.isFolder && extension in setOf("md", "markdown")
    val isBinaryDocument = !file.isFolder && extension in setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "epub",
    )
    // HTML is rendered by the app WebView (JavaScript enabled), everything textual is
    // previewed inline and binary documents are opened with the system viewer.
    val canPreviewText = !file.isFolder && !isImage && !isHtml && !isBinaryDocument &&
        mimeType?.startsWith("text/") != false
    var previewText by remember(file.uri) { mutableStateOf<String?>(null) }
    var previewError by remember(file.uri) { mutableStateOf<String?>(null) }
    var isLoading by remember(file.uri) { mutableStateOf(canPreviewText) }

    LaunchedEffect(file.uri, canPreviewText) {
        if (!canPreviewText) return@LaunchedEffect
        isLoading = true
        previewError = null
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val uri = Uri.parse(file.uri)
                context.openOwnedUriInputStream(uri)?.use { input ->
                    val limit = 512 * 1024
                    val buffer = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val read = input.read(chunk)
                        if (read <= 0) break
                        val take = minOf(read, limit - total)
                        if (take > 0) buffer.write(chunk, 0, take)
                        total += read
                        if (total >= limit) break
                    }
                    if (total >= limit) {
                        buffer.toString(Charsets.UTF_8.name()) + "\n\n… (preview truncated)"
                    } else {
                        buffer.toString(Charsets.UTF_8.name())
                    }
                }
            }.getOrNull()
        }
        previewText = loaded
        previewError = if (loaded == null) context.getString(R.string.chat_file_download_failed) else null
        isLoading = false
    }

    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(brand.start, brand.end))),
                    contentAlignment = Alignment.Center,
                ) {
                    if (file.isFolder) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = brand.content,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Text(
                            text = brand.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = brand.content,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (file.isFolder) {
                            "Folder"
                        } else {
                            context.displayFileSize(file.uri) ?: brand.label
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!file.isFolder) {
                    TextButton(onClick = {
                        haptics.perform(HapticPattern.Pop)
                        context.downloadFileToSystem(file.uri, file.name, mimeType)
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.common_download))
                    }
                }
            }
            HorizontalDivider()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                when {
                    file.isFolder -> Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = brand.start,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = "Folder created in this chat",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    isImage -> ZoomableAsyncImage(
                        model = file.uri,
                        contentDescription = file.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                    )

                    isHtml -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "Interactive preview opens in the built-in viewer (JavaScript enabled).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        TextButton(onClick = { onOpenExternally() }) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Open interactive preview")
                        }
                    }

                    isMarkdown -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        com.grexlabs.ai.ui.components.richtext.MarkdownBlock(
                            content = previewText ?: "",
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    isBinaryDocument -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = brand.start,
                            modifier = Modifier.size(46.dp),
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = "This document type opens in the system viewer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        TextButton(onClick = { onOpenExternally() }) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Open with…")
                        }
                    }

                    isLoading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }

                    previewText != null -> Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = previewText!!,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    else -> Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = brand.start,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = previewError ?: "Preview is not available for this file type",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Renders generated files only after the reply has finished, revealing each card with
 * a short staggered fade/slide so the response itself stays the focus while streaming.
 * More than [collapsedCount] files are collapsed behind a premium expand control.
 */
@Composable
private fun ChatGeneratedFilesSection(
    files: List<ChatGeneratedFile>,
    visible: Boolean,
    modifier: Modifier = Modifier,
    collapsedCount: Int = 2,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    var revealedCount by remember(files) { mutableStateOf(0) }
    var expanded by remember(files) { mutableStateOf(false) }
    var previewFile by remember(files) { mutableStateOf<ChatGeneratedFile?>(null) }
    val haptics = rememberPremiumHaptics()
    val navController = LocalNavController.current
    val shown = if (expanded || files.size <= collapsedCount) {
        files
    } else {
        files.take(collapsedCount)
    }

    LaunchedEffect(files, visible, expanded) {
        if (!visible || files.isEmpty()) {
            revealedCount = 0
            return@LaunchedEffect
        }
        delay(180)
        shown.indices.forEach { index ->
            revealedCount = index + 1
            delay(90)
        }
    }

    AnimatedVisibility(
        visible = visible && files.isNotEmpty(),
        enter = fadeIn(tween(360, easing = FastOutSlowInEasing)) + expandVertically(
            animationSpec = tween(420, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ),
        exit = fadeOut(tween(200, easing = FastOutLinearInEasing)) +
                shrinkVertically(tween(260, easing = FastOutLinearInEasing)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(
                    animationSpec = tween(360, easing = FastOutSlowInEasing),
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            shown.forEachIndexed { index, file ->
                AnimatedVisibility(
                    visible = index < revealedCount,
                    enter = fadeIn(tween(420, easing = FastOutSlowInEasing)) +
                            slideInVertically(
                                animationSpec = tween(460, easing = FastOutSlowInEasing),
                                initialOffsetY = { it / 3 },
                            ) +
                            scaleIn(
                                initialScale = 0.92f,
                                animationSpec = tween(460, easing = FastOutSlowInEasing),
                            ),
                    exit = fadeOut(tween(240, easing = FastOutLinearInEasing)) +
                            slideOutVertically(
                                animationSpec = tween(280, easing = FastOutLinearInEasing),
                                targetOffsetY = { it / 4 },
                            ) +
                            shrinkVertically(tween(280, easing = FastOutLinearInEasing)),
                ) {
                    ChatGeneratedFileChip(
                        file = file,
                        onOpen = { previewFile = file },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (files.size > collapsedCount) {
                val hiddenCount = files.size - collapsedCount
                AnimatedVisibility(visible = revealedCount >= shown.size) {
                    val chevronRotation by animateFloatAsState(
                        targetValue = if (expanded) 180f else 0f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
                        label = "fileListChevron",
                    )
                    val accent = MaterialTheme.colorScheme.primary
                    Surface(
                        onClick = {
                            haptics.perform(HapticPattern.Pop)
                            val next = !expanded
                            expanded = next
                            onExpandedChange(next)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            accent.copy(alpha = 0.22f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            accent.copy(alpha = 0.10f),
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                                        )
                                    )
                                )
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(18.dp)
                                    .graphicsLayer { rotationZ = chevronRotation },
                                tint = accent,
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = if (expanded) {
                                    "Show less"
                                } else {
                                    "Show $hiddenCount more file${if (hiddenCount == 1) "" else "s"}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.2.sp,
                                color = accent,
                            )
                            if (!expanded) {
                                Spacer(modifier = Modifier.size(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accent.copy(alpha = 0.14f),
                                ) {
                                    Text(
                                        text = files.size.toString(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    previewFile?.let { file ->
        val context = LocalContext.current
        ChatFilePreviewSheet(
            file = file,
            onDismissRequest = { previewFile = null },
            onOpenExternally = {
                val extension = chatFileExtension(file.name)
                if (extension == "html" || extension == "htm") {
                    val html = runCatching {
                        context.openOwnedUriInputStream(Uri.parse(file.uri))?.use {
                            it.readBytes().decodeToString()
                        }
                    }.getOrNull().orEmpty()
                    if (html.isNotBlank()) {
                        navController.navigate(Screen.WebView(content = html.base64Encode()))
                    }
                } else {
                    val mime = android.webkit.MimeTypeMap.getSingleton()
                        .getMimeTypeFromExtension(extension)
                    context.openAttachmentUri(Uri.parse(file.uri), mime)
                }
            },
        )
    }
}

internal fun Context.displayFileSize(url: String): String? {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
    val bytes = runCatching {
        when (uri.scheme) {
            "file" -> uri.toFile().takeIf { it.isFile }?.length()
            "content" -> contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            else -> null
        }
    }.getOrNull() ?: return null
    if (bytes <= 0L) return null
    return android.text.format.Formatter.formatShortFileSize(this, bytes)
}

internal data class ChatGeneratedFile(
    val name: String,
    val uri: String,
    val isFolder: Boolean = false,
)

/**
 * Finds files the AI created in this chat, both from tool results (automatic tagging) and
 * from markdown links in the reply. Accepts the parts of every message in the turn so tool
 * results living in a separate TOOL message are included.
 */
internal fun extractCreatedFiles(
    parts: List<me.rerere.ai.ui.UIMessagePart>,
): List<ChatGeneratedFile> {
    val files = LinkedHashMap<String, ChatGeneratedFile>()
    parts.filterIsInstance<me.rerere.ai.ui.UIMessagePart.ToolResult>()
        .forEach { result ->
            // Tool results are usually a JSON object, but some providers wrap them in a
            // JSON string. Accept both so the file card never gets lost.
            val payload = when (val content = result.content) {
                is kotlinx.serialization.json.JsonObject -> content
                is kotlinx.serialization.json.JsonPrimitive -> content.content
                    .takeIf { it.isNotBlank() }
                    ?.let { runCatching { kotlinx.serialization.json.Json.parseToJsonElement(it).jsonObject }.getOrNull() }

                else -> null
            } ?: return@forEach
            if (payload["success"]?.jsonPrimitive?.booleanOrNull == false) return@forEach
            if (payload["isDirectory"]?.jsonPrimitive?.booleanOrNull == true) return@forEach

            val createdPath = payload["created"]?.jsonPrimitive?.contentOrNull
                ?.takeIf { result.toolName == "workspace_make_dir" || result.toolName == "make_dir" }
            if (createdPath != null) {
                val folderPath = createdPath.trimEnd('/')
                val name = folderPath.substringAfterLast('/').ifBlank { folderPath }
                files.putIfAbsent(
                    "folder:$folderPath",
                    ChatGeneratedFile(name = name, uri = "", isFolder = true),
                )
                return@forEach
            }

            // Any tool that returns a file uri is treated as a created file, no matter
            // what the tool is called.
            val uri = payload["uri"]?.jsonPrimitive?.contentOrNull
                ?: payload["path"]?.jsonPrimitive?.contentOrNull?.let { "file://$it" }
                ?: return@forEach
            if (!uri.startsWith("file://") && !uri.startsWith("content://")) return@forEach
            val name = payload["file_name"]?.jsonPrimitive?.contentOrNull
                ?: payload["name"]?.jsonPrimitive?.contentOrNull
                ?: uri.substringAfterLast('/')
            files.putIfAbsent(uri, ChatGeneratedFile(name = name, uri = uri))
        }
    val (linked, _) = extractChatFileLinks(
        parts.filterIsInstance<me.rerere.ai.ui.UIMessagePart.Text>()
            .joinToString("\n") { it.text }
    )
    linked.forEach { (name, uri) ->
        files.putIfAbsent(uri, ChatGeneratedFile(name = name, uri = uri))
    }
    return files.values.toList()
}

/**
 * Finds links to files the AI created in this chat (`[name](file:///...)`)
 * and returns them separately so they can be rendered as download chips.
 * Inline file links are removed from the text so only the file cards remain.
 */
internal fun extractChatFileLinks(text: String): Pair<List<Pair<String, String>>, String> {
    val pattern = Regex("""(?<!!)\[([^\]]+)]\(\s*<?(file:/[^)\s>]+)>?(?:\s+"[^"]*")?\s*\)""")
    val files = mutableListOf<Pair<String, String>>()
    val withoutLinks = pattern.replace(text) { match ->
        val name = match.groupValues[1]
        val uri = match.groupValues[2]
        val existing = files.firstOrNull { it.second == uri }
        if (existing == null) files += name to uri
        ""
    }
    // Markdown autolinks: <file:///...>
    val autolinkPattern = Regex("""<file:/{1,3}[^>\s]+>""")
    val withoutAutolinks = autolinkPattern.replace(withoutLinks) { match ->
        val uri = match.value.removeSurrounding("<", ">")
        val name = uri.substringAfterLast('/').ifBlank { "file" }
        if (files.none { it.second == uri }) files += name to uri
        ""
    }
    // Bare file URIs must not stay in the text as clickable links either.
    val barePattern = Regex("""(?<![(<])\bfile:/{1,3}[^\s)\]<>},"]+""")
    val cleaned = barePattern.replace(withoutAutolinks) { match ->
        val uri = match.value
        val name = uri.substringAfterLast('/').ifBlank { "file" }
        if (files.none { it.second == uri }) files += name to uri
        ""
    }
    return files to cleaned.trim()
}

/**
 * Removes inline mentions of generated files (e.g. "at index.html") from the reply text.
 * The files themselves are shown as premium file cards, so the prose stays clean.
 */
private fun stripInlineFileMentions(text: String, fileNames: List<String>): String {
    if (fileNames.isEmpty() || text.isBlank()) return text
    var result = text
    fileNames.forEach { name ->
        if (name.isBlank()) return@forEach
        val escaped = Regex.escape(name)
        // `index.html` in inline code
        result = result.replace(Regex("`$escaped`"), "")
        // (index.html)
        result = result.replace(Regex("\\($escaped\\)"), "")
        // "at index.html", "in index.html", "as index.html", ...
        result = result.replace(
            Regex("\\b(at|in|into|as|into)\\s+$escaped\\b", RegexOption.IGNORE_CASE),
            "",
        )
    }
    return result.trim()
}

/**
 * Saves the assistant message as a markdown file in the public Downloads folder.
 */
private fun saveMessageAsFile(context: Context, message: me.rerere.ai.ui.UIMessage) {
    val text = message.parts
        .filterIsInstance<UIMessagePart.Text>()
        .joinToString("\n\n") { it.text }
        .trim()
    if (text.isEmpty()) return
    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.getDefault())
        .format(java.util.Date())
    val fileName = "chat-message-$stamp.md"
    val file = java.io.File(context.cacheDir, "chat_exports/$fileName").apply {
        parentFile?.mkdirs()
        writeText(text)
    }
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
        context.saveToDownloads(Uri.fromFile(file), fileName, "text/markdown")
    }
}

/**
 * A small round "uploading / thinking" indicator shown in the corner of an attachment
 * while the model is processing the message that carries it.
 */
@Composable
private fun AttachmentCornerSpinner(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "attachmentCornerSpinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = LinearEasing),
        ),
        label = "attachmentCornerSpinnerRotation",
    )
    val arcColor = MaterialTheme.colorScheme.inverseOnSurface
    Box(
        modifier = modifier
            .size(18.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(11.dp)) {
            rotate(rotation) {
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = 100f,
                    useCenter = false,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
private fun AttachmentRow(
    attachments: List<RenderableAttachment>,
    alignEnd: Boolean,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
) {
    if (attachments.isEmpty()) return

    val context = LocalContext.current
    val haptics = rememberPremiumHaptics()
    val saturationMatrix = remember {
        android.graphics.ColorMatrix().apply { setSaturation(0f) }
    }
    val colorFilter = remember(saturationMatrix) {
        android.graphics.ColorMatrixColorFilter(saturationMatrix)
    }
    val grayscalePaint = remember(colorFilter) {
        android.graphics.Paint().apply {
            this.colorFilter = colorFilter
        }
    }

    LastChatMessageAttachmentRow(
        alignEnd = alignEnd,
        modifier = modifier,
    ) {
        items(
            items = attachments,
            key = { attachment -> attachment.hashCode() }
        ) { attachment ->
            when (attachment) {
                is RenderableAttachment.Image -> {
                    val archivedModifier = if (attachment.archived) {
                        Modifier
                            .graphicsLayer { alpha = 0.99f }
                            .drawWithContent {
                                drawIntoCanvas { canvas ->
                                    canvas.nativeCanvas.saveLayer(null, grayscalePaint)
                                    drawContent()
                                    canvas.nativeCanvas.restore()
                                }
                            }
                            .graphicsLayer(alpha = 0.72f)
                    } else {
                        Modifier
                    }
                    val isAssistantAttachment = !alignEnd
                    Box {
                        ZoomableAsyncImage(
                            model = attachment.url,
                            contentDescription = null,
                            contentScale = if (isAssistantAttachment) ContentScale.Fit else ContentScale.Crop,
                            modifier = if (isAssistantAttachment) {
                                Modifier
                                    .clip(MaterialTheme.shapes.large)
                                    .fillMaxWidth()
                                    .heightIn(min = 200.dp, max = 480.dp)
                                    .then(archivedModifier)
                            } else {
                                Modifier
                                    .clip(MaterialTheme.shapes.medium)
                                    .size(72.dp)
                                    .then(archivedModifier)
                            }
                        )
                        // ChatGPT-style corner spinner while the attachment is still
                        // being processed by the assistant.
                        if (loading && !isAssistantAttachment) {
                            AttachmentCornerSpinner(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp),
                            )
                        }
                    }
                }

                is RenderableAttachment.File -> {
                    Box(modifier = Modifier.size(72.dp)) {
                        LastChatDocumentAttachmentTile(
                            fileName = if (attachment.archived && attachment.url.isBlank()) {
                                "${attachment.fileName} (archived)"
                            } else {
                                attachment.fileName
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(alpha = if (attachment.archived) 0.72f else 1f),
                            onClick = {
                                if (attachment.url.isNotBlank()) {
                                    haptics.perform(HapticPattern.Pop)
                                    context.openAttachmentUri(
                                        uri = attachment.url.toUri(),
                                        mimeType = attachment.mimeType,
                                    )
                                }
                            }
                        )
                        if (loading && !alignEnd) {
                            AttachmentCornerSpinner(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp),
                            )
                        }
                        // Small download button: saves the file to the device.
                        IconButton(
                            onClick = {
                                haptics.perform(HapticPattern.Pop)
                                downloadAttachmentToDownloads(context, attachment.url, attachment.fileName)
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = stringResource(R.string.common_download),
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is RenderableAttachment.Placeholder -> {
                    LastChatDocumentAttachmentTile(
                        fileName = attachment.fileName,
                        modifier = Modifier
                            .size(72.dp)
                            .graphicsLayer(alpha = 0.72f),
                    )
                }
            }
        }
    }
}

/**
 * Build timeline entries from message parts.
 */
internal fun buildTimelineEntries(
    parts: List<UIMessagePart>,
    annotations: List<UIMessageAnnotation> = emptyList(),
    loading: Boolean = false,
): List<TimelineEntry> {
    val entries = mutableListOf<TimelineEntry>()
    val memoryTools = setOf("create_memory", "edit_memory", "delete_memory")
    val ocrAnnotations = annotations.filterIsInstance<UIMessageAnnotation.OcrActivity>()
    val usedEntryIds = mutableSetOf<String>()

    fun reserveEntryId(base: String): String {
        if (usedEntryIds.add(base)) return base
        var suffix = 2
        while (!usedEntryIds.add("${base}_$suffix")) {
            suffix++
        }
        return "${base}_$suffix"
    }

    ocrAnnotations.forEachIndexed { index, annotation ->
        entries.add(
            TimelineEntry.Ocr(
                id = reserveEntryId("ocr_$index"),
                source = annotation.source,
                fileName = annotation.fileName,
                pageNumbers = annotation.pageNumbers,
                isInProgress = loading,
            )
        )
    }

    val toolCallMatches = matchToolCallsToResults(parts).iterator()

    parts.forEachIndexed { partIndex, part ->
        when (part) {
            is UIMessagePart.Reasoning -> {
                val durationMs = if (part.finishedAt != null) {
                    (part.finishedAt!! - part.createdAt).inWholeMilliseconds
                } else if (!loading) {
                    (kotlin.time.Clock.System.now() - part.createdAt).inWholeMilliseconds.coerceAtLeast(0L)
                } else 0L
                
                entries.add(TimelineEntry.Reasoning(
                    id = reserveEntryId("reasoning_${entries.size}"),
                    content = part.reasoning,
                    durationMs = durationMs,
                    title = part.title,
                    isInProgress = loading && part.finishedAt == null
                ))
            }
            is UIMessagePart.ToolCall -> {
                val result = toolCallMatches.next().result
                val resolvedToolName = resolveActivityToolName(part.toolName, part.arguments)
                if (resolvedToolName in memoryTools) {
                    val entry = buildMemoryTimelineEntry(part, result)
                    entries.add(entry.copy(id = reserveEntryId(entry.id)))
                } else {
                    val argumentsJson = result?.arguments ?: parseJsonObjectOrNull(part.arguments)
                    val resultJson = result?.content
                    val rawId = part.toolCallId.takeIf { it.isNotBlank() } ?: partIndex.toString()
                    entries.add(TimelineEntry.ToolCall(
                        id = reserveEntryId("tool_$rawId"),
                        toolName = resolvedToolName,
                        displayName = getToolDisplayName(resolvedToolName),
                        argumentsText = part.arguments,
                        resultText = result?.content?.toString(),
                        argumentsJson = argumentsJson,
                        resultJson = resultJson,
                        isLoading = result == null && part.approvalState !is ToolApprovalState.Pending
                    ))
                }
            }
            else -> {}
        }
    }

    return entries
}

private fun buildMemoryTimelineEntry(
    call: UIMessagePart.ToolCall,
    result: UIMessagePart.ToolResult?
): TimelineEntry.MemoryAction {
    val toolName = resolveActivityToolName(call.toolName, call.arguments)
    val operation = when (toolName) {
        "create_memory" -> MemoryOperation.CREATE
        "edit_memory" -> MemoryOperation.EDIT
        "delete_memory" -> MemoryOperation.DELETE
        else -> MemoryOperation.CREATE
    }
    val resultObj = result?.content as? JsonObject
    val argsObj = (result?.arguments as? JsonObject) ?: parseJsonObjectOrNull(call.arguments)

    val memoryId = resultObj?.get("id")?.jsonPrimitiveOrNull?.intOrNull
        ?: argsObj?.get("id")?.jsonPrimitiveOrNull?.intOrNull
    val content = resultObj?.get("content")?.jsonPrimitiveOrNull?.contentOrNull
        ?: argsObj?.get("content")?.jsonPrimitiveOrNull?.contentOrNull
    val previousContent = resultObj?.get("before_content")?.jsonPrimitiveOrNull?.contentOrNull
    val memoryType = resultObj?.get("type")?.jsonPrimitiveOrNull?.intOrNull
    val timestamp = resultObj?.get("timestamp")?.jsonPrimitiveOrNull?.longOrNull

    return TimelineEntry.MemoryAction(
        id = "memory_${call.toolCallId.takeIf { it.isNotBlank() } ?: toolName}",
        toolName = toolName,
        operation = operation,
        memoryId = memoryId,
        content = content,
        previousContent = previousContent,
        memoryType = memoryType,
        timestamp = timestamp,
        isLoading = result == null
    )
}

private fun parseJsonObjectOrNull(raw: String): JsonObject? {
    return parseJsonElementWithRecovery(raw) as? JsonObject
}

private data class ToolCallMatch(
    val call: UIMessagePart.ToolCall,
    val result: UIMessagePart.ToolResult?
)

private fun matchToolCallsToResults(parts: List<UIMessagePart>): List<ToolCallMatch> {
    val resultQueues = parts
        .filterIsInstance<UIMessagePart.ToolResult>()
        .groupBy { toolResultMatchKey(it.toolCallId, it.toolName) }
        .mapValues { (_, results) -> ArrayDeque(results) }

    return parts.filterIsInstance<UIMessagePart.ToolCall>().map { call ->
        val key = toolResultMatchKey(
            toolCallId = call.toolCallId,
            toolName = resolveActivityToolName(call.toolName, call.arguments)
        )
        ToolCallMatch(
            call = call,
            result = resultQueues[key]?.removeFirstOrNull()
        )
    }
}

private fun toolResultMatchKey(toolCallId: String, toolName: String): String {
    return toolCallId.takeIf { it.isNotBlank() } ?: "blank:${toolName.ifBlank { "unknown" }}"
}

/**
 * Get display name for a tool.
 */
private fun getToolDisplayName(toolName: String): String {
    return when (toolName) {
        "search_web" -> "Searching web"
        "search_memory" -> "Recalling memories"
        "scrape_web" -> "Reading page"
        "eval_python" -> "Running Python"
        "pip_install" -> "Installing packages"
        "write_sandbox_file" -> "Writing file"
        "read_sandbox_file" -> "Reading file"
        "list_sandbox_files" -> "Listing files"
        "delete_sandbox_file" -> "Deleting file"
        "workspace_read_file" -> "Reading workspace file"
        "workspace_write_file" -> "Writing workspace file"
        "workspace_edit_file" -> "Editing workspace file"
        "workspace_shell" -> "Running workspace command"
        "workspace_view_image" -> "Viewing workspace image"
        "create_memory" -> "Creating memory"
        "edit_memory" -> "Editing memory"
        "delete_memory" -> "Deleting memory"
        "ask_user" -> "Asking a question"
        "manage_skills" -> "Managing skills"
        else -> toolName.replace("_", " ").replaceFirstChar { it.uppercase() }
    }
}

/**
 * Determine the current activity state from message parts.
 */
internal fun deriveActivityState(
    parts: List<UIMessagePart>,
    annotations: List<UIMessageAnnotation> = emptyList(),
    loading: Boolean
): ActivityState {
    val reasoningParts = parts.filterIsInstance<UIMessagePart.Reasoning>()
    val toolCalls = parts.filterIsInstance<UIMessagePart.ToolCall>()
    val toolCallMatches = matchToolCallsToResults(parts)
    val ocrAnnotations = annotations.filterIsInstance<UIMessageAnnotation.OcrActivity>()
    
    // Only count text AFTER the last tool-related part as "currently replying"
    // This prevents text from before tool calls (e.g. "Let me run that for you") 
    // from causing a "Replying" state during/between tool calls
    val lastToolIndex = parts.indexOfLast { it is UIMessagePart.ToolCall || it is UIMessagePart.ToolResult }
    val hasRecentText = parts.drop(lastToolIndex + 1)
        .filterIsInstance<UIMessagePart.Text>()
        .any { it.text.isNotBlank() }
        
    if (!loading) {
        // Generation complete - determine what to show based on activities
        val totalReasoningMs = reasoningParts.sumOf { r ->
            if (r.finishedAt != null) {
                (r.finishedAt!! - r.createdAt).inWholeMilliseconds
            } else 0L
        }
        
        // Group tools by CATEGORY (Python, Search, etc.) not individual tool names
        val toolCategories = toolCalls
            .map { categorizeToolName(resolveActivityToolName(it.toolName, it.arguments)) }
            .distinct()
        
        val hasReasoning = totalReasoningMs > 0 || reasoningParts.isNotEmpty()
        val hasTools = toolCategories.isNotEmpty()
        val hasOcr = ocrAnnotations.isNotEmpty()
        
        // Count distinct activity categories (not individual tools)
        val activityCount = (if (hasReasoning) 1 else 0) + (if (hasOcr) 1 else 0) + toolCategories.size

        return when {
            activityCount == 0 -> ActivityState.Hidden  // No activities, hide pill
            activityCount == 1 && hasReasoning -> ActivityState.CompletedSingle(
                type = ActivityType.REASONING,
                durationMs = totalReasoningMs
            )
            activityCount == 1 && hasOcr -> ActivityState.CompletedSingle(
                type = ActivityType.OCR,
                count = ocrAnnotations.size,
            )
            activityCount == 1 && hasTools -> ActivityState.CompletedSingle(
                type = toolCategories.first(),
                toolName = resolveActivityToolName(toolCalls.first().toolName, toolCalls.first().arguments),
                displayName = getToolDisplayName(
                    resolveActivityToolName(toolCalls.first().toolName, toolCalls.first().arguments)
                ),
                count = toolCalls.size  // Pass total count of tool calls
            )
            else -> ActivityState.CompletedMultiple(
                reasoningDurationMs = if (hasReasoning) totalReasoningMs else null,
                activityTypes = buildList {
                    if (hasOcr) {
                        add(ActivityType.OCR)
                    }
                    addAll(toolCategories)
                }
            )
        }
    }
    
    // Check for active reasoning
    val activeReasoning = reasoningParts.lastOrNull { it.finishedAt == null }
    if (activeReasoning != null) {
        return ActivityState.Reasoning(
            startTimeMs = activeReasoning.createdAt.toEpochMilliseconds(),
            title = activeReasoning.title,
            reasoningText = activeReasoning.reasoning
        )
    }
    
    // Check for active tool calls (tool call without matching result)
    val activeTool = toolCallMatches.lastOrNull { it.result == null }?.call
    if (activeTool != null) {
        val resolvedToolName = resolveActivityToolName(activeTool.toolName, activeTool.arguments)
        return ActivityState.ToolUse(
            toolName = resolvedToolName,
            displayName = getToolDisplayName(resolvedToolName),
            startTimeMs = System.currentTimeMillis()
        )
    }
    
    // Check if we have any text AFTER the last tool activity
    if (hasRecentText) {
        // Text is being generated after all tools completed - show "Replying" state
        return ActivityState.Replying
    }

    if (ocrAnnotations.isNotEmpty()) {
        return ActivityState.Ocr
    }
    
    return ActivityState.Waiting
}

/**
 * Redesigned ChatMessage component for a GROUP of consecutive messages.
 * 
 * For user message turns: Right-aligned bubbles, long-press for menu
 * For assistant message turns: 
 *   - Name + Avatar row at the top
 *   - Activity Pill below name
 *   - Stacked message bubbles with grouped corners
 *   - Token stats and action buttons at bottom
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatMessageTurn(
    group: MessageTurnGroup,
    isLastTurn: Boolean,
    onCitationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    loading: Boolean = false,
    model: Model? = null,
    assistant: Assistant? = null,
    onFork: (MessageNode) -> Unit = {},
    onRegenerate: (MessageNode) -> Unit = {},
    onEdit: (MessageNode) -> Unit = {},
    onDelete: (MessageNode) -> Unit = {},
    onUpdate: (MessageNode) -> Unit = {},
    showRegenerate: Boolean,
    onEditLorebookEntry: ((me.rerere.ai.ui.UsedLorebookEntry) -> Unit)? = null,
    onModeClick: ((me.rerere.ai.ui.UsedMode) -> Unit)? = null,
    onMemoryClick: ((me.rerere.ai.ui.UsedMemory) -> Unit)? = null,
    onExpandedStreamingCodeBlockChanged: (() -> Unit)? = null,
    onRequestScrollIntoView: (() -> Unit)? = null,
) {
    val settings = LocalSettings.current
    val context = LocalContext.current
    val navController = LocalNavController.current
    val colorScheme = MaterialTheme.colorScheme
    val effectiveDisplay = settings.getEffectiveDisplaySetting(assistant)
    val ttsProviderOverride = remember(
        settings.ttsProviders,
        settings.selectedTTSVoiceId,
        settings.selectedTTSProviderId,
        assistant?.ttsVoiceId,
    ) {
        settings.getEffectiveTTSProvider(assistant)
    }
    val textStyle = LocalTextStyle.current.copy(
        fontSize = LocalTextStyle.current.fontSize * effectiveDisplay.fontSizeRatio,
        lineHeight = LocalTextStyle.current.lineHeight * effectiveDisplay.fontSizeRatio
    )
    val configuration = LocalConfiguration.current
    val maxBubbleWidth = (configuration.screenWidthDp * 0.85f).dp
    
    // State for sheets
    var showActionsSheet by remember { mutableStateOf(false) }
    var showSelectCopySheet by remember { mutableStateOf(false) }
    var showMarkdownPreview by remember { mutableStateOf(false) }
    var timelineOpen by remember { mutableStateOf(false) }
    var timelineOpenRequest by remember { mutableStateOf<TimelineOpenRequest?>(null) }
    var showUserDropdown by remember { mutableStateOf(false) }
    var actionsExpanded by remember { mutableStateOf(false) }
    var showUserToolbar by remember { mutableStateOf(false) }  // User message toolbar visibility
    
    // Activity state from all nodes in the group. Use cheap primitive signatures as
    // remember keys; using MessageTurnGroup or MessageNode keys can structurally
    // compare large JsonElement tool payloads on the UI thread.
    val isTimelineLive = loading && isLastTurn
    val includeReasoningText = timelineOpen || effectiveDisplay.reasoningPreviewEnabled
    val activitySignature = group.activityStateSignature(
        loading = isTimelineLive,
        includeReasoningText = includeReasoningText
    )
    val activityState = remember(activitySignature) {
        deriveActivityState(
            parts = group.allParts,
            annotations = group.allAnnotations,
            loading = isTimelineLive,
        )
    }

    // Timeline entries are deferred until the timeline is actually opened.
    // The compact activity pill uses `activityState` (always computed above), not
    // `timelineEntries`, so returning emptyList() while closed is invisible.
    val timelineSignature = if (timelineOpen) group.timelineEntriesSignature(isTimelineLive) else 0L
    val timelineEntries = remember(timelineOpen, timelineSignature) {
        if (timelineOpen) {
            buildTimelineEntries(
                parts = group.allParts,
                annotations = group.allAnnotations,
                loading = isTimelineLive,
            )
        } else {
            emptyList()
        }
    }

    // Actions should target the visible assistant content node instead of blindly using lastNode,
    // because the last node in a turn can be a tool node.
    val actionTargetNode = group.filteredNodes
        .asReversed()
        .firstOrNull { node ->
            node.currentMessage.parts.any { part ->
                part is UIMessagePart.Text || part is UIMessagePart.Reasoning || part is UIMessagePart.Thinking
            }
        }
        ?: group.filteredNodes.lastOrNull()
        ?: group.lastNode
    
    ProvideTextStyle(textStyle) {
        when (group.role) {
            MessageRole.USER -> {
                val context = androidx.compose.ui.platform.LocalContext.current
                UserMessageTurn(
                    group = group,
                    assistant = assistant,
                    maxWidth = maxBubbleWidth,
                    showToolbar = showUserToolbar,
                    onToggleToolbar = { showUserToolbar = !showUserToolbar },
                    onCopy = { context.copyMessageToClipboard(group.lastNode.currentMessage) },
                    onRegenerate = { onRegenerate(group.lastNode) },
                    onOpenMenu = { showActionsSheet = true },
                    showRegenerate = showRegenerate,
                    loading = loading && isLastTurn,
                    isLastTurn = isLastTurn,
                    modifier = modifier
                )
            }
            
            MessageRole.ASSISTANT -> {
                AssistantMessageTurn(
                    group = group,
                    assistant = assistant,
                    model = model,
                    activityState = activityState,
                    loading = loading && isLastTurn,
                    isLastTurn = isLastTurn,
                    actionsExpanded = actionsExpanded,
                    maxWidth = maxBubbleWidth,
                    showTokenUsage = effectiveDisplay.showTokenUsage,
                    showAssistantBubbles = effectiveDisplay.showAssistantBubbles,
                    timelineEntries = timelineEntries,
                    timelineOpen = timelineOpen,
                    initialTimelineOpenRequest = timelineOpenRequest,
                    onCitationClick = onCitationClick,
                    onActivityPillClick = { type ->
                        if (activityState is ActivityState.Hidden) return@AssistantMessageTurn
                        if (timelineOpen && timelineOpenRequest?.focusType == type) {
                            timelineOpen = false
                        } else {
                            timelineOpenRequest = TimelineOpenRequest(
                                focusType = type,
                                openMode = if (isTimelineLive) {
                                    TimelineOpenMode.FocusCurrent
                                } else {
                                    TimelineOpenMode.Collapsed
                                }
                            )
                            timelineOpen = true
                        }
                    },
                    onTimelineDismiss = { timelineOpen = false },
                    onBubbleClick = {
                        if (timelineOpen) {
                            timelineOpen = false
                        } else if (isLastTurn) {
                            showActionsSheet = true
                        } else {
                            actionsExpanded = !actionsExpanded
                        }
                    },
                    onRegenerate = { onRegenerate(group.lastNode) },
                    onUpdate = onUpdate,
                    onOpenActionSheet = { showActionsSheet = true },
                    showRegenerate = showRegenerate,
                    onEditLorebookEntry = onEditLorebookEntry,
                    onModeClick = onModeClick,
                    onMemoryClick = onMemoryClick,
                    onExpandedStreamingCodeBlockChanged = onExpandedStreamingCodeBlockChanged,
                    onRequestScrollIntoView = onRequestScrollIntoView,
                    ttsProviderOverride = ttsProviderOverride,
                    modifier = modifier
                )
            }
            
            else -> { /* System messages not rendered */ }
        }
    }
    
    if (showActionsSheet) {
        ChatMessageActionsSheet(
            message = actionTargetNode.currentMessage,
            onEdit = { onEdit(actionTargetNode) },
            onDelete = { onDelete(actionTargetNode) },
            onFork = { onFork(actionTargetNode) },
            model = model,
            onSelectAndCopy = { showSelectCopySheet = true },
            onMarkdownPreview = { showMarkdownPreview = true },
            onSaveAsFile = {
                saveMessageAsFile(context, actionTargetNode.currentMessage)
            },
            onWebViewPreview = {
                val markdown = actionTargetNode.currentMessage.parts
                    .filterIsInstance<UIMessagePart.Text>()
                    .joinToString(separator = "\n\n") { it.text }
                    .trim()
                if (markdown.isNotEmpty()) {
                    val html = buildMarkdownPreviewHtml(context, markdown, colorScheme)
                    navController.navigate(Screen.WebView(content = html.base64Encode()))
                }
            },
            onDismissRequest = { showActionsSheet = false }
        )
    }
    
    if (showSelectCopySheet) {
        ChatMessageCopySheet(
            message = actionTargetNode.currentMessage,
            onDismissRequest = { showSelectCopySheet = false }
        )
    }

    if (showMarkdownPreview) {
        val previewMarkdown = actionTargetNode.currentMessage.parts
            .filterIsInstance<UIMessagePart.Text>()
            .joinToString(separator = "\n\n") { it.text }
            .trim()
        MarkdownPreviewSheet(
            markdown = previewMarkdown,
            onDismissRequest = { showMarkdownPreview = false },
        )
    }
}

/**
 * User message turn - right-aligned stacked bubbles.
 * Tap to show/hide action toolbar.
 */
@Composable
private fun UserMessageTurn(
    group: MessageTurnGroup,
    assistant: Assistant?,
    maxWidth: androidx.compose.ui.unit.Dp,
    showToolbar: Boolean,
    onToggleToolbar: () -> Unit,
    onCopy: () -> Unit,
    onRegenerate: () -> Unit,
    onOpenMenu: () -> Unit,
    showRegenerate: Boolean,
    loading: Boolean = false,
    isLastTurn: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val defaultVideoLabel = stringResource(R.string.chat_message_attachment_video)
    val defaultAudioLabel = stringResource(R.string.chat_message_attachment_audio)
    val haptics = rememberPremiumHaptics()
    val attachmentSignature = group.attachmentsSignature()
    val attachments = remember(attachmentSignature, defaultVideoLabel, defaultAudioLabel, context) {
        collectRenderableAttachments(
            context = context,
            parts = group.filteredNodes.flatMap { it.currentMessage.parts },
            fallbackVideoLabel = defaultVideoLabel,
            fallbackAudioLabel = defaultAudioLabel,
        )
    }
    
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AttachmentRow(
            attachments = attachments,
            alignEnd = true,
            loading = loading && isLastTurn,
        )
        
        // Message bubbles
        group.filteredNodes.forEachIndexed { nodeIndex, node ->
            val textParts = node.currentMessage.parts.filterIsInstance<UIMessagePart.Text>()
            textParts.forEachIndexed { partIndex, part ->
                // Calculate bubble position based on overall position in group
                val isFirst = nodeIndex == 0 && partIndex == 0
                val isLast = nodeIndex == group.filteredNodes.lastIndex && partIndex == textParts.lastIndex
                val totalBubbles = group.filteredNodes.sumOf { n ->
                    n.currentMessage.parts.filterIsInstance<UIMessagePart.Text>().size 
                }
                val position = when {
                    totalBubbles == 1 -> BubblePosition.SINGLE
                    isFirst -> BubblePosition.FIRST
                    isLast -> BubblePosition.LAST
                    else -> BubblePosition.MIDDLE
                }
                
                GroupedMessageBubble(
                    position = position,
                    role = BubbleRole.USER,
                    modifier = Modifier.widthIn(max = maxWidth),
                    onClick = {
                        haptics.perform(HapticPattern.Pop)
                        onToggleToolbar()
                    }
                ) {
                    val userNickname = settings.displaySetting.userNickname
                    val displayContent = remember(part.text, assistant, userNickname) {
                        part.text
                            .replacePersonaPlaceholders(
                                assistant = assistant,
                                userNickname = userNickname,
                            )
                            .replaceRegexes(
                                assistant = assistant,
                                scope = AssistantAffectScope.USER,
                                visual = true,
                            )
                    }
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        MarkdownBlock(
                            workspaceId = assistant?.workspaceId?.toString(),
                            content = displayContent,
                            paragraphSpacing = 12.dp,
                            onClickCitation = {}
                        )
                    }
                }
            }
        }
        
        // Toolbar - appears on tap
        AnimatedVisibility(
            visible = showToolbar,
            enter = expandVertically(
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)
            ) + fadeIn(),
            exit = shrinkVertically(
                animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)
            ) + fadeOut()
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 4.dp)
            ) {
                // Copy button
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable {
                            haptics.perform(HapticPattern.Pop)
                            onCopy()
                        }
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.copy),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                
                // Regenerate button
                if (showRegenerate) {
                    Box(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .clickable {
                                haptics.perform(HapticPattern.Pop)
                                onRegenerate()
                            }
                            .padding(8.dp)
                    ) {
                        Icon(
                            imageVector = androidx.compose.material.icons.Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.regenerate),
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                
                // More options button
                Box(
                    modifier = Modifier
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable {
                            haptics.perform(HapticPattern.Pop)
                            onOpenMenu()
                        }
                        .padding(8.dp)
                ) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.MoreHoriz,
                        contentDescription = stringResource(R.string.more_options),
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Assistant message turn - name + avatar at top, activity pill, stacked bubbles.
 */
@Composable
private fun AssistantMessageTurn(
    group: MessageTurnGroup,
    assistant: Assistant?,
    model: Model?,
    activityState: ActivityState,
    loading: Boolean,
    isLastTurn: Boolean,
    actionsExpanded: Boolean,
    maxWidth: androidx.compose.ui.unit.Dp,
    showTokenUsage: Boolean,
    showAssistantBubbles: Boolean,
    timelineEntries: List<TimelineEntry>,
    timelineOpen: Boolean,
    initialTimelineOpenRequest: TimelineOpenRequest?,
    onCitationClick: (String) -> Unit,
    onActivityPillClick: (ActivityType?) -> Unit,
    onTimelineDismiss: () -> Unit,
    onBubbleClick: () -> Unit,
    onRegenerate: () -> Unit,
    onUpdate: (MessageNode) -> Unit,
    onOpenActionSheet: () -> Unit,
    showRegenerate: Boolean,
    onEditLorebookEntry: ((me.rerere.ai.ui.UsedLorebookEntry) -> Unit)?,
    onModeClick: ((me.rerere.ai.ui.UsedMode) -> Unit)?,
    onMemoryClick: ((me.rerere.ai.ui.UsedMemory) -> Unit)?,
    onExpandedStreamingCodeBlockChanged: (() -> Unit)?,
    onRequestScrollIntoView: (() -> Unit)? = null,
    ttsProviderOverride: me.rerere.tts.provider.TTSProviderSetting?,
    modifier: Modifier = Modifier
) {
    val isTimelineLive = loading && isLastTurn
    val settings = LocalSettings.current
    val context = LocalContext.current
    val defaultAssistantName = stringResource(R.string.assistant_page_default_assistant)
    val defaultVideoLabel = stringResource(R.string.chat_message_attachment_video)
    val defaultAudioLabel = stringResource(R.string.chat_message_attachment_audio)
    val effectiveDisplay = settings.getEffectiveDisplaySetting(assistant)
    val showIcon = effectiveDisplay.showModelIcon
    val showModelName = effectiveDisplay.showModelName
    val haptics = rememberPremiumHaptics()
    val attachmentSignature = group.attachmentsSignature()
    val attachments = remember(attachmentSignature, defaultVideoLabel, defaultAudioLabel, context) {
        collectRenderableAttachments(
            context = context,
            parts = group.filteredNodes.flatMap { it.currentMessage.parts },
            fallbackVideoLabel = defaultVideoLabel,
            fallbackAudioLabel = defaultAudioLabel,
        )
    }
    val showName = showModelName && (!isLastTurn || !loading)
    val nameAlpha by animateFloatAsState(
        targetValue = if (showName) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 350f),
        label = "assistant_name_alpha"
    )
    val handleBubbleClick = {
        haptics.perform(HapticPattern.Pop)
        onBubbleClick()
    }
    
    // Get avatar info
    val avatarName = assistant?.name?.ifEmpty { null } ?: model?.displayName ?: defaultAssistantName
    val avatarValue = assistant?.avatar ?: Avatar.Dummy
    
    // Check if there's interesting activity (reasoning or tools)
    val hasInterestingActivity = activityState !is ActivityState.Hidden
    
    // Collect all text parts from filtered nodes (only nodes matching active versionTag)
    val allTextBubbles = mutableListOf<Pair<MessageNode, UIMessagePart.Text>>()
    group.filteredNodes.forEach { node ->
        node.currentMessage.parts.filterIsInstance<UIMessagePart.Text>().forEach { part ->
            if (part.text.isNotBlank()) {
                allTextBubbles.add(node to part)
            }
        }
    }

    // Files created by the AI in this turn (tool results and markdown file links).
    // Rendered once per turn so they still appear when the reply has no text bubble.
    val generatedFiles = remember(group.allParts) {
        extractCreatedFiles(group.allParts)
    }

    // Consistent spacing between all elements
    val elementSpacing = 4.dp
    
    val chatAnimationsEnabled = LocalChatAnimationsEnabled.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (chatAnimationsEnabled && (loading || timelineOpen)) {
                    Modifier.animateContentSize(
                        animationSpec = tween(
                            durationMillis = 220,
                            easing = LinearOutSlowInEasing
                        )
                    )
                } else {
                    Modifier
                }
            )
            .then(
                if (timelineOpen) {
                    Modifier.combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTimelineDismiss
                    )
                } else {
                    Modifier
                }
            ),
        verticalArrangement = Arrangement.spacedBy(
            if (showAssistantBubbles) elementSpacing else 3.dp
        )
    ) {
        if (showAssistantBubbles) {
            // Layout varies based on whether there's an activity bar
            if (hasInterestingActivity) {
                // WITH ACTIVITIES:
                // [Name] (if enabled)
                // [Avatar] [Pills row]
                // [Full-width bubble]
                
                // Name above pills (only if enabled)
                if (showModelName) {
                    Text(
                        text = avatarName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.graphicsLayer { alpha = nameAlpha }
                    )
                }
                
                // Avatar + Pills row
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(elementSpacing)
                ) {
                    if (showIcon) {
                        UIAvatar(
                            name = avatarName,
                            modifier = Modifier.size(36.dp),
                            value = avatarValue,
                            loading = loading,
                        )
                    }

                    ActivityPillRow(
                        state = activityState,
                        onClick = { type ->
                            haptics.perform(HapticPattern.Pop)
                            onActivityPillClick(type)
                        },
                        connectsToBubbleBelow = false,  // Bubbles are separate - fully rounded
                        modifier = Modifier.widthIn(max = maxWidth),
                        reasoningPreviewEnabled = effectiveDisplay.reasoningPreviewEnabled,
                        maxBubbleWidth = maxWidth,
                        timelineOpen = timelineOpen,
                        timelineEntries = timelineEntries,
                        initialTimelineOpenRequest = initialTimelineOpenRequest,
                        assistantId = assistant?.id?.toString(),
                        timelineLive = isTimelineLive,
                        onTimelineDismiss = {
                            haptics.perform(HapticPattern.Pop)
                            onTimelineDismiss()
                        },
                        key = group.firstNode.id
                    )
                }
            } else {
                // WITHOUT ACTIVITIES:
                // [Avatar] [Name] (side by side)
                // [Full-width bubble]

                if (showIcon || showModelName) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showIcon) {
                            UIAvatar(
                                name = avatarName,
                                modifier = Modifier.size(36.dp),
                                value = avatarValue,
                                loading = loading,
                            )
                        }
                        if (showModelName) {
                            Text(
                                text = avatarName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.graphicsLayer { alpha = nameAlpha }
                            )
                        }
                    }
                }
            }

            AttachmentRow(
                attachments = attachments,
                alignEnd = false,
            )
            
            // Message bubbles - full width, standard bubble positions (no connection to pills)
            allTextBubbles.forEachIndexed { index, (node, part) ->
                val position = when {
                    allTextBubbles.size == 1 -> BubblePosition.SINGLE
                    index == 0 -> BubblePosition.FIRST
                    index == allTextBubbles.lastIndex -> BubblePosition.LAST
                    else -> BubblePosition.MIDDLE
                }
                
                GroupedMessageBubble(
                    position = position,
                    role = BubbleRole.ASSISTANT,
                    modifier = Modifier.widthIn(max = maxWidth),
                    onClick = handleBubbleClick,
                ) {
                    val userNickname = settings.displaySetting.userNickname
                    val displayContent = remember(part.text, assistant, userNickname) {
                        part.text.trimStart()
                            .replacePersonaPlaceholders(
                                assistant = assistant,
                                userNickname = userNickname,
                            )
                            .replaceRegexes(
                                assistant = assistant,
                                scope = AssistantAffectScope.ASSISTANT,
                                visual = true,
                            )
                    }
                    // Native text selection: long-press selects and copies the full
                    // message without any extra card/sheet.
                    val grid = remember(displayContent) { extractReplyImageGrid(displayContent) }
                    val (_, textWithoutChatFiles) = remember(displayContent, generatedFiles) {
                        val (links, cleaned) = extractChatFileLinks(grid.textWithoutImages)
                        links to stripInlineFileMentions(cleaned, generatedFiles.map { it.name })
                    }
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (textWithoutChatFiles.isNotBlank()) {
                                MarkdownBlock(
                                    workspaceId = assistant?.workspaceId?.toString(),
                                    content = textWithoutChatFiles,
                                    paragraphSpacing = 12.dp,
                                    streamingTextReveal = loading && index == allTextBubbles.lastIndex,
                                    onExpandedStreamingCodeBlockChanged = onExpandedStreamingCodeBlockChanged,
                                    onClickCitation = { id -> onCitationClick(id) }
                                )
                            }
                            ReplyImageGridView(
                                images = grid.images,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        } else {
            // No bubbles for characters:
            // [Avatar] [Name] (side by side)
            // [Activity pills] below avatar row
            // [Full-width text]

            if (showIcon || showModelName) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (showIcon) {
                        UIAvatar(
                            name = avatarName,
                            modifier = Modifier.size(36.dp),
                            value = avatarValue,
                            loading = loading,
                        )
                    }
                    if (showModelName) {
                        Text(
                            text = avatarName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.graphicsLayer { alpha = nameAlpha }
                        )
                    }
                }
            }

            if (activityState !is ActivityState.Hidden) {
                ActivityPillRow(
                    state = activityState,
                    onClick = { type ->
                        haptics.perform(HapticPattern.Pop)
                        onActivityPillClick(type)
                    },
                    connectsToBubbleBelow = false,
                    modifier = Modifier.widthIn(max = maxWidth),
                    reasoningPreviewEnabled = effectiveDisplay.reasoningPreviewEnabled,
                    maxBubbleWidth = maxWidth,
                    timelineOpen = timelineOpen,
                    timelineEntries = timelineEntries,
                    initialTimelineOpenRequest = initialTimelineOpenRequest,
                    assistantId = assistant?.id?.toString(),
                    timelineLive = isTimelineLive,
                    onTimelineDismiss = {
                        haptics.perform(HapticPattern.Pop)
                        onTimelineDismiss()
                    },
                    key = group.firstNode.id
                )
            }

            AttachmentRow(
                attachments = attachments,
                alignEnd = false,
            )

            allTextBubbles.forEachIndexed { index, (_, part) ->
                val userNickname = settings.displaySetting.userNickname
                val displayContent = remember(part.text, assistant, userNickname) {
                    part.text.trimStart()
                        .replacePersonaPlaceholders(
                            assistant = assistant,
                            userNickname = userNickname,
                        )
                        .replaceRegexes(
                            assistant = assistant,
                            scope = AssistantAffectScope.ASSISTANT,
                            visual = true,
                        )
                }
                androidx.compose.foundation.text.selection.SelectionContainer {
                    MarkdownBlock(
                        workspaceId = assistant?.workspaceId?.toString(),
                        content = displayContent,
                        paragraphSpacing = 12.dp,
                        streamingTextReveal = loading && index == allTextBubbles.lastIndex,
                        onExpandedStreamingCodeBlockChanged = onExpandedStreamingCodeBlockChanged,
                        onClickCitation = { id -> onCitationClick(id) },
                    )
                }
            }
        }

        // File cards are shown once per turn, outside of any text bubble, so a file-only
        // reply (or a reply with no text at all) still surfaces the download card. They
        // appear only after the response finishes, with a staggered entrance.
        if (generatedFiles.isNotEmpty()) {
            ChatGeneratedFilesSection(
                files = generatedFiles,
                visible = true,
                onExpandedChange = { expanded ->
                    if (expanded) onRequestScrollIntoView?.invoke()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }

        // Token statistics - combined for all messages in group
        if (showTokenUsage && group.combinedUsage != null && !loading) {
            TokenStatisticsInline(
                usage = group.combinedUsage!!,
                generationDurationMs = group.combinedGenerationDurationMs,
                modifier = Modifier
            )
        }
        
        // Action buttons
        val showActions = !loading && (isLastTurn || actionsExpanded)
        
        AnimatedVisibility(
            visible = showActions,
            enter = expandVertically(spring(dampingRatio = 0.7f, stiffness = 300f)) +
                    slideInVertically(spring(dampingRatio = 0.6f, stiffness = 300f)) { -it } +
                    fadeIn(spring(dampingRatio = 0.8f, stiffness = 400f)),
            exit = shrinkVertically(spring(dampingRatio = 0.8f, stiffness = 400f)) +
                   slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 500f)) { -it } +
                   fadeOut()
        ) {
            ChatMessageActionButtons(
                message = group.lastNode.currentMessage,
                onRegenerate = onRegenerate,
                node = group.nodeWithMostVersions,
                onUpdate = onUpdate,
                showRegenerate = showRegenerate,
                onOpenActionSheet = onOpenActionSheet,
                onEditLorebookEntry = onEditLorebookEntry,
                onModeClick = onModeClick,
                onMemoryClick = onMemoryClick,
                ttsProviderOverride = ttsProviderOverride,
            )
        }
    }
}

/**
 * Inline token statistics display.
 */
@Composable
private fun TokenStatisticsInline(
    usage: TokenUsage,
    generationDurationMs: Long?,
    modifier: Modifier = Modifier
) {
    val grayColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
    val promptTokensText = stringResource(R.string.chat_message_tokens, usage.promptTokens.formatNumber())
    val cachedTokensText = if (usage.cachedTokens > 0) {
        stringResource(R.string.chat_message_cached, usage.cachedTokens.formatNumber())
    } else {
        null
    }
    val completionTokensText = stringResource(
        R.string.chat_message_tokens,
        usage.completionTokens.formatNumber()
    )
    
    // Calculate tokens per second
    val tokensPerSecond: Float? = generationDurationMs?.let { durationMs ->
        if (durationMs > 0) {
            (usage.completionTokens / (durationMs / 1000.0)).toFloat()
        } else null
    }
    
    Row(
        modifier = modifier.padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Sent tokens
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = stringResource(R.string.chat_message_sent),
                modifier = Modifier.size(14.dp),
                tint = grayColor
            )
            Text(
                text = buildString {
                    append(promptTokensText)
                    if (cachedTokensText != null) {
                        append(" ")
                        append(cachedTokensText)
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = grayColor
            )
        }
        
        // Received tokens
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = stringResource(R.string.chat_message_received),
                modifier = Modifier.size(14.dp),
                tint = grayColor
            )
            Text(
                text = completionTokensText,
                style = MaterialTheme.typography.labelSmall,
                color = grayColor
            )
        }
        
        // Tokens per second
        if (tokensPerSecond != null && tokensPerSecond > 0) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = stringResource(R.string.chat_message_speed),
                    modifier = Modifier.size(14.dp),
                    tint = grayColor
                )
                Text(
                    text = stringResource(R.string.chat_message_tokens_per_second, tokensPerSecond),
                    style = MaterialTheme.typography.labelSmall,
                    color = grayColor
                )
            }
        }
    }
}

/**
 * Extracts standalone image URLs from the reply so they can be shown as a tidy grid
 * (2 per row, 4 per row for many) instead of one after another.
 */
internal data class ReplyImageGrid(
    val images: List<String>,
    val textWithoutImages: String,
)

internal fun extractReplyImageGrid(text: String): ReplyImageGrid {
    val urls = LinkedHashSet<String>()
    val remaining = StringBuilder()
    for (line in text.split("\n")) {
        val trimmed = line.trim()
        val candidate = trimmed
            .removePrefix("![").substringBefore("](").let { it }
            .takeIf { it.startsWith("http://") || it.startsWith("https://") }
        if (candidate != null && candidate.substringBefore('?').substringBefore('#').let {
                it.substringAfterLast('.').lowercase() in IMAGE_EXTENSIONS
            }
        ) {
            urls += candidate
            continue
        }
        remaining.appendLine(line)
    }
    return ReplyImageGrid(
        images = urls.toList(),
        textWithoutImages = remaining.toString().trim(),
    )
}

private val IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic",
)

@Composable
private fun ReplyImageGridView(
    images: List<String>,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    // 1 image -> full width, 2-4 -> two per row, 5+ -> four per row (small tiles).
    val columns = when {
        images.size == 1 -> 1
        images.size <= 4 -> 2
        else -> 4
    }
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        images.chunked(columns).forEach { rowImages ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowImages.forEach { url ->
                    val tileModifier = if (columns == 1) {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 420.dp)
                    } else {
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                    }
                    com.grexlabs.ai.ui.components.richtext.ZoomableAsyncImage(
                        model = url,
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = tileModifier
                            .clip(MaterialTheme.shapes.medium),
                    )
                }
                // keep the last row aligned
                repeat(columns - rowImages.size) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
