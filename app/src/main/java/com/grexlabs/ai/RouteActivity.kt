package com.grexlabs.ai

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import me.rerere.highlight.Highlighter
import me.rerere.highlight.LocalHighlighter
import me.rerere.ui.webview.WebViewContentCache
import okhttp3.OkHttpClient
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject
import kotlin.uuid.Uuid
import com.grexlabs.ai.BuildConfig
import com.grexlabs.ai.R
import com.grexlabs.ai.data.datastore.SettingsStore
import com.grexlabs.ai.data.db.DatabaseMigrationTracker
import com.grexlabs.ai.data.db.MigrationState
import com.grexlabs.ai.data.event.AppEvent
import com.grexlabs.ai.data.event.AppEventBus
import com.grexlabs.ai.data.model.Conversation
import com.grexlabs.ai.data.repository.ConversationRepository
import com.grexlabs.ai.data.repository.MediaCreationRepository
import com.grexlabs.ai.service.MediaCreationForegroundService
import com.grexlabs.ai.service.workspace.WorkspaceEnvironmentManager
import com.grexlabs.ai.share.ResolvedSharePayload
import com.grexlabs.ai.share.readResolvedSharePayload
import com.grexlabs.ai.navigation.CHAT_ROUTE_TARGET_KEY
import com.grexlabs.ai.navigation.ChatRouteTarget
import com.grexlabs.ai.ui.activity.QuickAskContinuationData
import com.grexlabs.ai.ui.activity.readQuickAskContinuationData
import com.grexlabs.ai.ui.activity.seedQuickAskChat
import com.grexlabs.ai.ui.activity.SafeModeActivity
import com.grexlabs.ai.ui.components.ui.AppToasterHost
import com.grexlabs.ai.ui.components.ui.TTSController
import com.grexlabs.ai.ui.components.ui.rememberAppToasterState
import com.grexlabs.ai.ui.context.LocalAnimatedVisibilityScope
import com.grexlabs.ai.ui.context.LocalASRState
import com.grexlabs.ai.ui.context.LocalNavController
import com.grexlabs.ai.ui.context.LocalSettings
import com.grexlabs.ai.ui.context.LocalSharedTransitionScope
import com.grexlabs.ai.ui.context.LocalSTTState
import com.grexlabs.ai.ui.context.LocalToaster
import com.grexlabs.ai.ui.context.LocalTTSState
import com.grexlabs.ai.ui.hooks.readBooleanPreference
import com.grexlabs.ai.ui.hooks.readStringPreference
import com.grexlabs.ai.ui.hooks.rememberCustomAsrState
import com.grexlabs.ai.ui.hooks.rememberCustomSttState
import com.grexlabs.ai.ui.hooks.rememberCustomTtsState
import com.grexlabs.ai.ui.motion.LocalMotionPolicy
import com.grexlabs.ai.ui.motion.lateralEnterTransition
import com.grexlabs.ai.ui.motion.lateralExitTransition
import com.grexlabs.ai.ui.motion.rememberSystemMotionPolicy
import com.grexlabs.ai.ui.motion.rootEnterTransition
import com.grexlabs.ai.ui.motion.rootExitTransition
import com.grexlabs.ai.ui.motion.rootPopEnterTransition
import com.grexlabs.ai.ui.motion.rootPopExitTransition
import com.grexlabs.ai.ui.pages.assistant.AssistantPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantBasicPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantDetailPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantExtensionsPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantLocalToolPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantMcpPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantMemoryPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantPromptPage
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantRequestPage
import com.grexlabs.ai.ui.pages.backup.BackupPage
import com.grexlabs.ai.ui.pages.backup.BackupTab
import com.grexlabs.ai.ui.pages.chat.ChatPage
import com.grexlabs.ai.ui.pages.chat.ChatSessionDraftStore
import com.grexlabs.ai.ui.pages.debug.DebugPage
import com.grexlabs.ai.ui.pages.developer.DeveloperPage
import com.grexlabs.ai.ui.pages.extensions.ExtensionsPage
import com.grexlabs.ai.ui.pages.extensions.PromptPage
import com.grexlabs.ai.ui.pages.extensions.QuickMessagesPage
import com.grexlabs.ai.ui.pages.extensions.skills.SkillDetailPage
import com.grexlabs.ai.ui.pages.extensions.skills.SkillsPage
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceDetailPage
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceFileEditorPage
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspacePage
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceSshEditorPage
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceTerminalPage
import com.grexlabs.ai.ui.pages.favorite.FavoritePage
import com.grexlabs.ai.ui.pages.history.HistoryPage
import com.grexlabs.ai.ui.pages.imggen.ImageGenPage
import com.grexlabs.ai.ui.pages.log.LogPage
import com.grexlabs.ai.ui.pages.mediacreation.MediaCreationPage
import com.grexlabs.ai.ui.pages.mediacreation.MediaCreationSessionsPage
import com.grexlabs.ai.ui.pages.memory.MemoryFilePage
import com.grexlabs.ai.ui.pages.menu.MenuPage
import com.grexlabs.ai.ui.pages.onboarding.OnboardingPage
import com.grexlabs.ai.ui.pages.quickstart.QuickStartPage
import com.grexlabs.ai.ui.pages.search.SearchPage
import com.grexlabs.ai.ui.pages.setting.AdaptiveSettingsScaffold
import com.grexlabs.ai.ui.pages.setting.ProvidersTab
import com.grexlabs.ai.ui.pages.setting.SettingAboutPage
import com.grexlabs.ai.ui.pages.setting.SettingAndroidIntegrationPage
import com.grexlabs.ai.ui.pages.setting.SettingChatStoragePage
import com.grexlabs.ai.ui.pages.setting.SettingDisplayPage
import com.grexlabs.ai.ui.pages.setting.SettingDonatePage
import com.grexlabs.ai.ui.pages.setting.SettingFilesPage
import com.grexlabs.ai.ui.pages.setting.SettingFontsPage
import com.grexlabs.ai.ui.pages.setting.SettingLorebookDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingLorebooksPage
import com.grexlabs.ai.ui.pages.setting.SettingMcpDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingMcpPage
import com.grexlabs.ai.ui.pages.setting.SettingMediaPage
import com.grexlabs.ai.ui.pages.setting.SettingMediaProviderDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingModelPage
import com.grexlabs.ai.ui.pages.setting.SettingPage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesGeneralPage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesNetworkPage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesNotificationPage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesPage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesThemePage
import com.grexlabs.ai.ui.pages.setting.SettingPreferencesUIPage
import com.grexlabs.ai.ui.pages.setting.SettingPromptInjectionsPage
import com.grexlabs.ai.ui.pages.setting.SettingProviderDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingProviderPage
import com.grexlabs.ai.ui.pages.setting.SettingRpOptimizationsPage
import com.grexlabs.ai.ui.pages.setting.SettingSearchDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingSkillsPage
import com.grexlabs.ai.ui.pages.setting.SettingSpeechPage
import com.grexlabs.ai.ui.pages.setting.SettingThemePage
import com.grexlabs.ai.ui.pages.setting.SettingTTSProviderDetailPage
import com.grexlabs.ai.ui.pages.setting.SettingUICustomizationPage
import com.grexlabs.ai.ui.pages.setting.SettingWebPage
import com.grexlabs.ai.ui.pages.setting.SettingsDestination
import com.grexlabs.ai.ui.pages.setting.locallm.SettingLocalLlmPage
import com.grexlabs.ai.ui.pages.share.handler.ShareHandlerPage
import com.grexlabs.ai.ui.pages.stats.StatsPage
import com.grexlabs.ai.ui.pages.translator.TranslatorPage
import com.grexlabs.ai.ui.pages.webview.WebViewPage
import com.grexlabs.ai.ui.theme.RikkahubTheme
import com.grexlabs.ai.utils.CrashHandler
import com.grexlabs.ai.utils.base64Encode
import com.grexlabs.ai.utils.navigateToChatPage
import com.grexlabs.ai.utils.openUsageAccessSettings
import me.rerere.workspace.WorkspaceStorageArea

private const val TAG = "RouteActivity"
private const val ACTION_TRANSLATE = "com.grexlabs.ai.action.TRANSLATE"
private const val ACTION_MEDIA_CREATION = "com.grexlabs.ai.action.MEDIA_CREATION"

/** 打开指定会话的聊天页 */
fun conversationIntent(context: Context, conversationId: String): Intent =
    Intent(context, RouteActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(RouteActivity.EXTRA_CONVERSATION_ID, conversationId)
    }

private fun String?.toUuidOrNull(): Uuid? =
    this?.let { raw -> runCatching { Uuid.parse(raw) }.getOrNull() }

private fun determineInitialChatScreen(
    defaultScreen: Screen.Chat,
    deepLinkedConversationId: String?,
): Screen.Chat {
    return when {
        !deepLinkedConversationId.isNullOrBlank() -> Screen.Chat(id = deepLinkedConversationId)
        else -> defaultScreen
    }
}

private fun isSettingsPaneRoute(route: String?): Boolean {
    return route != null && (
        route.contains("Setting") ||
            route.contains("Assistant") ||
            route.contains("Backup") ||
            route.contains("Workspace")
        )
}

private fun Screen.Chat.toChatRouteTarget(): ChatRouteTarget {
    return ChatRouteTarget(
        id = id,
        text = text,
        files = files,
        searchQuery = searchQuery,
        persistenceMode = persistenceMode,
        focusLatestMessageKey = focusLatestMessageKey,
    )
}

class RouteActivity : ComponentActivity() {
    private val highlighter by inject<Highlighter>()
    private val okHttpClient by inject<OkHttpClient>()
    private val settingsStore by inject<SettingsStore>()
    private val conversationRepo by inject<ConversationRepository>()
    private val mediaCreationRepository by inject<MediaCreationRepository>()
    private val workspaceEnvironmentManager by inject<WorkspaceEnvironmentManager>()
    private var navStack: NavHostController? = null
    private var pendingTextSelection by mutableStateOf<QuickAskContinuationData?>(null)
    private var pendingShareIntent by mutableStateOf<ResolvedSharePayload?>(null)
    private var pendingConversationId by mutableStateOf<String?>(null)
    private var pendingDestination by mutableStateOf<Screen?>(null)
    private var initialChatScreen by mutableStateOf<Screen.Chat?>(null)

    // Volume key listener registry — last registered handler wins
    internal val volumeKeyListeners = mutableListOf<(isVolumeUp: Boolean) -> Boolean>()

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isVolumeUp = when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> true
                KeyEvent.KEYCODE_VOLUME_DOWN -> false
                else -> return super.dispatchKeyEvent(event)
            }
            if (volumeKeyListeners.lastOrNull()?.invoke(isVolumeUp) == true) return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            enableEdgeToEdge()
            WindowCompat.setDecorFitsSystemWindows(window, false)
            disableNavigationBarContrast()
            super.onCreate(savedInstanceState)
            if (CrashHandler.hasCrashed(this)) {
                startActivity(Intent(this, SafeModeActivity::class.java))
                finish()
                return
            }
            // Pre-install the tiny Linux rootfs so workspace tools work for every chat.
            runCatching { workspaceEnvironmentManager.ensureDefaultWorkspaceRootfs() }

            val intentAssistantId = intent?.getStringExtra(EXTRA_ASSISTANT_ID)
            val intentConversationId = intent?.getStringExtra(EXTRA_CONVERSATION_ID)
            pendingTextSelection = intent?.readQuickAskContinuationData()
            pendingShareIntent = intent?.readResolvedSharePayload()
            when (intent?.action) {
                ACTION_TRANSLATE -> pendingDestination = Screen.Translator
                ACTION_MEDIA_CREATION -> openNewMediaCreation()
                else -> intent.getStringExtra(MediaCreationForegroundService.EXTRA_MEDIA_SESSION_ID)
                    ?.let { sessionId ->
                        runCatching { Uuid.parse(sessionId) }.getOrNull()?.let {
                            pendingDestination = Screen.MediaCreation(it.toString())
                        }
                    }
            }
            lifecycleScope.launch {
                // A conversation hand-off from the assistant overlay must select its
                // character before ChatVM initializes.
                if (!intentConversationId.isNullOrBlank()) {
                    intentAssistantId.toUuidOrNull()?.let { assistantId ->
                        settingsStore.selectAssistant(assistantId)
                    }
                }
                initialChatScreen = determineInitialChatScreen(
                    defaultScreen = defaultStartScreen(),
                    deepLinkedConversationId = intentConversationId,
                )
            }

            setContent {
                val navStack = rememberNavController()
                this.navStack = navStack
                RikkahubTheme {
                    setSingletonImageLoaderFactory { context ->
                        ImageLoader.Builder(context)
                            .crossfade(true)
                            .components {
                                add(
                                    OkHttpNetworkFetcherFactory(
                                        callFactory = { okHttpClient },
                                        cacheStrategy = { CacheControlCacheStrategy() },
                                    )
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                                    add(AnimatedImageDecoder.Factory())
                                } else {
                                    add(GifDecoder.Factory())
                                }
                                add(SvgDecoder.Factory(scaleToDensity = true))
                            }
                            .build()
                    }
                    val startScreen = initialChatScreen
                    if (startScreen == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    } else {
                        ShareHandler(navStack)
                        TextSelectionHandler(navStack)
                        NotificationHandler(navStack)
                        DeferredNavigationHandler(navStack)
                        AppRoutes(navStack, startScreen)
                    }
                }
            }

            // Handle assistant shortcut - navigate directly by waiting for navStack to be ready
            if (intentAssistantId != null && intentConversationId.isNullOrBlank()) {
                lifecycleScope.launch {
                    while (navStack == null) {
                        delay(50)
                    }
                    try {
                        val assistantId = Uuid.parse(intentAssistantId)
                        settingsStore.selectAssistant(assistantId)
                        navStack?.let { navigateToChatPage(it, chatId = Uuid.random()) }
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e(TAG, "Fatal error in RouteActivity.onCreate", e)
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            ChatSessionDraftStore.clear()
        }
        super.onDestroy()
    }

    private fun disableNavigationBarContrast() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
    }

    private fun defaultStartScreen(): Screen.Chat {
        return Screen.Chat(
            id = if (readBooleanPreference("create_new_conversation_on_start", true)) {
                Uuid.random().toString()
            } else {
                readStringPreference(
                    "lastConversationId",
                    Uuid.random().toString()
                ) ?: Uuid.random().toString()
            }
        )
    }

    // 快捷方式没有指定会话，打开一个空的媒体创作会话
    private fun openNewMediaCreation() {
        lifecycleScope.launch {
            val destination = Screen.MediaCreation(mediaCreationRepository.newSession().id.toString())
            pendingDestination = destination
        }
    }

    private fun navigateToIncomingConversation(conversationIdText: String) {
        conversationIdText.toUuidOrNull()?.let { conversationId ->
            val controller = navStack
            if (controller == null || initialChatScreen == null) {
                // A NavHostController is created before AppRoutes installs its graph. An
                // incoming intent in that window would make navigate() throw, so defer it
                // until NotificationHandler is composed with the real chat NavHost.
                pendingConversationId = conversationId.toString()
            } else {
                navigateToChatPage(controller, chatId = conversationId)
            }
        }
    }

    @Composable
    private fun ShareHandler(navBackStack: NavHostController) {
        val shareData = pendingShareIntent
        LaunchedEffect(navBackStack, shareData) {
            val currentShareData = shareData ?: return@LaunchedEffect
            pendingShareIntent = null
            runCatching {
                navBackStack.navigate(
                    Screen.ShareHandler(
                        text = currentShareData.text,
                        files = currentShareData.attachmentUris()
                    )
                )
            }.onFailure { throwable ->
                android.util.Log.e(TAG, "Share navigation failed", throwable)
            }
        }
    }

    @Composable
    private fun NotificationHandler(navBackStack: NavHostController) {
        val conversationIdStr = pendingConversationId
        LaunchedEffect(conversationIdStr) {
            if (conversationIdStr != null) {
                pendingConversationId = null
                runCatching { Uuid.parse(conversationIdStr) }
                    .getOrNull()
                    ?.let { conversationId ->
                        navigateToChatPage(navBackStack, chatId = conversationId)
                    }
            }
        }
    }

    @Composable
    private fun DeferredNavigationHandler(navBackStack: NavHostController) {
        val destination = pendingDestination
        LaunchedEffect(destination) {
            if (destination != null) {
                pendingDestination = null
                runCatching {
                    navBackStack.navigate(destination)
                }.onFailure { throwable ->
                    android.util.Log.e(TAG, "Deferred navigation failed", throwable)
                }
            }
        }
    }

    @Composable
    private fun TextSelectionHandler(navBackStack: NavHostController) {
        val data = pendingTextSelection
        val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()

        LaunchedEffect(data) {
            if (data != null) {
                pendingTextSelection = null
                try {
                    val assistantId = data.assistantId?.takeIf { it.isNotBlank() }?.let {
                        try {
                            Uuid.parse(it)
                        } catch (e: Exception) {
                            null
                        }
                    } ?: settings.assistantId

                    settingsStore.selectAssistant(assistantId)

                    val existingConvos = conversationRepo.getRecentConversations(assistantId, limit = 1)
                    val seed = seedQuickAskChat(
                        data = data,
                        existingConversation = existingConvos.firstOrNull(),
                        introNodes = emptyList(),
                    )
                    val conversationId = seed.reuseConversationId ?: Uuid.random()
                    if (seed.messageNodes.isNotEmpty()) {
                        val base = existingConvos.firstOrNull()?.takeIf { it.id == conversationId }
                        if (base != null) {
                            conversationRepo.updateConversation(
                                base.copy(
                                    assistantId = assistantId,
                                    messageNodes = seed.messageNodes,
                                )
                            )
                        } else {
                            conversationRepo.insertConversation(
                                Conversation.ofId(
                                    id = conversationId,
                                    assistantId = assistantId,
                                    messages = seed.messageNodes,
                                    newConversation = true,
                                )
                            )
                        }
                    }
                    navigateToChatPage(navBackStack, chatId = conversationId)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        android.util.Log.d(TAG, "onNewIntent called")
        val conversationIdText = intent.getStringExtra(EXTRA_CONVERSATION_ID)
        val assistantIdText = intent.getStringExtra(EXTRA_ASSISTANT_ID)
        android.util.Log.d(TAG, "Intent extras: conversationId=$conversationIdText, assistantId=$assistantIdText")
        pendingShareIntent = intent.readResolvedSharePayload()
        pendingTextSelection = intent.readQuickAskContinuationData() ?: pendingTextSelection

        when (intent.action) {
            ACTION_TRANSLATE -> {
                pendingDestination = Screen.Translator
                return
            }
            ACTION_MEDIA_CREATION -> {
                openNewMediaCreation()
                return
            }
        }
        intent.getStringExtra(MediaCreationForegroundService.EXTRA_MEDIA_SESSION_ID)
            ?.let { sessionId ->
                runCatching { Uuid.parse(sessionId) }.getOrNull()?.let {
                    pendingDestination = Screen.MediaCreation(it.toString())
                    return
                }
            }

        // Overlay hand-offs include both IDs. Select the character first, then navigate so a
        // cold/recreated ChatService state cannot fall back to the previous character.
        if (!conversationIdText.isNullOrBlank() && !assistantIdText.isNullOrBlank()) {
            lifecycleScope.launch {
                assistantIdText.toUuidOrNull()?.let { assistantId ->
                    settingsStore.selectAssistant(assistantId)
                }
                navigateToIncomingConversation(conversationIdText)
            }
            return
        }

        // Navigate to the chat screen if a conversation ID is provided.
        conversationIdText?.let { text ->
            android.util.Log.d(TAG, "Navigating to conversation: $text")
            navigateToIncomingConversation(text)
        }

        // Handle assistant shortcut - navigate directly instead of using state
        assistantIdText?.let { assistantIdStr ->
            android.util.Log.d(TAG, "Handling assistant shortcut directly: $assistantIdStr")
            lifecycleScope.launch {
                try {
                    val assistantId = Uuid.parse(assistantIdStr)
                    settingsStore.selectAssistant(assistantId)
                    navStack?.let { navigateToChatPage(it, chatId = Uuid.random()) }
                } catch (e: Exception) {
                    android.util.Log.e(TAG, "Error handling assistant shortcut", e)
                    e.printStackTrace()
                }
            }
        }
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversationId"
        const val EXTRA_ASSISTANT_ID = "assistantId"
    }

    @Composable
    fun AppRoutes(navBackStack: NavHostController, startDestination: Screen.Chat) {
        val toastState = rememberAppToasterState()
        val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle()
        val tts = rememberCustomTtsState()
        val stt = rememberCustomSttState()
        val asr = rememberCustomAsrState()
        val motionPolicy = rememberSystemMotionPolicy()
        val eventBus = koinInject<AppEventBus>()
        LaunchedEffect(tts) {
            eventBus.events.collect { event ->
                when (event) {
                    is AppEvent.Speak -> tts.speak(event.text)
                    is AppEvent.OpenUsageAccessSettings -> this@RouteActivity.openUsageAccessSettings()
                    is AppEvent.ChatGenerationUpdate -> Unit // 由 ChatNotificationManager 消费
                    is AppEvent.ChatGenerationEnded -> Unit // 由 ChatNotificationManager 消费
                }
            }
        }
        val migrationState by DatabaseMigrationTracker.state.collectAsStateWithLifecycle()

        SharedTransitionLayout {
            CompositionLocalProvider(
                LocalNavController provides navBackStack,
                LocalSharedTransitionScope provides this,
                LocalSettings provides settings,
                LocalHighlighter provides highlighter,
                LocalMotionPolicy provides motionPolicy,
                LocalToaster provides toastState,
                LocalTTSState provides tts,
                LocalSTTState provides stt,
                LocalASRState provides asr,
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    TTSController()
                    val shouldShowSetup = !settings.init && !settings.setupCompleted
                    // While the settings are still loading we already show the welcome
                    // screen, so the chat screen never flashes before it.
                    val actualStartDestination: Screen = if (settings.init || shouldShowSetup) {
                        Screen.Setup
                    } else {
                        startDestination
                    }
                    LaunchedEffect(settings.init, settings.setupCompleted) {
                        if (!settings.init && settings.setupCompleted) {
                            navBackStack.navigate(startDestination) {
                                popUpTo(Screen.Setup) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                    val windowSize = currentWindowDpSize()
                    val useWideSettingsLayout = windowSize.width >= 840.dp && windowSize.height >= 600.dp
                    NavHost(
                        modifier = Modifier
                            .fillMaxSize()
                            .semantics { testTagsAsResourceId = true }
                            .background(MaterialTheme.colorScheme.background),
                        startDestination = actualStartDestination,
                        navController = navBackStack,
                        enterTransition = {
                            if (
                                useWideSettingsLayout &&
                                isSettingsPaneRoute(initialState.destination.route) &&
                                isSettingsPaneRoute(targetState.destination.route)
                            ) {
                                EnterTransition.None
                            } else {
                                rootEnterTransition(motionPolicy)
                            }
                        },
                        exitTransition = {
                            if (
                                useWideSettingsLayout &&
                                isSettingsPaneRoute(initialState.destination.route) &&
                                isSettingsPaneRoute(targetState.destination.route)
                            ) {
                                ExitTransition.None
                            } else {
                                rootExitTransition(motionPolicy)
                            }
                        },
                        popEnterTransition = {
                            if (
                                useWideSettingsLayout &&
                                isSettingsPaneRoute(initialState.destination.route) &&
                                isSettingsPaneRoute(targetState.destination.route)
                            ) {
                                EnterTransition.None
                            } else {
                                rootPopEnterTransition(motionPolicy)
                            }
                        },
                        popExitTransition = {
                            if (
                                useWideSettingsLayout &&
                                isSettingsPaneRoute(initialState.destination.route) &&
                                isSettingsPaneRoute(targetState.destination.route)
                            ) {
                                ExitTransition.None
                            } else {
                                rootPopExitTransition(motionPolicy)
                            }
                        }
                    ) {
                        composable<Screen.Chat> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.Chat>()
                            val initialChatTarget = route.toChatRouteTarget()
                            val activeChatTarget by backStackEntry.savedStateHandle
                                .getStateFlow(CHAT_ROUTE_TARGET_KEY, initialChatTarget)
                                .collectAsStateWithLifecycle()
                            ChatPage(
                                target = activeChatTarget,
                            )
                        }

                        composable<Screen.ShareHandler> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.ShareHandler>()
                            ShareHandlerPage(
                                text = route.text,
                                files = route.files
                            )
                        }

                        composable<Screen.Setup> {
                            OnboardingPage()
                        }

                        composable<Screen.History> {
                            HistoryPage()
                        }

                        composable<Screen.Favorite> {
                            FavoritePage()
                        }

                        // All assistant-related routes share the same AnimatedVisibilityScope
                        // for seamless hero animations across all screens
                        composable<Screen.Assistant> {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this@composable) {
                                AdaptiveSettingsScaffold(selected = SettingsDestination.Assistants) {
                                    AssistantPage()
                                }
                            }
                        }

                        composable<Screen.AssistantDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantDetail>()
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this@composable) {
                                AdaptiveSettingsScaffold(selected = SettingsDestination.Assistants) {
                                    AssistantDetailPage(
                                        id = route.id,
                                        startRoute = route.startRoute,
                                        initialMemoryTab = route.initialMemoryTab,
                                        scrollToMemoryId = route.scrollToMemoryId
                                    )
                                }
                            }
                        }

                        composable<Screen.AssistantBasic> {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this@composable) {
                                val route = it.toRoute<Screen.AssistantBasic>()
                                AssistantBasicPage(route.id)
                            }
                        }

                        composable<Screen.AssistantPrompt> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantPrompt>()
                            AssistantPromptPage(route.id)
                        }

                        composable<Screen.AssistantMemory> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantMemory>()
                            AssistantMemoryPage(route.id)
                        }

                        composable<Screen.MemoryFile> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.MemoryFile>()
                            MemoryFilePage(memoryId = route.memoryId, path = route.path)
                        }

                        composable<Screen.AssistantRequest> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantRequest>()
                            AssistantRequestPage(route.id)
                        }

                        composable<Screen.AssistantMcp> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantMcp>()
                            AssistantMcpPage(route.id)
                        }

                        composable<Screen.AssistantLocalTool> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantLocalTool>()
                            AssistantLocalToolPage(route.id)
                        }

                        composable<Screen.AssistantInjections> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.AssistantInjections>()
                            AssistantExtensionsPage(route.id)
                        }

                        composable<Screen.Menu> {
                            MenuPage()
                        }

                        composable<Screen.Setting> {
                            AdaptiveSettingsScaffold(
                                selected = SettingsDestination.Display,
                                compactContent = { SettingPage() },
                            ) {
                                SettingDisplayPage()
                            }
                        }

                        composable<Screen.Backup> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.Backup>()
                            val initialTab = BackupTab.fromRoute(route.tab)
                            AdaptiveSettingsScaffold(
                                selected = when (initialTab) {
                                    BackupTab.WebDav -> SettingsDestination.BackupWebDav
                                    BackupTab.Local -> SettingsDestination.BackupLocal
                                }
                            ) {
                                BackupPage(initialTab = initialTab)
                            }
                        }

                        composable<Screen.BackupWebDav> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.BackupWebDav) {
                                BackupPage(initialTab = BackupTab.WebDav)
                            }
                        }

                        composable<Screen.BackupLocal> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.BackupLocal) {
                                BackupPage(initialTab = BackupTab.Local)
                            }
                        }

                        composable<Screen.SettingLocalLlm> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Providers) {
                                SettingLocalLlmPage()
                            }
                        }

                        composable<Screen.ImageGen> {
                            ImageGenPage()
                        }

                        composable<Screen.WebView> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.WebView>()
                            val content = if (route.contentId.isNotEmpty()) {
                                WebViewContentCache.load(cacheDir, route.contentId)
                                    ?.base64Encode()
                                    ?: route.content
                            } else {
                                route.content
                            }
                            WebViewPage(route.url, content)
                        }

                        composable<Screen.SettingDisplay> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Display) {
                                SettingDisplayPage()
                            }
                        }

                        composable<Screen.SettingProvider>(
                            enterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    initialState.destination.route?.contains("SettingSearch") == true ||
                                    initialState.destination.route?.contains("SettingTTS") == true
                                ) {
                                    lateralEnterTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            exitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    targetState.destination.route?.contains("SettingSearch") == true ||
                                    targetState.destination.route?.contains("SettingTTS") == true
                                ) {
                                    lateralExitTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popEnterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    initialState.destination.route?.contains("SettingSearch") == true ||
                                    initialState.destination.route?.contains("SettingTTS") == true
                                ) {
                                    lateralEnterTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popExitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    targetState.destination.route?.contains("SettingSearch") == true ||
                                    targetState.destination.route?.contains("SettingTTS") == true
                                ) {
                                    lateralExitTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            }
                        ) {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.ProviderModels) {
                                SettingProviderPage()
                            }
                        }

                        composable<Screen.SettingProviderDetail> {
                            val route = it.toRoute<Screen.SettingProviderDetail>()
                            val id = Uuid.parse(route.providerId)
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Providers) {
                                SettingProviderDetailPage(id = id)
                            }
                        }

                        composable<Screen.SettingTTSProviderDetail> {
                            val route = it.toRoute<Screen.SettingTTSProviderDetail>()
                            val id = Uuid.parse(route.providerId)
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Tts) {
                                SettingTTSProviderDetailPage(id = id)
                            }
                        }

                        composable<Screen.SettingModels> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Models) {
                                SettingModelPage()
                            }
                        }

                        composable<Screen.SettingAbout> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.About) {
                                SettingAboutPage()
                            }
                        }

                        composable<Screen.SettingChatStorage> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.ChatStorage) {
                                SettingChatStoragePage()
                            }
                        }

                        composable<Screen.SettingSearch>(
                            enterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingProvider") == true) {
                                    lateralEnterTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else if (initialState.destination.route?.contains("SettingTTS") == true) {
                                    lateralEnterTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            exitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingProvider") == true) {
                                    lateralExitTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else if (targetState.destination.route?.contains("SettingTTS") == true) {
                                    lateralExitTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popEnterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingProvider") == true) {
                                    lateralEnterTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else if (initialState.destination.route?.contains("SettingTTS") == true) {
                                    lateralEnterTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popExitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingProvider") == true) {
                                    lateralExitTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else if (targetState.destination.route?.contains("SettingTTS") == true) {
                                    lateralExitTransition(offset = { -it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            }
                        ) {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Search) {
                                SettingProviderPage(initialTab = ProvidersTab.Search)
                            }
                        }

                        composable<Screen.SettingTTS>(
                            enterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    initialState.destination.route?.contains("SettingProvider") == true ||
                                    initialState.destination.route?.contains("SettingSearch") == true
                                ) {
                                    lateralEnterTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            exitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    targetState.destination.route?.contains("SettingProvider") == true ||
                                    targetState.destination.route?.contains("SettingSearch") == true
                                ) {
                                    lateralExitTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popEnterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    initialState.destination.route?.contains("SettingProvider") == true ||
                                    initialState.destination.route?.contains("SettingSearch") == true
                                ) {
                                    lateralEnterTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            },
                            popExitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (
                                    targetState.destination.route?.contains("SettingProvider") == true ||
                                    targetState.destination.route?.contains("SettingSearch") == true
                                ) {
                                    lateralExitTransition(offset = { it }, motionPolicy = motionPolicy)
                                } else {
                                    null
                                }
                            }
                        ) {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Tts) {
                                SettingProviderPage(initialTab = ProvidersTab.Tts)
                            }
                        }

                        composable<Screen.SettingWeb> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Web) {
                                SettingWebPage()
                            }
                        }

                        composable<Screen.SettingMcp> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Mcp) {
                                SettingMcpPage()
                            }
                        }

                        composable<Screen.SettingMcpDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SettingMcpDetail>()
                            SettingMcpDetailPage(id = Uuid.parse(route.serverId))
                        }

                        composable<Screen.SettingRpOptimizations> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.RpOptimizations) {
                                SettingRpOptimizationsPage()
                            }
                        }

                        composable<Screen.SettingPromptInjections> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.PromptInjections) {
                                SettingPromptInjectionsPage()
                            }
                        }

                        composable<Screen.SettingLorebooks>(
                            enterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingSkills") == true) {
                                    lateralEnterTransition(
                                        offset = { it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            exitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingSkills") == true) {
                                    lateralExitTransition(
                                        offset = { it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            popEnterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingSkills") == true) {
                                    lateralEnterTransition(
                                        offset = { it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            popExitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingSkills") == true) {
                                    lateralExitTransition(
                                        offset = { it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            }
                        ) {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Lorebooks) {
                                SettingLorebooksPage()
                            }
                        }

                        composable<Screen.SettingLorebookDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SettingLorebookDetail>()
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Lorebooks) {
                                SettingLorebookDetailPage(id = route.id, scrollToEntryId = route.scrollToEntryId)
                            }
                        }

                        composable<Screen.SettingSkills>(
                            enterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingLorebooks") == true) {
                                    lateralEnterTransition(
                                        offset = { -it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            exitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingLorebooks") == true) {
                                    lateralExitTransition(
                                        offset = { -it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            popEnterTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (initialState.destination.route?.contains("SettingLorebooks") == true) {
                                    lateralEnterTransition(
                                        offset = { -it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            },
                            popExitTransition = {
                                if (useWideSettingsLayout) {
                                    null
                                } else if (targetState.destination.route?.contains("SettingLorebooks") == true) {
                                    lateralExitTransition(
                                        offset = { -it },
                                        motionPolicy = motionPolicy
                                    )
                                } else {
                                    null
                                }
                            }
                        ) { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SettingSkills>()
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Skills) {
                                SettingSkillsPage(scrollToSkillId = route.scrollToSkillId)
                            }
                        }

                        composable<Screen.Developer> {
                            DeveloperPage()
                        }

                        composable<Screen.SettingAndroidIntegration> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.AndroidIntegration) {
                                SettingAndroidIntegrationPage()
                            }
                        }

                        composable<Screen.SettingUICustomization> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.UiCustomization) {
                                SettingUICustomizationPage()
                            }
                        }

                        composable<Screen.SettingFonts> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Fonts) {
                                SettingFontsPage()
                            }
                        }

                        composable<Screen.Workspaces> {
                            AdaptiveSettingsScaffold(selected = SettingsDestination.Workspaces) {
                                WorkspacePage()
                            }
                        }

                        composable<Screen.WorkspaceDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.WorkspaceDetail>()
                            WorkspaceDetailPage(route.id)
                        }

                        composable<Screen.WorkspaceTerminal> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.WorkspaceTerminal>()
                            WorkspaceTerminalPage(route.id)
                        }

                        composable<Screen.WorkspaceSshEditor> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.WorkspaceSshEditor>()
                            WorkspaceSshEditorPage(route.id)
                        }

                        composable<Screen.WorkspaceFileEditor> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.WorkspaceFileEditor>()
                            WorkspaceFileEditorPage(
                                id = route.id,
                                area = WorkspaceStorageArea.valueOf(route.area),
                                path = route.path,
                            )
                        }

                        composable<Screen.Translator> {
                            TranslatorPage()
                        }

                        composable<Screen.Backup> {
                            // handled above with tab; this entry is unreachable but kept for clarity
                        }

                        composable<Screen.MediaCreationSessions> {
                            MediaCreationSessionsPage()
                        }

                        composable<Screen.MediaCreation> {
                            CompositionLocalProvider(LocalAnimatedVisibilityScope provides this@composable) {
                                val route = it.toRoute<Screen.MediaCreation>()
                                MediaCreationPage(route.id)
                            }
                        }

                        composable<Screen.SettingTheme> {
                            SettingThemePage()
                        }

                        composable<Screen.SettingPreferences> {
                            SettingPreferencesPage()
                        }

                        composable<Screen.SettingPreferencesTheme> {
                            SettingPreferencesThemePage()
                        }

                        composable<Screen.SettingPreferencesNotification> {
                            SettingPreferencesNotificationPage()
                        }

                        composable<Screen.SettingPreferencesGeneral> {
                            SettingPreferencesGeneralPage()
                        }

                        composable<Screen.SettingPreferencesUI> {
                            SettingPreferencesUIPage()
                        }

                        composable<Screen.SettingPreferencesNetwork> {
                            SettingPreferencesNetworkPage()
                        }

                        composable<Screen.SettingSearchDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SettingSearchDetail>()
                            SettingSearchDetailPage(serviceId = Uuid.parse(route.serviceId))
                        }

                        composable<Screen.SettingSpeech> {
                            SettingSpeechPage()
                        }

                        composable<Screen.SettingMedia> {
                            SettingMediaPage()
                        }

                        composable<Screen.SettingMediaProviderDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SettingMediaProviderDetail>()
                            SettingMediaProviderDetailPage(id = Uuid.parse(route.providerId))
                        }

                        composable<Screen.SettingDonate> {
                            SettingDonatePage()
                        }

                        composable<Screen.QuickStart> {
                            QuickStartPage()
                        }

                        composable<Screen.SettingFiles> {
                            SettingFilesPage()
                        }

                        composable<Screen.Debug> {
                            DebugPage()
                        }

                        composable<Screen.Log> {
                            LogPage()
                        }

                        composable<Screen.Extensions> {
                            ExtensionsPage()
                        }

                        composable<Screen.QuickMessages> {
                            QuickMessagesPage()
                        }

                        composable<Screen.Prompts> {
                            PromptPage()
                        }

                        composable<Screen.Skills> {
                            SkillsPage()
                        }

                        composable<Screen.SkillDetail> { backStackEntry ->
                            val route = backStackEntry.toRoute<Screen.SkillDetail>()
                            SkillDetailPage(skillName = route.skillName)
                        }

                        composable<Screen.MessageSearch> {
                            SearchPage()
                        }

                        composable<Screen.Stats> {
                            StatsPage()
                        }
                    }

                    if (BuildConfig.DEBUG) {
                        Text(
                            text = "[开发模式]",
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = migrationState is MigrationState.Migrating,
                        enter = androidx.compose.animation.fadeIn(),
                        exit = androidx.compose.animation.fadeOut(),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val state = migrationState as? MigrationState.Migrating
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    text = stringResource(R.string.db_migrating),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (state != null) {
                                    Text(
                                        text = "v${state.from} → v${state.to}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    // Toast host must be last so it renders on top of all content
                    AppToasterHost(state = toastState)
                }
            }
        }
    }
}

sealed interface Screen {
    @Serializable
    data class Chat(
        val id: String,
        val text: String? = null,
        val files: List<String> = emptyList(),
        val searchQuery: String? = null,
        val persistenceMode: String? = null,
        val focusLatestMessageKey: String? = null,
    ) : Screen

    @Serializable
    data class ShareHandler(val text: String, val files: List<String> = emptyList()) : Screen

    @Serializable
    data object Setup : Screen

    @Serializable
    data object History : Screen

    @Serializable
    data object Favorite : Screen

    @Serializable
    data object Assistant : Screen

    @Serializable
    data class AssistantDetail(
        val id: String,
        val startRoute: String? = null,
        val initialMemoryTab: Int? = null,
        val scrollToMemoryId: Int? = null
    ) : Screen

    @Serializable
    data class AssistantBasic(val id: String) : Screen

    @Serializable
    data class AssistantPrompt(val id: String) : Screen

    @Serializable
    data class AssistantMemory(
        val id: String,
        val content: String = "",
        val type: Int = 0,
    ) : Screen

    /** 记忆库 [memoryId] 里的一个文件，[path] 为 null 时新建 */
    @Serializable
    data class MemoryFile(val memoryId: String, val path: String? = null) : Screen

    @Serializable
    data class AssistantRequest(val id: String) : Screen

    @Serializable
    data class AssistantMcp(val id: String) : Screen

    @Serializable
    data class AssistantLocalTool(val id: String) : Screen

    @Serializable
    data class AssistantInjections(val id: String) : Screen

    @Serializable
    data object Translator : Screen

    @Serializable
    data object Menu : Screen

    @Serializable
    data object Setting : Screen

    @Serializable
    data class Backup(val tab: String = "webdav") : Screen

    @Serializable
    data object BackupWebDav : Screen

    @Serializable
    data object BackupLocal : Screen

    @Serializable
    data object ImageGen : Screen

    @Serializable
    data object MediaCreationSessions : Screen

    @Serializable
    data class MediaCreation(val id: String) : Screen

    @Serializable
    data class WebView(val url: String = "", val content: String = "", val contentId: String = "") : Screen

    @Serializable
    data object SettingTheme : Screen

    @Serializable
    data object SettingPreferences : Screen

    @Serializable
    data object SettingPreferencesTheme : Screen

    @Serializable
    data object SettingPreferencesNotification : Screen

    @Serializable
    data object SettingPreferencesGeneral : Screen

    @Serializable
    data object SettingPreferencesUI : Screen

    @Serializable
    data object SettingPreferencesNetwork : Screen

    @Serializable
    data object SettingDisplay : Screen

    @Serializable
    data object SettingProvider : Screen

    @Serializable
    data class SettingProviderDetail(val providerId: String) : Screen

    @Serializable
    data object SettingLocalLlm : Screen

    @Serializable
    data class SettingTTSProviderDetail(val providerId: String) : Screen

    @Serializable
    data object SettingModels : Screen

    @Serializable
    data object SettingAbout : Screen

    @Serializable
    data object SettingChatStorage : Screen

    @Serializable
    data object SettingSearch : Screen

    @Serializable
    data class SettingSearchDetail(val serviceId: String) : Screen

    @Serializable
    data object SettingSpeech : Screen

    @Serializable
    data object SettingTTS : Screen

    @Serializable
    data object SettingWeb : Screen

    @Serializable
    data object SettingMcp : Screen

    @Serializable
    data class SettingMcpDetail(val serverId: String) : Screen

    @Serializable
    data object SettingRpOptimizations : Screen

    @Serializable
    data object SettingPromptInjections : Screen

    @Serializable
    data object SettingLorebooks : Screen

    @Serializable
    data class SettingLorebookDetail(val id: String, val scrollToEntryId: String? = null) : Screen

    @Serializable
    data object Developer : Screen

    @Serializable
    data class SettingSkills(val scrollToSkillId: String? = null) : Screen

    @Serializable
    data object SettingAndroidIntegration : Screen

    @Serializable
    data object SettingUICustomization : Screen

    @Serializable
    data object SettingFonts : Screen

    @Serializable
    data object SettingMedia : Screen

    @Serializable
    data class SettingMediaProviderDetail(val providerId: String) : Screen

    @Serializable
    data object SettingDonate : Screen

    @Serializable
    data object QuickStart : Screen

    @Serializable
    data object SettingFiles : Screen

    @Serializable
    data object Debug : Screen

    @Serializable
    data object Log : Screen

    @Serializable
    data object Extensions : Screen

    @Serializable
    data object QuickMessages : Screen

    @Serializable
    data object Prompts : Screen

    @Serializable
    data object Skills : Screen

    @Serializable
    data class SkillDetail(val skillName: String) : Screen

    @Serializable
    data object MessageSearch : Screen

    @Serializable
    data object Stats : Screen

    @Serializable
    data object Workspaces : Screen

    @Serializable
    data class WorkspaceDetail(val id: String) : Screen

    @Serializable
    data class WorkspaceTerminal(val id: String) : Screen

    /** [id] 为 null 时新建 */
    @Serializable
    data class WorkspaceSshEditor(val id: String? = null) : Screen

    @Serializable
    data class WorkspaceFileEditor(val id: String, val area: String, val path: String) : Screen
}
