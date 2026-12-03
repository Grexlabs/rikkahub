package com.grexlabs.ai.ui.components.ai

import android.net.Uri
import android.util.Log
import android.view.View
import android.view.Window
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Spacer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.grexlabs.ai.ui.components.ui.SearchProviderIcon
import me.rerere.search.SearchServiceOptions
import coil3.compose.AsyncImage
import me.rerere.ai.ui.UIMessagePart
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.spring
import androidx.compose.ui.zIndex
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.verticalScroll
import androidx.core.net.toUri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition

import androidx.compose.animation.core.animateFloat

import androidx.compose.animation.core.infiniteRepeatable

import androidx.compose.animation.core.RepeatMode

import androidx.compose.animation.core.FastOutSlowInEasing

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.lazy.LazyColumn


import androidx.compose.material3.LinearProgressIndicator

import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Send

import androidx.compose.material.icons.rounded.Folder



import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import me.rerere.ai.provider.Model
import me.rerere.ai.ui.ToolApprovalState
import com.grexlabs.ai.R
import com.grexlabs.ai.data.ai.models.ModelCatalogService
import com.grexlabs.ai.data.ai.mcp.McpManager
import com.grexlabs.ai.data.datastore.Settings
import com.grexlabs.ai.data.datastore.findProvider
import com.grexlabs.ai.data.datastore.resolveConversationContext
import com.grexlabs.ai.data.model.Assistant
import com.grexlabs.ai.data.model.canManuallySummarizeConversation
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.model.hasManualSkillSelectionOverride
import com.grexlabs.ai.data.model.Skill
import com.grexlabs.ai.data.model.withoutSkillSelectionOverride
import com.grexlabs.ai.service.ChatService
import com.grexlabs.ai.ui.components.crop.CropImageScreen
import com.grexlabs.ai.ui.components.chat.LastChatComposerAddButton
import com.grexlabs.ai.ui.components.chat.LastChatComposerAction
import com.grexlabs.ai.ui.components.chat.LastChatComposerActionButton
import com.grexlabs.ai.ui.components.chat.LastChatComposerCapsule
import com.grexlabs.ai.ui.components.chat.LastChatComposerAttachmentRow
import com.grexlabs.ai.ui.components.chat.LastChatComposerAudioIcon
import com.grexlabs.ai.ui.components.chat.LastChatDocumentAttachmentTile
import com.grexlabs.ai.ui.components.chat.LastChatComposerImageAttachment
import com.grexlabs.ai.ui.components.chat.LastChatComposerInputShape
import com.grexlabs.ai.ui.components.chat.LastChatComposerMediaAttachment
import com.grexlabs.ai.ui.components.chat.LastChatComposerRow
import com.grexlabs.ai.ui.components.chat.LastChatComposerVideoIcon
import com.grexlabs.ai.ui.components.ui.icons.ModeIcons
import com.grexlabs.ai.ui.components.ui.permission.PermissionCamera
import com.grexlabs.ai.ui.components.ui.permission.PermissionMicrophone
import com.grexlabs.ai.ui.components.ui.permission.PermissionManager
import com.grexlabs.ai.ui.components.ui.permission.rememberPermissionState
import com.grexlabs.ai.ui.theme.AppShapes
import com.grexlabs.ai.ui.theme.AppSize
import com.grexlabs.ai.ui.theme.LocalDarkMode
import com.grexlabs.ai.ui.context.LocalToaster
import com.grexlabs.ai.ui.context.LocalSTTState
import com.grexlabs.ai.ui.hooks.ChatInputState
import com.grexlabs.ai.ui.hooks.HapticPattern
import com.grexlabs.ai.ui.hooks.mergeCommittedSttTranscript
import com.grexlabs.ai.ui.hooks.rememberPremiumHaptics
import com.grexlabs.ai.ui.hooks.shouldApplyPendingSttTranscript
import com.grexlabs.ai.ui.hooks.rememberPlatformSpeechState
import com.grexlabs.ai.ui.modifier.blurredContainerColor
import com.grexlabs.ai.ui.modifier.lastChatBlurEffect
import com.grexlabs.ai.data.ai.tools.local.LocalToolOption
import com.grexlabs.ai.data.ai.tools.AskUserAnswer
import com.grexlabs.ai.data.ai.tools.AskUserAnswerPayload
import com.grexlabs.ai.data.ai.tools.AskUserOption
import com.grexlabs.ai.data.ai.tools.AskUserQuestionnaire
import com.grexlabs.ai.data.ai.tools.local.ASK_USER_TOOL_NAME
import com.grexlabs.ai.data.ai.tools.findPendingAskUserToolCall
import com.grexlabs.ai.data.ai.tools.toJsonElement
import com.grexlabs.ai.data.repository.ChatAttachmentManager
import com.grexlabs.ai.data.repository.WorkspaceRepository
import me.rerere.workspace.WorkspaceFileEntry
import com.grexlabs.ai.utils.JsonInstantPretty
import com.grexlabs.ai.utils.getFileNameFromUri
import com.grexlabs.ai.utils.getFileMimeType
import com.grexlabs.ai.utils.jsonPrimitiveOrNull
import com.grexlabs.ai.data.files.FileUtils.getFileNameFromUri
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.time.Instant
import kotlin.uuid.Uuid
import org.koin.compose.koinInject

/**
 * Minimal ChatGPT-style input bar with bottom sheet picker.
 * Shows a simple input bar with + button, text field, and send button.
 * The + button opens a bottom sheet with file upload, model picker, and other options.
 */
@OptIn(
    ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)
@Composable
fun MinimalChatInput(
    state: ChatInputState,
    conversation: Conversation,
    settings: Settings,
    mcpManager: McpManager,
    enableSearch: Boolean,
    onToggleSearch: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onUpdateChatModel: (Model) -> Unit,
    onUpdateAssistant: (Assistant) -> Unit,
    onUpdateConversation: (Conversation) -> Unit,
    /** Used to switch a disabled MCP plugin on when it gets tagged in the composer. */
    onUpdateSettings: ((Settings) -> Unit)? = null,
    onToolApproval: (toolCallId: String, approved: Boolean, reason: String, answer: String?) -> Unit,
    onUpdateSearchService: (Int) -> Unit,
    onClearContext: () -> Unit,
    onCancelClick: () -> Unit,
    onSendClick: () -> Unit,
    onLongSendClick: () -> Unit,
    onNavigateToLorebook: (String) -> Unit = {},
    onRequestImageGen: () -> Unit = {},
    onRequestImageGenMode: (Int) -> Unit = {},
    onRefreshContext: suspend () -> ChatService.ContextRefreshResult = {
        ChatService.ContextRefreshResult(
            success = false,
            errorResId = R.string.context_refresh_no_summarizer,
        )
    },
    onDeleteFile: (Uri) -> Unit = {},
    bottomAccessory: @Composable (() -> Unit)? = null,
    showScrollToBottomButton: Boolean = false,
    onScrollToBottomClick: () -> Unit = {},
    bottomPadding: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val context = LocalContext.current
    val toaster = LocalToaster.current
    val conversationContext = remember(settings, conversation) {
        settings.resolveConversationContext(conversation)
    }
    val assistant = conversationContext.assistant
    val currentChatModel = conversationContext.chatModel
    val haptics = rememberPremiumHaptics(enabled = settings.displaySetting.enableUIHaptics)
    val workspaceRepository = koinInject<WorkspaceRepository>()
    val modelCatalog = koinInject<ModelCatalogService>()
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val availableSkills = remember(settings.skills) {
        settings.skills
    }
    val availableSkillIds = remember(availableSkills) { availableSkills.map { it.id }.toSet() }

    // Upload a file into the workspace so the agent can read/process it with the
    // workspace tools (works without the Linux rootfs).
    val uploadToWorkspaceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val uploaded = withContext(Dispatchers.IO) {
                runCatching {
                    val workspaceId = assistant.workspaceId?.toString()
                        ?: workspaceRepository.findByNameOrCreateDefault()?.id
                        ?: return@runCatching null
                    val fileName = context.getFileNameFromUri(uri) ?: "upload.bin"
                    val stream = context.contentResolver.openInputStream(uri)
                        ?: return@runCatching null
                    stream.use {
                        workspaceRepository.importFile(
                            id = workspaceId,
                            area = me.rerere.workspace.WorkspaceStorageArea.FILES,
                            destinationPath = "uploads",
                            fileName = fileName,
                            inputStream = it,
                        )
                    }
                    fileName
                }.getOrNull()
            }
            if (uploaded != null) {
                toaster.show(context.getString(R.string.minimal_input_upload_to_workspace_done, uploaded))
            } else {
                toaster.show(context.getString(R.string.minimal_input_upload_to_workspace_failed))
            }
        }
    }
    val assistantAvailableSkillIds = remember(settings.skills, assistant.id) {
        settings.skills.filter { it.isAvailableForAssistant(assistant.id) }.map { it.id }.toSet()
    }
    val pendingQuestionnaire = remember(conversation.messageNodes) {
        conversation.currentMessages.findPendingAskUserToolCall()
    }
    val isQuestionnaireActive = pendingQuestionnaire != null
    val pendingToolApproval = remember(conversation.messageNodes, pendingQuestionnaire?.toolCallId) {
        if (pendingQuestionnaire != null) {
            null
        } else {
            conversation.currentMessages.findPendingToolApproval()
        }
    }
    val isToolApprovalActive = pendingToolApproval != null
    val questionnaire = pendingQuestionnaire?.questionnaire
    val questionnaireToolCallId = pendingQuestionnaire?.toolCallId
    var questionnaireIndex by rememberSaveable(questionnaireToolCallId) { mutableStateOf(0) }
    var questionnaireSelectedOptions by rememberSaveable(questionnaireToolCallId) {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    var questionnaireCustomAnswers by rememberSaveable(questionnaireToolCallId) {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    val questionnaireTextState = remember(questionnaireToolCallId) { TextFieldState() }
    val toolApprovalTextState = remember(pendingToolApproval?.toolCallId) { TextFieldState() }
    val currentQuestion = questionnaire?.questions?.getOrNull(questionnaireIndex)
    val isFinalQuestion = questionnaire != null && questionnaireIndex == questionnaire.questions.lastIndex
    // The questionnaire send button stays outlined until the user picked an option or
    // wrote an own answer, then it turns into the filled action that matches the
    // composer box accent.
    val questionnaireAnswered = questionnaire != null && currentQuestion?.let { question ->
        questionnaireSelectedOptions[question.id]?.isNotBlank() == true ||
            questionnaireCustomAnswers[question.id]?.isNotBlank() == true ||
            questionnaireTextState.text.toString().isNotBlank()
    } == true

    val attachedUnsupportedArchives = remember(state.pendingAttachments) {
        state.pendingAttachments
            .map { it.part }
            .filterIsInstance<UIMessagePart.Document>()
            .filter { com.grexlabs.ai.data.ai.transformers.isArchiveOrBinaryFile(it.fileName, it.mime) }
    }
    var dismissedWorkspaceRequiredCardForAttachments by remember { mutableStateOf<Set<String>>(emptySet()) }
    val activeUnsupportedArchive = attachedUnsupportedArchives.firstOrNull { it.url !in dismissedWorkspaceRequiredCardForAttachments }
    val isWorkspaceRequiredCardVisible = activeUnsupportedArchive != null && assistant.workspaceId == null

    // OLED dark mode handling for picker sheet
    val amoledMode by com.grexlabs.ai.ui.hooks.rememberAmoledDarkMode()
    val isDarkMode = com.grexlabs.ai.ui.theme.LocalDarkMode.current
    val isAmoled = amoledMode && isDarkMode
    // Picker sheet styling - optical roundness: outer (40dp) = button corners (24dp) + padding (16dp)
    // Sheet uses surfaceContainerLow always, buttons inside handle OLED colors
    val pickerSheetColor = MaterialTheme.colorScheme.surfaceContainerLow
    val pickerSheetShape = RoundedCornerShape(topStart = 40.dp, topEnd = 40.dp)
    
    // Camera permission - must be in parent, not inside ModalBottomSheet
    val cameraPermission = rememberPermissionState(PermissionCamera)
    val microphonePermission = rememberPermissionState(PermissionMicrophone)
    val stt = LocalSTTState.current
    val sttState by stt.state.collectAsStateWithLifecycle()
    // Platform dictation (Android SpeechRecognizer) works without any model, so it
    // is used whenever no on-device STT model is configured.
    val platformSpeech = rememberPlatformSpeechState()
    val hasSelectedSttProvider = settings.sttModelId != null
    var sttDraft by remember { mutableStateOf("") }
    var platformDictationBase by remember { mutableStateOf("") }
    // Last text we wrote into the composer while dictating (used to detect external
    // overwrites so the transcript is restored instead of disappearing).
    var platformDictationWritten by remember { mutableStateOf("") }
    var acceptSttWhenIdle by remember { mutableStateOf(false) }
    var discardSttWhenIdle by remember { mutableStateOf(false) }
    var sttEpochAtStop by remember { mutableIntStateOf(0) }
    val sttRecording = sttState.isRecording
    val sttFinalizing = sttState.status == me.rerere.asr.ASRStatus.Stopping

    // Live interim transcription straight into the composer.
    LaunchedEffect(platformSpeech.transcript, platformSpeech.isListening) {
        if (platformSpeech.isListening) {
            val partial = platformSpeech.transcript.trim()
            if (partial.isNotBlank()) {
                val merged = if (platformDictationBase.isBlank()) {
                    partial
                } else {
                    "${platformDictationBase.trimEnd()} $partial"
                }
                val current = state.textContent.text.toString()
                // Only write when the composer still holds what we wrote last (or is
                // empty). If something else changed it, we restore our transcript
                // instead of losing the spoken text.
                if (current.isBlank() || current == platformDictationWritten) {
                    state.textContent.setTextAndPlaceCursorAtEnd(merged)
                    platformDictationWritten = merged
                }
            }
        }
    }

    LaunchedEffect(platformSpeech.errorMessage) {
        platformSpeech.errorMessage?.let { error ->
            toaster.show(error, type = com.grexlabs.ai.ui.components.ui.ToastType.Error)
            platformSpeech.clearError()
        }
    }

    LaunchedEffect(sttState.errorMessage) {
        sttState.errorMessage?.let { error ->
            toaster.show(error, type = com.grexlabs.ai.ui.components.ui.ToastType.Error)
            stt.clearError()
        }
    }

    fun startPlatformDictation() {
        if (!microphonePermission.allRequiredPermissionsGranted) {
            microphonePermission.requestPermissions()
            return
        }
        platformDictationBase = state.textContent.text.toString()
        platformDictationWritten = platformDictationBase
        // Dictation takes over the composer: hide the keyboard so the live
        // transcription + waveform are fully visible.
        keyboardController?.hide()
        platformSpeech.start()
    }

    fun stopPlatformDictation(accept: Boolean) {
        platformSpeech.stop()
        val text = platformSpeech.transcript.trim()
        if (accept && text.isNotBlank()) {
            // Keep whatever was typed before and append the new speech.
            val merged = if (platformDictationBase.isBlank()) text else "${platformDictationBase.trimEnd()} $text"
            state.textContent.setTextAndPlaceCursorAtEnd(merged)
            platformDictationBase = merged
            platformDictationWritten = merged
        } else if (!accept) {
            platformSpeech.cancel()
            state.textContent.setTextAndPlaceCursorAtEnd(platformDictationBase)
            platformDictationWritten = platformDictationBase
        }
    }

    fun startSttRecording() {
        if (!microphonePermission.allRequiredPermissionsGranted) {
            microphonePermission.requestPermissions()
            return
        }
        sttDraft = ""
        acceptSttWhenIdle = false
        discardSttWhenIdle = false
        sttEpochAtStop = state.sttCommitEpoch
        keyboardController?.hide()
        stt.start { transcript ->
            sttDraft = transcript
        }
    }

    fun stopSttRecording(accept: Boolean) {
        sttEpochAtStop = state.sttCommitEpoch
        acceptSttWhenIdle = accept
        discardSttWhenIdle = !accept
        stt.stop()
    }

    LaunchedEffect(sttState.transcript) {
        if (sttState.transcript.isNotBlank()) {
            sttDraft = sttState.transcript
        }
    }

    LaunchedEffect(sttRecording, sttFinalizing, acceptSttWhenIdle, discardSttWhenIdle) {
        if (!sttRecording && !sttFinalizing && (acceptSttWhenIdle || discardSttWhenIdle)) {
            if (
                shouldApplyPendingSttTranscript(
                    accept = acceptSttWhenIdle,
                    epochAtCapture = sttEpochAtStop,
                    epochNow = state.sttCommitEpoch,
                )
            ) {
                delay(220)
                if (
                    shouldApplyPendingSttTranscript(
                        accept = true,
                        epochAtCapture = sttEpochAtStop,
                        epochNow = state.sttCommitEpoch,
                    )
                ) {
                    val transcript = sttDraft.trim()
                    if (transcript.isNotBlank()) {
                        state.setMessageText(
                            mergeCommittedSttTranscript(
                                existing = state.textContent.text.toString(),
                                transcript = transcript,
                            )
                        )
                        runCatching { state.focusRequester.requestFocus() }
                    }
                }
            }
            sttDraft = ""
            acceptSttWhenIdle = false
            discardSttWhenIdle = false
        }
    }
    
    var showPicker by remember { mutableStateOf(false) }
    // "Create image" tag armed from the "+" menu or the "@" popup; when the message
    // is sent the tag is prepended so the image tools activate for that turn only.
    var createImageArmed by rememberSaveable { mutableStateOf(false) }
    // Plugins / skills / lorebooks tagged on this message (shown as chips, never as text).
    var taggedItems by remember { mutableStateOf<List<ComposerTag>>(emptyList()) }
    var showPluginTagger by remember { mutableStateOf(false) }
    var showSkillTagger by remember { mutableStateOf(false) }
    var showWorkspaceFilePicker by remember { mutableStateOf(false) }
    var isFocused by remember { mutableStateOf(false) }
    var isExpandedFullScreen by remember { mutableStateOf(false) }
    var imageToCrop by remember { mutableStateOf<PendingImageCrop?>(null) }
    var pendingAttachmentImports by remember { mutableIntStateOf(0) }
    val isImportingAttachments = pendingAttachmentImports > 0
    val onAttachmentImportStarted = { pendingAttachmentImports += 1 }
    val onAttachmentImportFinished = {
        pendingAttachmentImports = (pendingAttachmentImports - 1).coerceAtLeast(0)
    }

    LaunchedEffect(questionnaireToolCallId, questionnaire?.questions?.size) {
        if (questionnaire == null) {
            questionnaireIndex = 0
            questionnaireTextState.setTextAndPlaceCursorAtEnd("")
        } else {
            questionnaireIndex = questionnaireIndex.coerceIn(0, questionnaire.questions.lastIndex)
            val initialText = questionnaire.questions
                .getOrNull(questionnaireIndex)
                ?.let { question -> questionnaireCustomAnswers[question.id].orEmpty() }
                .orEmpty()
            questionnaireTextState.setTextAndPlaceCursorAtEnd(initialText)
        }
    }

    LaunchedEffect(currentQuestion?.id) {
        val nextText = currentQuestion?.let { questionnaireCustomAnswers[it.id].orEmpty() }.orEmpty()
        if (questionnaireTextState.text.toString() != nextText) {
            questionnaireTextState.setTextAndPlaceCursorAtEnd(nextText)
        }
    }
    LaunchedEffect(currentQuestion?.id, questionnaireTextState.text.toString()) {
        val question = currentQuestion ?: return@LaunchedEffect
        questionnaireCustomAnswers = questionnaireCustomAnswers + (question.id to questionnaireTextState.text.toString())
    }
    LaunchedEffect(pendingToolApproval?.toolCallId) {
        toolApprovalTextState.setTextAndPlaceCursorAtEnd("")
    }

    // Collapse picker when keyboard opens
    val imeVisible = WindowInsets.isImeVisible
    val focusManager = LocalFocusManager.current
    LaunchedEffect(imeVisible) {
        if (imeVisible) {
            showPicker = false
        } else {
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(isQuestionnaireActive, isToolApprovalActive) {
        if (isQuestionnaireActive || isToolApprovalActive) {
            showPicker = false
        }
    }

    fun buildQuestionnairePayload(dismissed: Boolean): String? {
        val activeQuestionnaire = questionnaire ?: return null
        val payload = AskUserAnswerPayload(
            answers = activeQuestionnaire.questions.map { question ->
                val custom = questionnaireCustomAnswers[question.id]?.trim().orEmpty()
                val selectedOption = questionnaireSelectedOptions[question.id]?.trim().orEmpty()
                when {
                    custom.isNotBlank() -> AskUserAnswer(
                        id = question.id,
                        status = "answered",
                        source = "custom",
                        value = custom,
                    )

                    selectedOption.isNotBlank() -> AskUserAnswer(
                        id = question.id,
                        status = "answered",
                        source = "option",
                        value = selectedOption,
                    )

                    else -> AskUserAnswer(
                        id = question.id,
                        status = "skipped",
                    )
                }
            },
            dismissed = dismissed,
        )
        return JsonInstantPretty.encodeToString(
            kotlinx.serialization.json.JsonElement.serializer(),
            payload.toJsonElement()
        )
    }

    fun submitQuestionnaire(dismissed: Boolean) {
        val toolCallId = questionnaireToolCallId ?: return
        val payload = buildQuestionnairePayload(dismissed) ?: return
        keyboardController?.hide()
        haptics.perform(if (dismissed) HapticPattern.Pop else HapticPattern.Send)
        onToolApproval(toolCallId, true, "", payload)
    }

    fun approvePendingTool(alwaysApproveWorkspace: Boolean) {
        val pending = pendingToolApproval ?: return
        keyboardController?.hide()
        haptics.perform(if (alwaysApproveWorkspace) HapticPattern.Success else HapticPattern.Send)
        if (alwaysApproveWorkspace && pending.isWorkspaceTool) {
            val workspaceId = assistant.workspaceId?.toString()
            if (workspaceId != null) {
                scope.launch {
                    workspaceRepository.setToolApproval(workspaceId, pending.toolName, needsApproval = false)
                    onToolApproval(pending.toolCallId, true, "", null)
                }
                return
            }
        }
        onToolApproval(pending.toolCallId, true, "", null)
    }

    fun denyPendingToolWithInstruction() {
        val pending = pendingToolApproval ?: return
        val reason = toolApprovalTextState.text.toString().trim()
        if (reason.isBlank()) {
            haptics.perform(HapticPattern.Pop)
            state.focusRequester.requestFocus()
            keyboardController?.show()
            return
        }
        keyboardController?.hide()
        haptics.perform(HapticPattern.Send)
        onToolApproval(pending.toolCallId, false, reason, null)
    }

    fun advanceQuestionnaire() {
        val activeQuestionnaire = questionnaire ?: return
        if (isFinalQuestion) {
            submitQuestionnaire(dismissed = false)
            return
        }
        questionnaireIndex = (questionnaireIndex + 1).coerceAtMost(activeQuestionnaire.questions.lastIndex)
        haptics.perform(HapticPattern.Pop)
    }

    fun sendMessage() {
        if (isQuestionnaireActive) {
            val question = currentQuestion
            if (question != null) {
                val trimmed = questionnaireTextState.text.toString().trim()
                questionnaireCustomAnswers = questionnaireCustomAnswers + (question.id to trimmed)
            }
            advanceQuestionnaire()
            return
        }
        if (isToolApprovalActive) {
            denyPendingToolWithInstruction()
            return
        }
        if (createImageArmed) {
            val current = state.textContent.text.toString()
            val tagged = if (current.trimStart().startsWith(CREATE_IMAGE_TAG)) {
                current
            } else {
                CREATE_IMAGE_TAG + " " + current
            }
            state.textContent.setTextAndPlaceCursorAtEnd(tagged)
            createImageArmed = false
        }
        // Apply the tagged plugins / skills / lorebooks to the assistant so the model
        // can actually use them - the message text itself stays clean.
        if (taggedItems.isNotEmpty()) {
            fun parseUuid(raw: String): kotlin.uuid.Uuid? =
                runCatching { kotlin.uuid.Uuid.parse(raw) }.getOrNull()
            val taggedSkills = taggedItems.filter { it.kind == ComposerTag.TagKind.SKILL }
                .mapNotNull { parseUuid(it.id.removePrefix("skill:")) }
            val taggedLorebooks = taggedItems.filter { it.kind == ComposerTag.TagKind.LOREBOOK }
                .mapNotNull { parseUuid(it.id.removePrefix("lorebook:")) }
            val taggedPlugins = taggedItems.filter { it.kind == ComposerTag.TagKind.PLUGIN }
                .mapNotNull { parseUuid(it.id) }
            onUpdateAssistant(
                assistant.copy(
                    enabledSkillIds = (assistant.enabledSkillIds + taggedSkills).toSet(),
                    enabledLorebookIds = (assistant.enabledLorebookIds + taggedLorebooks).toSet(),
                    mcpServers = (assistant.mcpServers + taggedPlugins).toSet(),
                )
            )
            taggedItems = emptyList()
        }
        keyboardController?.hide()
        haptics.perform(HapticPattern.Send)
        if (state.loading) onCancelClick() else onSendClick()
    }

    fun replaceCroppedImage(original: PendingImageCrop, croppedUri: Uri) {
        scope.launch {
            val importedUri = withContext(Dispatchers.IO) {
                ChatAttachmentManager.importChatFiles(listOf(croppedUri)).firstOrNull()
            }
            if (importedUri == null) {
                Log.w("MinimalChatInput", "Failed to import cropped image: $croppedUri")
                toaster.show(context.getString(R.string.chat_input_selected_image_failed))
                withContext(Dispatchers.IO) {
                    if (croppedUri.scheme == "file") {
                        runCatching { File(croppedUri.path.orEmpty()).delete() }
                    }
                }
                return@launch
            }

            state.replaceAttachment(
                instanceId = original.instanceId,
                part = UIMessagePart.Image(importedUri.toString()),
            )
            withContext(Dispatchers.IO) {
                if (croppedUri.scheme == "file") {
                    runCatching { File(croppedUri.path.orEmpty()).delete() }
                }
            }
            haptics.perform(HapticPattern.Success)
        }
    }

    imageToCrop?.let { image ->
        CropImageScreen(
            sourceUri = image.image.url.toUri(),
            onCropComplete = { croppedUri ->
                imageToCrop = null
                replaceCroppedImage(image, croppedUri)
            },
            onCancel = {
                imageToCrop = null
                haptics.perform(HapticPattern.Pop)
            }
        )
    }
    
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = bottomPadding, start = 16.dp, end = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val showScrollToBottom = !isQuestionnaireActive && !isToolApprovalActive && showScrollToBottomButton

            androidx.compose.animation.AnimatedVisibility(
                visible = showScrollToBottom,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToBottom,
                        enter = fadeIn() + expandHorizontally(expandFrom = Alignment.End),
                        exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.End),
                    ) {
                        ChatScrollToBottomButton(
                            onClick = {
                                haptics.perform(HapticPattern.Pop)
                                onScrollToBottomClick()
                            }
                        )
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isWorkspaceRequiredCardVisible && !isQuestionnaireActive && !isToolApprovalActive,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                activeUnsupportedArchive?.let { doc ->
                    WorkspaceRequiredCard(
                        fileName = doc.fileName,
                        onDismiss = {
                            dismissedWorkspaceRequiredCardForAttachments = dismissedWorkspaceRequiredCardForAttachments + doc.url
                            haptics.perform(HapticPattern.Pop)
                        }
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isQuestionnaireActive && questionnaire != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                questionnaire?.let { activeQuestionnaire ->
                    CharacterQuestionsCard(
                        questionnaire = activeQuestionnaire,
                        currentIndex = questionnaireIndex,
                        selectedOptionLabel = currentQuestion?.let { question ->
                            questionnaireSelectedOptions[question.id]
                        },
                        onPrevious = {
                            questionnaireIndex = (questionnaireIndex - 1).coerceAtLeast(0)
                            haptics.perform(HapticPattern.Pop)
                        },
                        onNext = {
                            questionnaireIndex = (questionnaireIndex + 1)
                                .coerceAtMost(activeQuestionnaire.questions.lastIndex)
                            haptics.perform(HapticPattern.Pop)
                        },
                        onDismiss = {
                            currentQuestion?.let { question ->
                                questionnaireCustomAnswers =
                                    questionnaireCustomAnswers + (question.id to questionnaireTextState.text.toString())
                            }
                            submitQuestionnaire(dismissed = true)
                        },
                        onSubmit = {
                            submitQuestionnaire(dismissed = false)
                        },
                        onSelectOption = { option ->
                            val question = currentQuestion ?: return@CharacterQuestionsCard
                            // Selecting an option only marks it: the user confirms with
                            // Next / Submit so nothing is submitted by accident.
                            questionnaireSelectedOptions = questionnaireSelectedOptions + (question.id to option.label)
                            questionnaireCustomAnswers = questionnaireCustomAnswers + (question.id to "")
                            questionnaireTextState.setTextAndPlaceCursorAtEnd("")
                            haptics.perform(HapticPattern.Pop)
                        }
                    )
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isToolApprovalActive && pendingToolApproval != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                pendingToolApproval?.let { pending ->
                    ToolApprovalCard(
                        approval = pending,
                        onApprove = { approvePendingTool(alwaysApproveWorkspace = false) },
                        onAlwaysApproveWorkspace = { approvePendingTool(alwaysApproveWorkspace = true) },
                        onDenyWithInstruction = {
                            state.focusRequester.requestFocus()
                            keyboardController?.show()
                            haptics.perform(HapticPattern.Pop)
                        }
                    )
                }
            }
            
            // Content receiver for clipboard image paste (must be outside Surface lambda)
            val receiveContentListener = remember(isQuestionnaireActive) {
                ReceiveContentListener { transferableContent ->
                    when {
                        isQuestionnaireActive -> transferableContent
                        transferableContent.hasMediaType(MediaType.Image) -> {
                            transferableContent.consume { item ->
                                item.uri?.let { uri ->
                                    onAttachmentImportStarted()
                                    scope.launch {
                                        try {
                                            val importedUris = withContext(Dispatchers.IO) {
                                                ChatAttachmentManager.importChatFiles(listOf(uri))
                                            }
                                            if (importedUris.isNotEmpty()) {
                                                state.addImages(importedUris)
                                            }
                                        } finally {
                                            onAttachmentImportFinished()
                                        }
                                    }
                                }
                                item.uri != null
                            }
                        }
                        else -> transferableContent
                    }
                }
            }
            
            // Minimal input bar - plus button + text field with embedded action button
            LastChatComposerRow {
                // Plus button - 48dp pill button
                if (!isQuestionnaireActive && !isToolApprovalActive) {
                    LastChatComposerAddButton(
                        onLongClick = {
                            if (!sttRecording && !sttFinalizing && hasSelectedSttProvider) {
                                haptics.perform(HapticPattern.Pop)
                                startSttRecording()
                            }
                        },
                        onClick = {
                            haptics.perform(HapticPattern.Pop)
                            if (sttRecording) {
                                stopSttRecording(accept = true)
                            } else {
                                showPicker = true
                                keyboardController?.hide()
                            }
                        },
                        containerColor = blurredContainerColor(MaterialTheme.colorScheme.surfaceContainer),
                        modifier = Modifier
                            .size(AppSize.ChromePill)
                            .lastChatBlurEffect(MaterialTheme.colorScheme.surfaceContainer, CircleShape),
                    ) {
                        Icon(
                            imageVector = if (sttRecording) Icons.Rounded.Stop else Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                // Text field capsule with embedded action button
                // Corner radius = 24dp (user confirmed this was correct)
                val inputShape = LastChatComposerInputShape
                LastChatComposerCapsule(
                    containerColor = blurredContainerColor(MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppSize.ChromePill)
                        .lastChatBlurEffect(MaterialTheme.colorScheme.surfaceContainer, inputShape),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = !isQuestionnaireActive && !isToolApprovalActive && state.messageContent.isNotEmpty(),
                            enter = fadeIn(
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f)
                            ) + expandVertically(
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f),
                                expandFrom = Alignment.Top
                            ),
                            exit = fadeOut(
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = 360f)
                            ) + shrinkVertically(
                                animationSpec = spring(dampingRatio = 0.75f, stiffness = 360f),
                                shrinkTowards = Alignment.Top
                            )
                        ) {
                            MediaFileInputRow(
                                state = state,
                                onDelete = { uri ->
                                    haptics.perform(HapticPattern.Pop)
                                    onDeleteFile(uri)
                                },
                                onCropImage = { instanceId, image ->
                                    haptics.perform(HapticPattern.Pop)
                                    imageToCrop = PendingImageCrop(instanceId, image)
                                }
                            )
                        }

                        // Editing indicator - shown when editing a message
                        if (!isQuestionnaireActive && !isToolApprovalActive && state.isEditing()) {
                            Surface(
                                color = if (LocalDarkMode.current) 
                                    MaterialTheme.colorScheme.surfaceContainerLowest  // Darker in dark mode
                                else 
                                    MaterialTheme.colorScheme.surfaceContainerHighest,  // Darker in light mode
                                shape = RoundedCornerShape(16.dp),  // Optical roundness: 24dp outer - 8dp padding = 16dp
                                modifier = Modifier.padding(start = 12.dp, top = 10.dp, end = 8.dp, bottom = 4.dp)  // Aligned with text
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.editing),
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                    IconButton(
                                        onClick = {
                                            state.editingMessage = null
                                            state.clearInput()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.cancel),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                        
                        // Tagged plugins / skills / lorebooks (chips with a remove button).
                        if (taggedItems.isNotEmpty()) {
                            ComposerTagRow(
                                tags = taggedItems,
                                onRemove = { tag -> taggedItems = taggedItems.filterNot { it.id == tag.id } },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        // Live dictation indicator with waveform while the mic is active.
                        if (platformSpeech.isListening) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = true,
                                enter = fadeIn(tween(160)) + expandVertically(
                                    animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                ),
                                exit = fadeOut(tween(120)) + shrinkVertically(tween(160)),
                            ) {
                                DictationIndicator(
                                    partialText = platformSpeech.transcript,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }

                        // "Create image" tag chip + "@" tools/plugins popup + "/" slash menu
                        val mentionQuery = remember(state.textContent.text) {
                            detectMentionQuery(state.textContent.text.toString())
                        }
                        val slashQuery = remember(state.textContent.text) {
                            detectSlashQuery(state.textContent.text.toString())
                        }
                        if (createImageArmed || mentionQuery != null || slashQuery != null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = createImageArmed,
                                    enter = fadeIn(tween(140)) + expandVertically(
                                        animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    ),
                                    exit = fadeOut(tween(100)) + shrinkVertically(
                                        animationSpec = tween(140)
                                    ),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.secondaryContainer)
                                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.chat_input_create_image_tag),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        IconButton(
                                            onClick = {
                                                haptics.perform(HapticPattern.Pop)
                                                createImageArmed = false
                                            },
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = stringResource(R.string.cancel),
                                                modifier = Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            )
                                        }
                                    }
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = mentionQuery != null,
                                    enter = fadeIn(tween(140)) + expandVertically(
                                        animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    ) + slideInVertically(
                                        initialOffsetY = { -it / 3 },
                                        animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    ),
                                    exit = fadeOut(tween(100)) + shrinkVertically(
                                        animationSpec = tween(140)
                                    ),
                                ) {
                                    MentionPopup(
                                        query = mentionQuery.orEmpty(),
                                        settings = settings,
                                        assistant = assistant,
                                        onCreateImage = {
                                            haptics.perform(HapticPattern.Pop)
                                            createImageArmed = true
                                            removeTrailingMention(state)
                                        },
                                        onPickPlugin = { name ->
                                            haptics.perform(HapticPattern.Pop)
                                            // Tagging a disabled plugin switches it on.
                                            val server = settings.mcpServers.firstOrNull {
                                                it.commonOptions.name == name
                                            }
                                            if (server != null && !server.commonOptions.enable) {
                                                onUpdateSettings?.invoke(
                                                    settings.copy(
                                                        mcpServers = settings.mcpServers.map { config ->
                                                            if (config.id != server.id) {
                                                                config
                                                            } else {
                                                                when (config) {
                                                                    is com.grexlabs.ai.data.ai.mcp.McpServerConfig.StreamableHTTPServer ->
                                                                        config.copy(
                                                                            commonOptions = config.commonOptions.copy(
                                                                                enable = true,
                                                                            ),
                                                                        )

                                                                    is com.grexlabs.ai.data.ai.mcp.McpServerConfig.SseTransportServer ->
                                                                        config.copy(
                                                                            commonOptions = config.commonOptions.copy(
                                                                                enable = true,
                                                                            ),
                                                                        )
                                                                }
                                                            }
                                                        },
                                                    ),
                                                )
                                            }
                                            replaceMentionWith(state, name)
                                        },
                                        onPickSkill = { skill ->
                                            haptics.perform(HapticPattern.Pop)
                                            // Tagging a skill that is off enables it for
                                            // this assistant straight away.
                                            if (assistant.localTools.none { it == skill }) {
                                                onUpdateAssistant(
                                                    assistant.copy(
                                                        localTools = assistant.localTools + skill,
                                                    ),
                                                )
                                            }
                                            replaceMentionWith(state, skillDisplayName(skill))
                                        },
                                    )
                                }
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = slashQuery != null,
                                    enter = fadeIn(tween(140)) + expandVertically(
                                        animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    ) + slideInVertically(
                                        initialOffsetY = { -it / 3 },
                                        animationSpec = tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                    ),
                                    exit = fadeOut(tween(100)) + shrinkVertically(
                                        animationSpec = tween(140)
                                    ),
                                ) {
                                    SlashCommandPopup(
                                        query = slashQuery.orEmpty(),
                                        settings = settings,
                                        onPick = { command ->
                                            haptics.perform(HapticPattern.Pop)
                                            replaceSlashQuery(state, command)
                                        },
                                        onTag = { tag ->
                                            haptics.perform(HapticPattern.Pop)
                                            taggedItems = if (taggedItems.any { it.id == tag.id }) {
                                                taggedItems.filterNot { it.id == tag.id }
                                            } else {
                                                taggedItems + tag
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Text input with content receiver for paste + overlaid action button
                        Box(
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visible = (sttRecording || sttFinalizing) && hasSelectedSttProvider,
                                enter = fadeIn(spring(dampingRatio = 0.6f, stiffness = 300f)),
                                exit = fadeOut(tween(140)),
                                modifier = Modifier
                                    .matchParentSize()
                                    .zIndex(10f)
                            ) {
                                Surface(
                                    color = blurredContainerColor(MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .lastChatBlurEffect(MaterialTheme.colorScheme.surfaceContainer, inputShape)
                                        .clickable(
                                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            if (sttRecording || sttFinalizing) {
                                                haptics.perform(HapticPattern.Pop)
                                                stopSttRecording(accept = true)
                                            }
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(
                                            top = 12.dp,
                                            bottom = 12.dp,
                                        ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = true,
                                            enter = slideInHorizontally(
                                                initialOffsetX = { it / 2 },
                                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f)
                                            ),
                                            exit = slideOutHorizontally(
                                                targetOffsetX = { it / 2 },
                                                animationSpec = tween(140)
                                            )
                                        ) {
                                            if (sttFinalizing) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(24.dp),
                                                    strokeWidth = 2.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            } else {
                                                STTWaveformLine(
                                                    amplitudes = sttState.amplitudes,
                                                    active = sttRecording,
                                                    modifier = Modifier.fillMaxWidth().height(24.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            val activeTextState = when {
                                isQuestionnaireActive -> questionnaireTextState
                                isToolApprovalActive -> toolApprovalTextState
                                else -> state.textContent
                            }
                            var visualLineCount by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(1) }
                            val lineCount = androidx.compose.runtime.derivedStateOf {
                                maxOf(activeTextState.text.toString().lines().size, visualLineCount)
                            }
                            TextField(
                                state = activeTextState,
                                onTextLayout = { getResult ->
                                    val result = getResult()
                                    if (result != null) {
                                        visualLineCount = result.lineCount
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 1.dp)  // Override internal min height (56dp)
                                    .focusRequester(state.focusRequester)
                                    .then(
                                        if (isQuestionnaireActive || isToolApprovalActive) {
                                            Modifier
                                        } else {
                                            Modifier.contentReceiver(receiveContentListener)
                                        }
                                    )
                                    .onFocusChanged { isFocused = it.isFocused },
                                placeholder = {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !((sttRecording || sttFinalizing) && hasSelectedSttProvider),
                                        enter = fadeIn(tween(220)),
                                        exit = fadeOut(tween(140))
                                    ) {
                                        Text(
                                            text = if (isQuestionnaireActive) {
                                                stringResource(R.string.character_questions_custom_answer_placeholder)
                                            } else if (isToolApprovalActive) {
                                                stringResource(R.string.tool_approval_input_placeholder)
                                            } else {
                                                stringResource(R.string.minimal_chat_input_placeholder, assistant.name)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                },
                                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = 12.dp,
                                    end = androidx.compose.animation.core.animateDpAsState(
                                        targetValue = if ((sttRecording || sttFinalizing) && hasSelectedSttProvider) 150.dp else 52.dp,
                                        animationSpec = tween(220),
                                        label = "input_padding"
                                    ).value,
                                    bottom = 12.dp,
                                ),
                                colors = TextFieldDefaults.colors().copy(
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                )
                            )
                            
                            ExpandButtonOverlay(
                                isVisible = !isExpandedFullScreen && lineCount.value >= 5 && !isQuestionnaireActive && !isToolApprovalActive,
                                onExpand = {
                                    haptics.perform(HapticPattern.Pop)
                                    isExpandedFullScreen = true
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(end = 4.dp, top = 4.dp)
                            )
                            
                            // Action button - bottom-right for multiline, optically centered when collapsed
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                AttachmentImportAction(
                                    isImporting = isImportingAttachments,
                                ) {
                                    val currentAction = when {
                                    isQuestionnaireActive && isFinalQuestion ->
                                        LastChatComposerAction.QuestionnaireSubmit
                                    isQuestionnaireActive -> LastChatComposerAction.QuestionnaireNext
                                    isToolApprovalActive -> LastChatComposerAction.ToolApprovalDeny
                                    state.loading -> LastChatComposerAction.Loading
                                    !state.isEmpty() -> LastChatComposerAction.Send
                                    hasSelectedSttProvider && sttRecording ->
                                        LastChatComposerAction.SttRecording
                                    hasSelectedSttProvider && sttFinalizing ->
                                        LastChatComposerAction.SttFinalizing
                                    hasSelectedSttProvider && settings.displaySetting.sttReplaceModelIcon ->
                                        LastChatComposerAction.Stt
                                    platformSpeech.isListening -> LastChatComposerAction.SttRecording
                                    else -> LastChatComposerAction.Picker
                                }
                                LastChatComposerActionButton(
                                    action = currentAction,
                                    containerColorOverride = questionnaireActionColor(currentAction, questionnaireAnswered),
                                    border = questionnaireActionBorder(currentAction, questionnaireAnswered),
                                    onClick = {
                                        when (currentAction) {
                                            LastChatComposerAction.Send,
                                            LastChatComposerAction.Loading,
                                            LastChatComposerAction.ToolApprovalDeny,
                                            LastChatComposerAction.QuestionnaireNext,
                                            LastChatComposerAction.QuestionnaireSubmit -> sendMessage()
                                            LastChatComposerAction.Stt -> {
                                                haptics.perform(HapticPattern.Pop)
                                                // Platform dictation needs no model, so it is
                                                // preferred; sherpa is the fallback.
                                                if (platformSpeech.isAvailable) {
                                                    startPlatformDictation()
                                                } else {
                                                    startSttRecording()
                                                }
                                            }
                                            LastChatComposerAction.SttRecording -> {
                                                haptics.perform(HapticPattern.Pop)
                                                if (platformSpeech.isListening) {
                                                    stopPlatformDictation(accept = true)
                                                } else {
                                                    stopSttRecording(accept = true)
                                                }
                                            }
                                            LastChatComposerAction.Picker -> {
                                                haptics.perform(HapticPattern.Pop)
                                                if (platformSpeech.isAvailable) {
                                                    startPlatformDictation()
                                                } else {
                                                    startSttRecording()
                                                }
                                            }
                                            LastChatComposerAction.SttFinalizing -> {
                                                showPicker = true
                                            }
                                        }
                                    },
                                ) { action ->
                                    when (action) {
                                        LastChatComposerAction.Loading -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        LastChatComposerAction.Send,
                                        LastChatComposerAction.QuestionnaireSubmit -> {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (action == LastChatComposerAction.QuestionnaireSubmit && !questionnaireAnswered) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            )
                                        }
                                        LastChatComposerAction.QuestionnaireNext -> {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = if (!questionnaireAnswered) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            )
                                        }
                                        LastChatComposerAction.ToolApprovalDeny -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        LastChatComposerAction.Stt,
                                        LastChatComposerAction.SttRecording -> {
                                            Icon(
                                                imageVector = if (action == LastChatComposerAction.SttRecording) Icons.Rounded.Pause else Icons.Rounded.Mic,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = if (action == LastChatComposerAction.SttRecording) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                        LastChatComposerAction.SttFinalizing -> Unit
                                        LastChatComposerAction.Picker -> {
                                            // Single attachment button lives on the left of the
                                            // composer; the right side is voice/send only.
                                            Icon(
                                                imageVector = Icons.Rounded.Mic,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                }
                            }
                        }  // Box for TextField + Action button ends
                    }  // Column ends
                }  // Surface ends
            }  // Row ends

            bottomAccessory?.invoke()
        }  // Column ends
    }  // Box ends
    
    if (isExpandedFullScreen) {
        Dialog(
            onDismissRequest = { isExpandedFullScreen = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            val dialogView = LocalView.current
            val isDarkTheme = LocalDarkMode.current
            val backgroundColor = MaterialTheme.colorScheme.background

            SideEffect {
                val dialogWindow = findDialogWindow(dialogView)
                dialogWindow?.let { window ->
                    window.setDimAmount(0f)
                    @Suppress("DEPRECATION")
                    window.statusBarColor = android.graphics.Color.TRANSPARENT
                    @Suppress("DEPRECATION")
                    window.navigationBarColor = android.graphics.Color.TRANSPARENT
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = backgroundColor.luminance() > 0.5f
                        isAppearanceLightNavigationBars = !isDarkTheme
                    }
                }
            }

            val transitionState = remember { MutableTransitionState(false) }
            LaunchedEffect(Unit) {
                transitionState.targetState = true
            }
            
            // Share the same activeTextState so the text is preserved
            val activeTextState = when {
                isQuestionnaireActive -> questionnaireTextState
                isToolApprovalActive -> toolApprovalTextState
                else -> state.textContent
            }
            
            // Request focus when dialog opens
            val expandedFocusRequester = remember { androidx.compose.ui.focus.FocusRequester() }
            LaunchedEffect(transitionState.currentState) {
                if (transitionState.currentState) {
                    expandedFocusRequester.requestFocus()
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visibleState = transitionState,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                ) + fadeIn(tween(300)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing)
                ) + fadeOut(tween(200))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundColor)
                        .statusBarsPadding()
                        .imePadding()
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Top bar with minimize button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            IconButton(
                                onClick = { 
                                    haptics.perform(HapticPattern.Pop)
                                    isExpandedFullScreen = false 
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FullscreenExit,
                                    contentDescription = "Minimize",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        
                        // Text input field taking up remaining space
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            TextField(
                                state = activeTextState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .focusRequester(expandedFocusRequester),
                                placeholder = {
                                    Text(
                                        text = if (isQuestionnaireActive) {
                                            stringResource(R.string.character_questions_custom_answer_placeholder)
                                        } else if (isToolApprovalActive) {
                                            stringResource(R.string.tool_approval_input_placeholder)
                                        } else {
                                            stringResource(R.string.minimal_chat_input_placeholder, assistant.name)
                                        }
                                    )
                                },
                                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 5),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    top = 16.dp,
                                    end = 16.dp,
                                    bottom = 80.dp, // Leave space for send button
                                ),
                                colors = TextFieldDefaults.colors().copy(
                                    unfocusedIndicatorColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                )
                            )
                            
                            // Floating send button at the bottom right
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(16.dp)
                            ) {
                                AttachmentImportAction(
                                    isImporting = isImportingAttachments,
                                    modifier = Modifier.size(AppSize.ChromePill),
                                ) {
                                    val currentAction = when {
                                    isQuestionnaireActive && isFinalQuestion ->
                                        LastChatComposerAction.QuestionnaireSubmit
                                    isQuestionnaireActive -> LastChatComposerAction.QuestionnaireNext
                                    isToolApprovalActive -> LastChatComposerAction.ToolApprovalDeny
                                    state.loading -> LastChatComposerAction.Loading
                                    !state.isEmpty() -> LastChatComposerAction.Send
                                    else -> LastChatComposerAction.Picker
                                }
                                LastChatComposerActionButton(
                                    action = currentAction,
                                    onClick = {
                                        when (currentAction) {
                                            LastChatComposerAction.Send,
                                            LastChatComposerAction.Loading,
                                            LastChatComposerAction.ToolApprovalDeny,
                                            LastChatComposerAction.QuestionnaireNext,
                                            LastChatComposerAction.QuestionnaireSubmit -> {
                                                sendMessage()
                                                isExpandedFullScreen = false
                                            }
                                            else -> Unit
                                        }
                                    },
                                    modifier = Modifier.size(AppSize.ChromePill),
                                    containerColorOverride = if (currentAction == LastChatComposerAction.Picker) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        questionnaireActionColor(currentAction, questionnaireAnswered)
                                    },
                                    border = questionnaireActionBorder(currentAction, questionnaireAnswered),
                                ) { action ->
                                    when (action) {
                                        LastChatComposerAction.Loading -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        LastChatComposerAction.Send,
                                        LastChatComposerAction.QuestionnaireSubmit -> {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = if (action == LastChatComposerAction.QuestionnaireSubmit && !questionnaireAnswered) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            )
                                        }
                                        LastChatComposerAction.QuestionnaireNext -> {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = if (!questionnaireAnswered) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimary
                                                },
                                            )
                                        }
                                        LastChatComposerAction.ToolApprovalDeny -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = null,
                                                modifier = Modifier.size(24.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Bottom sheet picker with custom MinimalPickerContent
    // Optical roundness: sheet corners (40dp) = button corners (24dp) + padding (16dp)
    if (showPluginTagger) {
        TagPickerSheet(
            title = stringResource(R.string.minimal_input_plugins),
            entries = settings.mcpServers.map { server ->
                ComposerTag(
                    id = server.id.toString(),
                    label = server.commonOptions.name.ifBlank { "MCP" },
                    kind = ComposerTag.TagKind.PLUGIN,
                )
            },
            selectedIds = taggedItems.map { it.id }.toSet(),
            onToggle = { tag ->
                taggedItems = if (taggedItems.any { it.id == tag.id }) {
                    taggedItems.filterNot { it.id == tag.id }
                } else {
                    taggedItems + tag
                }
            },
            onDismissRequest = { showPluginTagger = false },
        )
    }

    if (showSkillTagger) {
        TagPickerSheet(
            title = stringResource(R.string.minimal_input_skills),
            entries = buildList {
                settings.skills.forEach { skill ->
                    add(
                        ComposerTag(
                            id = "skill:${skill.id}",
                            label = skill.name,
                            kind = ComposerTag.TagKind.SKILL,
                        )
                    )
                }
                settings.lorebooks.forEach { lorebook ->
                    add(
                        ComposerTag(
                            id = "lorebook:${lorebook.id}",
                            label = lorebook.name,
                            kind = ComposerTag.TagKind.LOREBOOK,
                        )
                    )
                }
            },
            selectedIds = taggedItems.map { it.id }.toSet(),
            onToggle = { tag ->
                taggedItems = if (taggedItems.any { it.id == tag.id }) {
                    taggedItems.filterNot { it.id == tag.id }
                } else {
                    taggedItems + tag
                }
            },
            onDismissRequest = { showSkillTagger = false },
        )
    }

    if (showWorkspaceFilePicker) {
        WorkspaceFilePickerSheet(
            onPick = { entry ->
                showWorkspaceFilePicker = false
                val uri = Uri.parse("file://" + entry.path)
                state.addFiles(
                    listOf(
                        UIMessagePart.Document(
                            url = uri.toString(),
                            fileName = entry.name,
                            mime = "application/octet-stream",
                        )
                    )
                )
                // Tell the model where the tagged workspace file lives.
                state.appendText("[workspace file: ${entry.path}] ")
            },
            onDismissRequest = { showWorkspaceFilePicker = false },
        )
    }

    if (showPicker) {
        ModalBottomSheet(
containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { showPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = pickerSheetShape,
            dragHandle = null
        ) {
            MinimalPickerContent(
                state = state,
                conversation = conversation,
                settings = settings,
                assistant = assistant,
                currentChatModel = currentChatModel,
                cameraPermission = cameraPermission,
                enableSearch = enableSearch,
                onToggleSearch = onToggleSearch,
                onUpdateChatModel = onUpdateChatModel,
                onUpdateConversation = onUpdateConversation,
                onUpdateAssistant = onUpdateAssistant,
                onUpdateSearchService = onUpdateSearchService,
                onNavigateToLorebook = onNavigateToLorebook,
                onRequestImageGen = onRequestImageGen,
                onRequestImageGenMode = onRequestImageGenMode,
                onArmCreateImage = { createImageArmed = true },
                onUploadToWorkspace = { uploadToWorkspaceLauncher.launch("*/*") },
                onOpenWorkspaceFilePicker = { showWorkspaceFilePicker = true },
                onOpenPluginTagger = { showPluginTagger = true },
                onOpenSkillTagger = { showSkillTagger = true },
                onRefreshContext = onRefreshContext,
                importScope = scope,
                onAttachmentImportStarted = onAttachmentImportStarted,
                onAttachmentImportFinished = onAttachmentImportFinished,
                onDismiss = { showPicker = false }
            )
        }
    }
}

@Composable
private fun AttachmentImportAction(
    isImporting: Boolean,
    modifier: Modifier = Modifier.size(36.dp),
    idleContent: @Composable () -> Unit,
) {
    AnimatedContent(
        targetState = isImporting,
        modifier = modifier,
        transitionSpec = {
            (fadeIn(tween(150)) + scaleIn(tween(250), initialScale = 0.6f)) togetherWith
                (fadeOut(tween(150)) + scaleOut(tween(250), targetScale = 0.6f))
        },
        contentAlignment = Alignment.Center,
        label = "AttachmentImportAction",
    ) { importing ->
        if (importing) {
            ContainedLoadingIndicator(modifier = Modifier.fillMaxSize())
        } else {
            idleContent()
        }
    }
}

@Composable
private fun WorkspaceRequiredCard(
    fileName: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = AppShapes.CardMedium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.workspace_required_card_title, fileName),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.workspace_required_card_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cancel),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CharacterQuestionsCard(
    questionnaire: AskUserQuestionnaire,
    currentIndex: Int,
    selectedOptionLabel: String?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onDismiss: () -> Unit,
    onSelectOption: (AskUserOption) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val question = questionnaire.questions.getOrNull(currentIndex) ?: return
    val canGoPrevious = currentIndex > 0
    val isFinalQuestion = currentIndex == questionnaire.questions.lastIndex
    val accent = MaterialTheme.colorScheme.primary
    val haptics = rememberPremiumHaptics()
    val progress by animateFloatAsState(
        targetValue = (currentIndex + 1).toFloat() / questionnaire.questions.size.toFloat(),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 260f),
        label = "questionnaireProgress",
    )

    Surface(
        shape = AppShapes.CardMedium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Premium header: gradient badge, progress text and a smooth progress bar.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = accent,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.character_questions_progress, currentIndex + 1, questionnaire.questions.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = question.question,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = {
                        haptics.perform(HapticPattern.Pop)
                        onDismiss()
                    },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.banner_dismiss),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(accent),
                )
            }

            // Hint: the message box below is the place for a free-form answer.
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.questionnaire_write_own_answer),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            question.options.forEach { option ->
                CharacterQuestionOptionRow(
                    option = option,
                    selected = selectedOptionLabel == option.label,
                    onClick = { onSelectOption(option) },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (canGoPrevious) {
                    TextButton(
                        onClick = {
                            haptics.perform(HapticPattern.Pop)
                            onPrevious()
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(stringResource(R.string.previous))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                if (isFinalQuestion) {
                    FilledTonalButton(
                        onClick = {
                            haptics.perform(HapticPattern.Send)
                            onSubmit()
                        },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Send,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(stringResource(R.string.send))
                    }
                } else {
                    FilledTonalButton(
                        onClick = {
                            haptics.perform(HapticPattern.Pop)
                            onNext()
                        },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text(stringResource(R.string.next))
                        Spacer(modifier = Modifier.size(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterQuestionOptionRow(
    option: AskUserOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberPremiumHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 700f),
        label = "question_option_scale",
    )
    val accent = MaterialTheme.colorScheme.primary
    Surface(
        onClick = {
            haptics.perform(HapticPattern.Pop)
            onClick()
        },
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            accent.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                )
                option.description?.takeIf { it.isNotBlank() }?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private data class PendingToolApproval(
    val toolCallId: String,
    val toolName: String,
    val arguments: String,
) {
    val isWorkspaceTool: Boolean
        get() = toolName.startsWith("workspace_")
}

private fun List<me.rerere.ai.ui.UIMessage>.findPendingToolApproval(): PendingToolApproval? {
    return firstNotNullOfOrNull { message ->
        message.getToolCalls().firstOrNull { toolCall ->
            toolCall.toolName != ASK_USER_TOOL_NAME &&
                toolCall.approvalState is ToolApprovalState.Pending
        }?.let { toolCall ->
            PendingToolApproval(
                toolCallId = toolCall.toolCallId,
                toolName = toolCall.toolName,
                arguments = toolCall.arguments,
            )
        }
    }
}

@Composable
private fun ToolApprovalCard(
    approval: PendingToolApproval,
    onApprove: () -> Unit,
    onAlwaysApproveWorkspace: () -> Unit,
    onDenyWithInstruction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = MaterialTheme.colorScheme.primary
    var detailsExpanded by remember(approval.toolCallId) { mutableStateOf(false) }

    Surface(
        shape = AppShapes.CardMedium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = accent,
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.tool_approval_title),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = approval.displayName(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val summary = approval.summary()
            if (summary.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (detailsExpanded) 50 else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (approval.arguments.isNotBlank()) {
                            Spacer(modifier = Modifier.size(6.dp))
                            Text(
                                text = if (detailsExpanded) "Hide details" else "Show details",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.clickable { detailsExpanded = !detailsExpanded },
                            )
                            AnimatedVisibility(
                                visible = detailsExpanded,
                                enter = fadeIn(tween(180)) + expandVertically(tween(220)),
                                exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
                            ) {
                                Text(
                                    text = approval.arguments.take(2000),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            ToolApprovalActionRow(
                label = stringResource(R.string.tool_approval_approve),
                description = stringResource(R.string.tool_approval_approve_desc),
                icon = Icons.Rounded.Check,
                selected = true,
                onClick = onApprove,
            )
            if (approval.isWorkspaceTool) {
                ToolApprovalActionRow(
                    label = stringResource(R.string.tool_approval_always_workspace),
                    description = stringResource(R.string.tool_approval_always_workspace_desc),
                    icon = Icons.Rounded.Save,
                    selected = false,
                    onClick = onAlwaysApproveWorkspace,
                )
            }
            ToolApprovalActionRow(
                label = stringResource(R.string.tool_approval_deny_with_instruction),
                description = stringResource(R.string.tool_approval_deny_with_instruction_desc),
                icon = Icons.Rounded.Edit,
                selected = false,
                onClick = onDenyWithInstruction,
            )
        }
    }
}

@Composable
private fun ToolApprovalActionRow(
    label: String,
    description: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberPremiumHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f),
        label = "tool_approval_action_scale"
    )

    Surface(
        onClick = {
            haptics.perform(HapticPattern.Pop)
            onClick()
        },
        shape = RoundedCornerShape(20.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        interactionSource = interactionSource,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PendingToolApproval.displayName(): String = when (toolName) {
    "workspace_shell" -> stringResource(R.string.activity_timeline_tool_workspace_shell)
    "workspace_read_file" -> stringResource(R.string.activity_timeline_tool_workspace_read_file)
    "workspace_write_file" -> stringResource(R.string.activity_timeline_tool_workspace_write_file)
    "workspace_edit_file" -> stringResource(R.string.activity_timeline_tool_workspace_edit_file)
    "workspace_view_image" -> stringResource(R.string.activity_timeline_tool_workspace_view_image)
    else -> toolName.replace("_", " ").replaceFirstChar { it.uppercase() }
}

private fun PendingToolApproval.summary(): String {
    val args = runCatching { JsonInstantPretty.parseToJsonElement(arguments).jsonObject }.getOrNull()
    val key = when (toolName) {
        "workspace_shell" -> "command"
        "workspace_read_file", "workspace_write_file", "workspace_edit_file", "workspace_view_image" -> "path"
        else -> null
    }
    return key?.let { args?.get(it)?.jsonPrimitiveOrNull?.contentOrNull }
        ?: arguments.take(240)
}

@Composable
private fun MinimalPickerContent(
    state: ChatInputState,
    conversation: Conversation,
    settings: Settings,
    assistant: Assistant,
    currentChatModel: Model?,
    cameraPermission: com.grexlabs.ai.ui.components.ui.permission.PermissionState,
    enableSearch: Boolean,
    onToggleSearch: (Boolean) -> Unit,
    onUpdateChatModel: (Model) -> Unit,
    onUpdateConversation: (Conversation) -> Unit,
    onUpdateAssistant: (Assistant) -> Unit,
    onUpdateSearchService: (Int) -> Unit,
    onNavigateToLorebook: (String) -> Unit,
    onRequestImageGen: () -> Unit,
    onRequestImageGenMode: (Int) -> Unit,
    onArmCreateImage: () -> Unit,
    onUploadToWorkspace: () -> Unit,
    onOpenWorkspaceFilePicker: () -> Unit,
    onOpenPluginTagger: () -> Unit,
    onOpenSkillTagger: () -> Unit,
    onRefreshContext: suspend () -> ChatService.ContextRefreshResult,
    importScope: CoroutineScope,
    onAttachmentImportStarted: () -> Unit,
    onAttachmentImportFinished: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val haptics = rememberPremiumHaptics(enabled = settings.displaySetting.enableUIHaptics)
    val availableSkills = remember(settings.skills) {
        settings.skills
    }
    val availableSkillIds = remember(availableSkills) { availableSkills.map { it.id }.toSet() }
    val assistantAvailableSkillIds = remember(settings.skills, assistant.id) {
        settings.skills.filter { it.isAvailableForAssistant(assistant.id) }.map { it.id }.toSet()
    }
    
    // OLED dark mode detection for buttons (not sheet backgrounds)
    val amoledMode by com.grexlabs.ai.ui.hooks.rememberAmoledDarkMode()
    val isDarkMode = com.grexlabs.ai.ui.theme.LocalDarkMode.current
    val isAmoled = amoledMode && isDarkMode
    // Sheet background uses surfaceContainerLow always
    val sheetContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
    
    // Camera state
    var cameraOutputUri by remember { mutableStateOf<Uri?>(null) }
    var cameraOutputFile by remember { mutableStateOf<File?>(null) }
    
    // Sub-picker states
    var showModelPicker by remember { mutableStateOf(false) }
    var showReasoningPicker by remember { mutableStateOf(false) }
    var showSkillsPicker by remember { mutableStateOf(false) }
    var showLorebooksPicker by remember { mutableStateOf(false) }
    var showPluginsPicker by remember { mutableStateOf(false) }
    var showContextRefreshDialog by remember { mutableStateOf(false) }
    var showContextSummaryEditDialog by remember { mutableStateOf(false) }
    var editableContextSummary by remember(conversation.contextSummary) {
        mutableStateOf(conversation.contextSummary.orEmpty())
    }
    var showSearchPicker by remember { mutableStateOf(false) }
    val modelCatalogService: ModelCatalogService = koinInject()
    val catalogSnapshot by modelCatalogService.snapshotFlow.collectAsStateWithLifecycle()
    val assistantDefaultSkillIds = assistant.enabledSkillIds.intersect(assistantAvailableSkillIds)
    val alwaysEnabledSkillIds = availableSkills
        .filter { it.alwaysEnabled && assistantAvailableSkillIds.contains(it.id) }
        .map { it.id }
        .toSet()
    val effectiveActiveSkillIds = if (conversation.enabledModeIds.hasManualSkillSelectionOverride() || conversation.enabledModeIds.isNotEmpty()) {
        conversation.enabledModeIds.withoutSkillSelectionOverride()
    } else {
        assistantDefaultSkillIds + alwaysEnabledSkillIds
    }.intersect(availableSkillIds)
    
    // Track the last valid search provider index so selection persists when search is disabled
    // Initialize from assistant's searchMode if available, otherwise use global setting
    val initialProviderIndex = when (val mode = assistant.searchMode) {
        is com.grexlabs.ai.data.model.AssistantSearchMode.Provider -> mode.index
        else -> settings.searchServiceSelected.coerceAtLeast(0)
    }
    var lastValidProviderIndex by rememberSaveable(initialProviderIndex) { mutableStateOf(initialProviderIndex) }
    
    // Update lastValidProviderIndex when a valid external index is set
    val currentProviderIndex = when (val mode = assistant.searchMode) {
        is com.grexlabs.ai.data.model.AssistantSearchMode.Provider -> mode.index
        else -> -1
    }
    // Sync immediately when currentProviderIndex changes (no LaunchedEffect delay to prevent flickering)
    if (currentProviderIndex >= 0 && currentProviderIndex < settings.searchServices.size && currentProviderIndex != lastValidProviderIndex) {
        lastValidProviderIndex = currentProviderIndex
    }
    
    // Calculate effective provider index (use tracked value when current is invalid)
    val effectiveProviderIndex = if (currentProviderIndex >= 0 && currentProviderIndex < settings.searchServices.size) {
        currentProviderIndex
    } else {
        lastValidProviderIndex.coerceIn(0, (settings.searchServices.size - 1).coerceAtLeast(0))
    }
    
    // Button shapes for grouped appearance (24dp outer corners, 10dp inner, matches floating toolbar)
    val leftButtonShape = RoundedCornerShape(topStart = 24.dp, topEnd = 10.dp, bottomStart = 24.dp, bottomEnd = 10.dp)
    val middleButtonShape = RoundedCornerShape(10.dp)
    val rightButtonShape = RoundedCornerShape(topStart = 10.dp, topEnd = 24.dp, bottomStart = 10.dp, bottomEnd = 24.dp)

    fun importImages(
        uris: List<Uri>,
        onFinally: () -> Unit = {}
    ) {
        if (uris.isEmpty()) {
            onFinally()
            return
        }

        onAttachmentImportStarted()
        importScope.launch {
            try {
                val importedUris = withContext(Dispatchers.IO) {
                    ChatAttachmentManager.importChatFiles(uris)
                }
                if (importedUris.isEmpty()) {
                    Log.w("MinimalChatInput", "Failed to import ${uris.size} selected image(s)")
                    toaster.show(context.getString(R.string.chat_input_selected_image_failed))
                } else {
                    state.addImages(importedUris)
                }
            } finally {
                onAttachmentImportFinished()
                onFinally()
            }
        }
    }
    
    // Camera launcher
    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { captureSuccessful ->
        val capturedUri = cameraOutputUri
        val capturedFile = cameraOutputFile
        if (captureSuccessful && capturedUri != null) {
            onDismiss()
            importImages(
                uris = listOf(capturedUri),
                onFinally = {
                    capturedFile?.delete()
                    cameraOutputFile = null
                    cameraOutputUri = null
                }
            )
        } else {
            cameraOutputFile?.delete()
            cameraOutputFile = null
            cameraOutputUri = null
        }
    }
    
    // Photo picker launcher
    val imagePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { selectedUris ->
        if (selectedUris.isNotEmpty()) {
            onDismiss()
            importImages(uris = selectedUris)
        }
    }
    
    // File picker launcher - categorizes files by type
    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { selectedUris ->
        if (selectedUris.isNotEmpty()) {
            onDismiss()
            val isWorkspaceEnabled = assistant.workspaceId != null
            onAttachmentImportStarted()
            importScope.launch {
                try {
                    val importedFiles = withContext(Dispatchers.IO) {
                        context.prepareImportedPickerFiles(
                            selectedUris = selectedUris,
                            isWorkspaceEnabled = isWorkspaceEnabled,
                        )
                    }

                    importedFiles.unsupportedFileNames.forEach { fileName ->
                        toaster.show(
                            context.getString(
                                R.string.chat_input_unsupported_file_type,
                                fileName
                            )
                        )
                    }
                    importedFiles.failedFileNames.forEach { fileName ->
                        toaster.show(context.getString(R.string.chat_input_add_file_failed, fileName))
                    }

                    if (importedFiles.imageUris.isNotEmpty()) {
                        state.addImages(importedFiles.imageUris)
                    }
                    if (importedFiles.documents.isNotEmpty()) {
                        state.addFiles(importedFiles.documents)
                    }
                    if (importedFiles.mediaParts.isNotEmpty()) {
                        state.addMediaParts(importedFiles.mediaParts)
                    }
                } finally {
                    onAttachmentImportFinished()
                }
            }
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // File upload buttons - grouped with corner shapes (no outer container)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Camera button - icon only, no label
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                PermissionManager(permissionState = cameraPermission) {
                    MinimalFileButtonGroupedIconOnly(
                        icon = Icons.Rounded.CameraAlt,
                        shape = leftButtonShape,
                        modifier = Modifier.fillMaxSize(),
                        onClick = {
                            if (cameraPermission.allRequiredPermissionsGranted) {
                                cameraOutputFile = context.cacheDir.resolve("camera_${Uuid.random()}.jpg")
                                cameraOutputUri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    cameraOutputFile!!
                                )
                                cameraLauncher.launch(cameraOutputUri!!)
                            } else {
                                cameraPermission.requestPermissions()
                            }
                        }
                    )
                }
            }
            
            // Photos button - icon only, no label
            MinimalFileButtonGroupedIconOnly(
                icon = Icons.Rounded.Image,
                shape = middleButtonShape,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                }
            )
            
            // Files button - icon only, no label
            MinimalFileButtonGroupedIconOnly(
                icon = Icons.Rounded.FolderOpen,
                shape = rightButtonShape,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onClick = {
                    filePickerLauncher.launch("*/*")
                }
            )
        }
        
        // "Create image" tag: arms the composer so the next message explicitly asks
        // for image generation (like the edit tag, but for images).
        MinimalPickerItem(
            icon = {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = stringResource(R.string.chat_input_create_image_tag),
            subtitle = stringResource(R.string.chat_input_create_image_tag_desc),
            onClick = {
                haptics.perform(HapticPattern.Pop)
                onArmCreateImage()
                onDismiss()
            }
        )

        // Model picker: intentionally not listed in the "+" menu. Model selection
        // lives in Settings > Default Models, so the composer stays lean.
        val currentModel = currentChatModel

        // Thinking - always available so the mode can be picked for any model.
        MinimalPickerItem(
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp)
                )
            },
            title = stringResource(R.string.minimal_input_thinking),
            subtitle = stringResource(R.string.minimal_input_thinking_desc),
            onClick = {
                showReasoningPicker = true
            }
        )

        
        // Search picker - show selected provider if enabled (use effectiveProviderIndex to track current selection)
        val searchService = settings.searchServices.getOrNull(effectiveProviderIndex)
        val searchProviderName = if (searchService != null) {
            SearchServiceOptions.TYPES[searchService::class]
        } else null
        
        // Show provider icon when search is enabled and a provider is configured
        MinimalPickerItem(
            icon = {
                // Only show provider icon when search is actually enabled
                if (enableSearch && searchProviderName != null) {
                    SearchProviderIcon(
                        name = searchProviderName,
                        service = searchService,
                        catalogSnapshot = catalogSnapshot,
                        modifier = Modifier.size(24.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (enableSearch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            title = if (enableSearch && searchProviderName != null) searchProviderName else stringResource(R.string.minimal_input_search),
            subtitle = if (enableSearch) stringResource(R.string.web_search_enabled) else stringResource(R.string.minimal_input_search_desc),
            onClick = { 
                showSearchPicker = true
            }
        )
        
        if (settings.skills.isNotEmpty()) {
            // Skills - use enabledModeIds (legacy field) for per-chat overrides.
            val activeSkills = availableSkills.filter { skill ->
                effectiveActiveSkillIds.contains(skill.id)
            }
            val activeSkillsCount = activeSkills.size
            val skillsActive = activeSkillsCount > 0
            val singleActiveSkillIcon = activeSkills.singleOrNull()?.icon
            MinimalPickerItem(
                icon = {
                    Icon(
                        imageVector = if (singleActiveSkillIcon != null) {
                            ModeIcons.getIcon(singleActiveSkillIcon)
                        } else {
                            Icons.Rounded.Category
                        },
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (skillsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                title = stringResource(R.string.minimal_input_skills),
                subtitle = if (activeSkillsCount > 0) {
                    stringResource(R.string.skills_picker_active_count, activeSkillsCount)
                } else {
                    stringResource(R.string.minimal_input_skills_desc)
                },
                onClick = {
                    showSkillsPicker = true
                }
            )
        }
        
        if (settings.lorebooks.isNotEmpty()) {
            // Lorebooks - show active count and blue icon when enabled
            val lorebookIds = settings.lorebooks.map { it.id }.toSet()
            val activeLorebookIds = (conversation.enabledLorebookIds ?: assistant.enabledLorebookIds).intersect(lorebookIds)
            val activeLorebooksCount = activeLorebookIds.size
            val lorebooksActive = activeLorebooksCount > 0
            MinimalPickerItem(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Book,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (lorebooksActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                title = stringResource(R.string.minimal_input_lorebooks),
                subtitle = if (activeLorebooksCount > 0) "$activeLorebooksCount active" else stringResource(R.string.minimal_input_lorebooks_desc),
                onClick = {
                    showLorebooksPicker = true
                }
            )
        }

        if (settings.mcpServers.isNotEmpty()) {
            val availablePluginIds = settings.mcpServers
                .filter { it.commonOptions.enable }
                .map { it.id }
                .toSet()
            val activePluginsCount = assistant.mcpServers.intersect(availablePluginIds).size
            val pluginsActive = activePluginsCount > 0
            MinimalPickerItem(
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Extension,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (pluginsActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                title = stringResource(R.string.minimal_input_plugins),
                subtitle = if (pluginsActive) {
                    stringResource(R.string.plugins_picker_active_count, activePluginsCount)
                } else {
                    stringResource(R.string.minimal_input_plugins_desc)
                },
                onClick = { showPluginsPicker = true },
            )
        }
        
    }
    
    // Reasoning picker sheet
    if (showReasoningPicker) {
        ReasoningPicker(
            model = currentChatModel,
            // Unset thinking budget = Auto: the model decides how much effort to spend,
            // which keeps simple chats fast.
            reasoningTokens = assistant.thinkingBudget ?: -1,
            onDismissRequest = { showReasoningPicker = false },
            onUpdateReasoningTokens = { tokens ->
                onUpdateAssistant(assistant.copy(thinkingBudget = tokens))
                showReasoningPicker = false
            }
        )
    }
    
    // Model picker sheet - direct ModalBottomSheet (not ModelSelector which shows its own button)
    if (showModelPicker) {
        val modelPickerSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val filteredProviders = settings.providers.filter { 
            it.enabled && it.models.any { model -> model.type == me.rerere.ai.provider.ModelType.CHAT }
        }
        
        ModalBottomSheet(
containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { showModelPicker = false },
            sheetState = modelPickerSheetState,
            sheetGesturesEnabled = false,
            dragHandle = {
                IconButton(
                    onClick = {
                        scope.launch {
                            modelPickerSheetState.hide()
                            showModelPicker = false
                        }
                    }
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, null)
                }
            }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight(0.8f)
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ModelList(
                    currentModel = assistant.chatModelId ?: settings.chatModelId,
                    providers = filteredProviders,
                    modelType = me.rerere.ai.provider.ModelType.CHAT,
                    onSelect = { selectedModel: Model ->
                        onUpdateChatModel(selectedModel)
                        scope.launch {
                            modelPickerSheetState.hide()
                            showModelPicker = false
                        }
                    },
                    onDismiss = {
                        scope.launch {
                            modelPickerSheetState.hide()
                            showModelPicker = false
                        }
                    }
                )
            }
        }
    }
    
    // Skills picker sheet
    if (showSkillsPicker) {
        SkillsPickerSheet(
            settings = settings,
            assistant = assistant,
            conversation = conversation,
            onUpdateConversation = onUpdateConversation,
            onDismiss = { showSkillsPicker = false }
        )
    }
    
    // Lorebooks picker sheet
    if (showLorebooksPicker) {
        LorebooksPickerSheet(
            settings = settings,
            assistant = assistant,
            conversation = conversation,
            onUpdateConversation = onUpdateConversation,
            onNavigateToLorebook = { lorebookId ->
                showLorebooksPicker = false
                onNavigateToLorebook(lorebookId)
            },
            onDismiss = { showLorebooksPicker = false }
        )
    }

    if (showPluginsPicker) {
        PluginsPickerSheet(
            settings = settings,
            assistant = assistant,
            onUpdateAssistant = onUpdateAssistant,
            onDismiss = { showPluginsPicker = false },
        )
    }
    
    // Context Refresh dialog (same as floating toolbar)
    if (showContextRefreshDialog) {
        ContextRefreshDialog(
            conversation = conversation,
            onRefresh = onRefreshContext,
            onEditSummary = {
                editableContextSummary = conversation.contextSummary.orEmpty()
                showContextSummaryEditDialog = true
            },
            onRevertSummary = {
                onUpdateConversation(
                    conversation.copy(
                        contextSummary = null,
                        contextSummaryUpToIndex = -1,
                        lastRefreshTime = 0L,
                        updateAt = Instant.now()
                    )
                )
            },
            onDismiss = { showContextRefreshDialog = false }
        )
    }

    if (showContextSummaryEditDialog) {
        AlertDialog(
            onDismissRequest = { showContextSummaryEditDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            title = {
                Text(
                    text = stringResource(R.string.context_refresh_edit_summary),
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                TextField(
                    value = editableContextSummary,
                    onValueChange = { editableContextSummary = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    placeholder = {
                        Text(stringResource(R.string.context_refresh_edit_summary_placeholder))
                    }
                )
            },
            confirmButton = {
                IconButton(
                    onClick = {
                        haptics.perform(HapticPattern.Success)
                        val trimmedSummary = editableContextSummary.trim()
                        onUpdateConversation(
                            conversation.copy(
                                contextSummary = trimmedSummary.takeIf { it.isNotBlank() },
                                contextSummaryUpToIndex = if (trimmedSummary.isBlank()) {
                                    -1
                                } else {
                                    conversation.contextSummaryUpToIndex
                                },
                                lastRefreshTime = if (trimmedSummary.isBlank()) 0L else System.currentTimeMillis(),
                                updateAt = Instant.now()
                            )
                        )
                        showContextSummaryEditDialog = false
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = stringResource(R.string.context_refresh_save_summary)
                    )
                }
            },
            dismissButton = {
                IconButton(
                    onClick = {
                        haptics.perform(HapticPattern.Pop)
                        showContextSummaryEditDialog = false
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(android.R.string.cancel)
                    )
                }
            }
        )
    }
    
    // Search picker sheet (same as floating toolbar) - direct content, no intermediate button
    if (showSearchPicker) {
        val chatModel = currentChatModel
        
        ModalBottomSheet(
containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
            onDismissRequest = { showSearchPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .padding(bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.search_picker_title),
                    style = MaterialTheme.typography.titleLarge
                )
                
                // Direct SearchPicker content
                SearchPicker(
                    enableSearch = enableSearch,
                    settings = settings,
                    model = chatModel,
                    onToggleSearch = { enabled ->
                        if (enabled) {
                            // When turning on, restore the last known valid provider index
                            onUpdateSearchService(effectiveProviderIndex)
                        }
                        onToggleSearch(enabled)
                    },
                    onUpdateSearchService = { index ->
                        // Track this selection
                        lastValidProviderIndex = index
                        onUpdateSearchService(index)
                    },
                    selectedProviderIndex = effectiveProviderIndex,  // Use effective index so selection persists when off
                    preferBuiltInSearch = assistant.preferBuiltInSearch,
                    onTogglePreferBuiltInSearch = { enabled ->
                        onUpdateAssistant(assistant.copy(preferBuiltInSearch = enabled))
                    },
                    onDismiss = { showSearchPicker = false },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun STTWaveformLine(
    amplitudes: List<Float>,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val count = 21
    val center = count / 2
    val historyNeeded = center + 1

    val bars = remember(amplitudes, active) {
        val source = amplitudes.takeLast(historyNeeded).reversed()
        List(count) { index ->
            val distFromCenter = kotlin.math.abs(index - center)
            if (source.isEmpty()) {
                if (active) 0.15f + ((distFromCenter % 3) * 0.05f) else 0.08f
            } else {
                val rawValue = source.getOrNull(distFromCenter) ?: 0.08f
                rawValue
            }
        }
    }
    
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bars.forEachIndexed { index, value ->
            val animatedHeight by animateFloatAsState(
                targetValue = value.coerceIn(0.08f, 1f),
                animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f),
                label = "stt_waveform_$index",
            )
            Box(
                modifier = Modifier
                    .size(width = 3.dp, height = (4.dp + 20.dp * animatedHeight))
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (active) 0.85f else 0.45f)),
            )
        }
    }
}

@Composable
private fun MinimalFileButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.height(80.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Compact file button for use inside grouped container (24dp inner radius for optical roundness)
@Composable
private fun MinimalFileButtonCompact(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = AppShapes.CardMedium,  // Optically round with 40dp outer container
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.height(72.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Grouped file button with custom shape for grouped appearance (same as floating toolbar)
@Composable
private fun MinimalFileButtonGrouped(
    icon: ImageVector,
    label: String,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // OLED-aware button color (same as floating toolbar's BigIconTextButton)
    val amoledMode by com.grexlabs.ai.ui.hooks.rememberAmoledDarkMode()
    val isDarkMode = com.grexlabs.ai.ui.theme.LocalDarkMode.current
    val isAmoled = amoledMode && isDarkMode
    val buttonColor = MaterialTheme.colorScheme.surfaceContainerHighest
    
    Surface(
        onClick = onClick,
        shape = shape,
        color = buttonColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// Grouped file button icon-only variant (no text label) for compact picker display
@Composable
private fun MinimalFileButtonGroupedIconOnly(
    icon: ImageVector,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // OLED-aware button color (same as floating toolbar's BigIconTextButton)
    val amoledMode by com.grexlabs.ai.ui.hooks.rememberAmoledDarkMode()
    val isDarkMode = com.grexlabs.ai.ui.theme.LocalDarkMode.current
    val isAmoled = amoledMode && isDarkMode
    val buttonColor = MaterialTheme.colorScheme.surfaceContainerHighest
    
    Surface(
        onClick = onClick,
        shape = shape,
        color = buttonColor,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Picker that lists the files of the bound (or default) workspace so the user can tag
 * them into the chat. Tagged files are attached to the message and the AI can read
 * them through the workspace tools.
 */
@Composable
private fun WorkspaceFilePickerSheet(
    onPick: (WorkspaceFileEntry) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val workspaceRepository = koinInject<WorkspaceRepository>()
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<WorkspaceFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var path by remember { mutableStateOf("") }

    LaunchedEffect(path) {
        loading = true
        entries = runCatching {
            val workspace = workspaceRepository.findByNameOrCreateDefault()
            if (workspace == null) {
                emptyList()
            } else {
                workspaceRepository.listFiles(
                    id = workspace.id,
                    area = me.rerere.workspace.WorkspaceStorageArea.FILES,
                    path = path,
                )
            }
        }.getOrDefault(emptyList())
        loading = false
    }

    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.chat_workspace_file_picker_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = path.ifBlank { "/workspace" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.chat_workspace_file_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(entries, key = { it.path }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (entry.isDirectory) {
                                        path = entry.path
                                    } else {
                                        onPick(entry)
                                    }
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) {
                                    Icons.Rounded.Folder
                                } else {
                                    Icons.Rounded.Description
                                },
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!entry.isDirectory) {
                                    Text(
                                        text = entry.path,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A plugin / skill / lorebook that the user tagged on the composer. Tags are shown as
 * chips with a remove (×) button and are applied when the message is sent - the
 * message text itself stays clean.
 */
internal data class ComposerTag(
    val id: String,
    val label: String,
    val kind: TagKind,
) {
    enum class TagKind { PLUGIN, SKILL, LOREBOOK }
}

@Composable
private fun ComposerTagRow(
    tags: List<ComposerTag>,
    onRemove: (ComposerTag) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        tags.forEach { tag ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = tag.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    IconButton(
                        onClick = { onRemove(tag) },
                        modifier = Modifier.size(22.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.chat_tag_remove),
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TagPickerSheet(
    title: String,
    entries: List<ComposerTag>,
    selectedIds: Set<String>,
    onToggle: (ComposerTag) -> Unit,
    onDismissRequest: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.7f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.chat_tag_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(entries, key = { it.id }) { entry ->
                        val selected = entry.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggle(entry) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = when (entry.kind) {
                                    ComposerTag.TagKind.PLUGIN -> Icons.Rounded.Extension
                                    ComposerTag.TagKind.SKILL -> Icons.Rounded.Category
                                    ComposerTag.TagKind.LOREBOOK -> Icons.Rounded.MenuBook
                                },
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalPickerItem(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        // Custom Row layout with less padding than ListItem (12dp vertical, 8dp horizontal)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                icon()
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

    }
}

private data class PendingImageCrop(
    val instanceId: String,
    val image: UIMessagePart.Image,
)

private data class IndexedAttachment<T : UIMessagePart>(
    val id: String,
    val part: T,
)

private fun UIMessagePart.attachmentUrl(): String? = when (this) {
    is UIMessagePart.Image -> url
    is UIMessagePart.Video -> url
    is UIMessagePart.Audio -> url
    is UIMessagePart.Document -> url
    else -> null
}

@Composable
private fun MediaFileInputRow(
    state: ChatInputState,
    onDelete: (Uri) -> Unit,
    onCropImage: (String, UIMessagePart.Image) -> Unit,
) {
    val images = remember(state.pendingAttachments) {
        state.pendingAttachments.mapNotNull { attachment ->
            (attachment.part as? UIMessagePart.Image)?.let { image ->
                IndexedAttachment(attachment.id, image)
            }
        }
    }
    val videos = remember(state.pendingAttachments) {
        state.pendingAttachments.mapNotNull { attachment ->
            (attachment.part as? UIMessagePart.Video)?.let { video ->
                IndexedAttachment(attachment.id, video)
            }
        }
    }
    val audios = remember(state.pendingAttachments) {
        state.pendingAttachments.mapNotNull { attachment ->
            (attachment.part as? UIMessagePart.Audio)?.let { audio ->
                IndexedAttachment(attachment.id, audio)
            }
        }
    }
    val documents = remember(state.pendingAttachments) {
        state.pendingAttachments.mapNotNull { attachment ->
            (attachment.part as? UIMessagePart.Document)?.let { document ->
                IndexedAttachment(attachment.id, document)
            }
        }
    }

    fun removePart(instanceId: String): Uri? {
        val removedPart = state.removeAttachment(instanceId) ?: return null
        val removedUrl = removedPart.attachmentUrl() ?: return null
        return if (state.messageContent.none { it.attachmentUrl() == removedUrl }) {
            removedUrl.toUri()
        } else {
            null
        }
    }

    LastChatComposerAttachmentRow {
        items(
            items = images,
            key = { attachment -> "image:${attachment.id}" }
        ) { attachment ->
            val image = attachment.part
            LastChatComposerImageAttachment(
                onClick = { onCropImage(attachment.id, image) },
                onRemove = { removePart(attachment.id)?.let(onDelete) },
                removeContentDescription = stringResource(R.string.delete),
            ) {
                AsyncImage(
                    model = image.url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        items(
            items = videos,
            key = { attachment -> "video:${attachment.id}" }
        ) { attachment ->
            LastChatComposerMediaAttachment(
                onRemove = { removePart(attachment.id)?.let(onDelete) },
            ) {
                LastChatComposerVideoIcon()
            }
        }
        items(
            items = audios,
            key = { attachment -> "audio:${attachment.id}" }
        ) { attachment ->
            LastChatComposerMediaAttachment(
                onRemove = { removePart(attachment.id)?.let(onDelete) },
            ) {
                LastChatComposerAudioIcon()
            }
        }
        items(
            items = documents,
            key = { attachment -> "document:${attachment.id}" }
        ) { attachment ->
            val document = attachment.part
            LastChatDocumentAttachmentTile(
                fileName = document.fileName,
                modifier = Modifier.size(60.dp),
                onRemove = {
                    removePart(attachment.id)?.let(onDelete)
                }
            )
        }
    }
}

@Composable
private fun ChatScrollToBottomButton(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val haptics = rememberPremiumHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 300f),
        label = "scroll_to_bottom_scale"
    )

    Surface(
        shape = CircleShape,
        color = blurredContainerColor(MaterialTheme.colorScheme.surfaceContainer),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .size(36.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .lastChatBlurEffect(MaterialTheme.colorScheme.surfaceContainer, CircleShape)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptics.perform(HapticPattern.Pop)
                    onClick()
                },
            )
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.chat_page_scroll_to_bottom),
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExpandButtonOverlay(
    isVisible: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = isVisible,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
        modifier = modifier
    ) {
        androidx.compose.material3.IconButton(
            onClick = onExpand,
            modifier = Modifier.size(36.dp)
        ) {
            androidx.compose.material3.Icon(
                imageVector = androidx.compose.material.icons.Icons.Rounded.Fullscreen,
                contentDescription = "Expand",
                modifier = Modifier.size(20.dp),
                tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun findDialogWindow(view: View): Window? {
    var current: Any? = view
    while (current != null) {
        if (current is DialogWindowProvider) {
            return current.window
        }
        current = (current as? View)?.parent
    }
    return null
}


private const val CREATE_IMAGE_TAG = "[Create image]"

/**
 * Detects a leading "/" command in the composer so the skills/lorebook popup can
 * be shown (ChatGPT style slash menu).
 */
internal fun detectSlashQuery(text: String): String? {
    if (!text.startsWith("/")) return null
    if (text.contains('\n')) return null
    val query = text.substring(1)
    if (query.contains(' ')) return null
    if (query.length > 32) return null
    return query
}

private fun replaceSlashQuery(state: ChatInputState, value: String) {
    state.textContent.setTextAndPlaceCursorAtEnd(value)
}

/**
 * Detects a trailing "@word" mention in the composer so the tools/plugins popup can
 * be shown (ChatGPT style). Returns the query text after "@", or null when the
 * composer is not currently mentioning anything.
 */
internal fun detectMentionQuery(text: String): String? {
    val index = text.lastIndexOf('@')
    if (index < 0) return null
    val before = text.substring(0, index)
    if (before.isNotEmpty() && !before.last().isWhitespace()) return null
    val query = text.substring(index + 1)
    if (query.contains('\n') || query.contains(' ') || query.length > 24) return null
    return query
}

private fun removeTrailingMention(state: ChatInputState) {
    val text = state.textContent.text.toString()
    val index = text.lastIndexOf('@')
    if (index < 0) return
    val before = text.substring(0, index)
    val after = text.substring(index + 1)
    if (after.contains('\n') || after.contains(' ') || after.length > 24) return
    state.textContent.setTextAndPlaceCursorAtEnd(before.trimEnd())
}

private fun replaceMentionWith(state: ChatInputState, name: String) {
    val text = state.textContent.text.toString()
    val index = text.lastIndexOf('@')
    if (index < 0) {
        state.textContent.setTextAndPlaceCursorAtEnd(text + "@$name ")
        return
    }
    val before = text.substring(0, index)
    state.textContent.setTextAndPlaceCursorAtEnd("$before@$name ")
}

/**
 * Live dictation banner: animated waveform + the recognized text so far.
 */
@Composable
private fun DictationIndicator(
    partialText: String,
    modifier: Modifier = Modifier,
) {
    // Purely visual: animated waveform + status text. Stopping is done with the
    // pause button of the composer itself.
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition()
    val bars = List(5) { index ->
        infiniteTransition.animateFloat(
            initialValue = 0.25f,
            targetValue = 0.4f + 0.6f * ((index % 3) / 3f),
            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                animation = androidx.compose.animation.core.tween(
                    durationMillis = 380 + index * 110,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing,
                ),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
            ),
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.height(18.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                bars.forEach { bar ->
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .fillMaxHeight(bar.value)
                            .clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSecondaryContainer)
                    )
                }
            }
            Text(
                // Only the animation + a short status; the recognized words are typed
                // straight into the message box.
                text = stringResource(R.string.chat_dictation_listening),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

        }
    }
}

@Composable
private fun SlashCommandPopup(
    query: String,
    settings: Settings,
    onPick: (String) -> Unit,
    onTag: (ComposerTag) -> Unit,
) {
    val skills = remember(settings.skills, query) {
        settings.skills
            .filter {
                query.isBlank() ||
                    it.name.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true)
            }
            .take(6)
    }
    val lorebooks = remember(settings.lorebooks, query) {
        settings.lorebooks
            .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }
            .take(6)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            // Create a new skill straight from the "/" menu.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPick("/skill-creator ") }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.chat_slash_create_skill),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (skills.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.minimal_input_skills),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                skills.forEach { skill ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTag(ComposerTag("skill:${skill.id}", skill.name, ComposerTag.TagKind.SKILL)) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = skill.icon?.let { ModeIcons.getIcon(it) } ?: Icons.Rounded.Category,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp),
                        ) {
                            Text(text = skill.name, style = MaterialTheme.typography.bodyMedium)
                            skill.description.takeIf { it.isNotBlank() }?.let { description ->
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (lorebooks.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.minimal_input_lorebooks),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                lorebooks.forEach { lorebook ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTag(ComposerTag("lorebook:${lorebook.id}", lorebook.name, ComposerTag.TagKind.LOREBOOK)) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MenuBook,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(text = lorebook.name, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MentionPopup(
    query: String,
    settings: Settings,
    assistant: Assistant,
    onCreateImage: () -> Unit,
    onPickPlugin: (String) -> Unit,
    onPickSkill: (LocalToolOption) -> Unit,
) {
    // Plugins (MCP servers): show whether they are currently enabled.
    val plugins = remember(settings.mcpServers, query) {
        settings.mcpServers
            .map { it.commonOptions.name.ifBlank { "MCP" } to it.commonOptions.enable }
            .filter { query.isBlank() || it.first.contains(query, ignoreCase = true) }
            .take(6)
    }
    // Skills (assistant local tools): only the ones that are currently off, so the
    // user can switch them on straight from the composer.
    val skills = remember(assistant.localTools, query) {
        mentionableSkills
            .filter { option -> assistant.localTools.none { it == option } }
            .filter { option ->
                query.isBlank() || skillDisplayName(option).contains(query, ignoreCase = true)
            }
            .take(6)
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            Text(
                text = stringResource(R.string.chat_input_mention_tools_header),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onCreateImage()
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.chat_input_create_image_tag),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (skills.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.chat_input_mention_skills_header),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                skills.forEach { skill ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPickSkill(skill)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = skillDisplayName(skill),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = stringResource(R.string.chat_input_mention_skill_off),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            if (plugins.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.chat_input_mention_plugins_header),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                plugins.forEach { (plugin, pluginEnabled) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onPickPlugin(plugin)
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Extension,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = plugin,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (!pluginEnabled) {
                            Text(
                                text = stringResource(R.string.chat_input_mention_skill_off),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Skills that can be tagged from the composer. Picking a skill that is currently off
 * switches it on for the assistant straight away.
 */
private val mentionableSkills = listOf(
    LocalToolOption.ImageGeneration,
    LocalToolOption.TextToImage,
    LocalToolOption.ImageToImage,
    LocalToolOption.AskUser,
    LocalToolOption.JavascriptEngine,
    LocalToolOption.SkillMaker,
    LocalToolOption.ChatFiles,
)

private fun skillDisplayName(option: LocalToolOption): String = when (option) {
    LocalToolOption.ImageGeneration -> "Image Generation"
    LocalToolOption.TextToImage -> "Text to Image"
    LocalToolOption.ImageToImage -> "Image to Image"
    LocalToolOption.AskUser -> "Ask User"
    LocalToolOption.Notifications -> "Notifications"
    LocalToolOption.Tts -> "Text to Speech"
    LocalToolOption.JavascriptEngine -> "JavaScript"
    LocalToolOption.SkillMaker -> "Skill Maker"
    LocalToolOption.ChatFiles -> "Files"
    LocalToolOption.PythonEngine -> "Python"
    else -> option::class.simpleName ?: "Tool"
}

/**
 * The questionnaire action button is unfilled (outline) until the current question has an
 * answer, then it switches to the filled primary action.
 */
@Composable
private fun questionnaireActionColor(
    action: LastChatComposerAction,
    answered: Boolean,
): Color? = when (action) {
    LastChatComposerAction.QuestionnaireNext,
    LastChatComposerAction.QuestionnaireSubmit -> if (answered) {
        // Filled with the same accent as the composer/message box.
        MaterialTheme.colorScheme.primary
    } else {
        // Unfilled: only the ring and a muted icon.
        Color.Transparent
    }

    else -> null
}

@Composable
private fun questionnaireActionBorder(
    action: LastChatComposerAction,
    answered: Boolean,
): androidx.compose.foundation.BorderStroke? = when (action) {
    LastChatComposerAction.QuestionnaireNext,
    LastChatComposerAction.QuestionnaireSubmit -> if (answered) {
        null
    } else {
        androidx.compose.foundation.BorderStroke(
            1.5.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.9f),
        )
    }

    else -> null
}
