package com.grexlabs.ai.di

import com.grexlabs.ai.ui.pages.assistant.AssistantVM
import com.grexlabs.ai.ui.pages.assistant.detail.AssistantDetailVM
import com.grexlabs.ai.ui.pages.backup.BackupVM
import com.grexlabs.ai.ui.pages.chat.ChatDrawerVM
import com.grexlabs.ai.ui.pages.chat.ChatVM
import com.grexlabs.ai.ui.pages.debug.DebugVM
import com.grexlabs.ai.ui.pages.extensions.PromptVM
import com.grexlabs.ai.ui.pages.extensions.QuickMessagesVM
import com.grexlabs.ai.ui.pages.extensions.skills.SkillDetailVM
import com.grexlabs.ai.ui.pages.extensions.skills.SkillsVM
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceDetailVM
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceSshEditorVM
import com.grexlabs.ai.ui.pages.extensions.workspace.WorkspaceVM
import com.grexlabs.ai.ui.pages.favorite.FavoriteVM
import com.grexlabs.ai.ui.pages.history.HistoryVM
import com.grexlabs.ai.ui.pages.imggen.ImgGenVM
import com.grexlabs.ai.ui.pages.mediacreation.MediaCreationSessionsVM
import com.grexlabs.ai.ui.pages.mediacreation.MediaCreationVM
import com.grexlabs.ai.ui.pages.memory.MemoryFileVM
import com.grexlabs.ai.ui.pages.quickstart.QuickStartVM
import com.grexlabs.ai.ui.pages.search.SearchVM
import com.grexlabs.ai.ui.pages.setting.SettingVM
import com.grexlabs.ai.ui.pages.share.handler.ShareHandlerVM
import com.grexlabs.ai.ui.pages.stats.StatsVM
import com.grexlabs.ai.ui.pages.translator.TranslatorVM
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val viewModelModule = module {
    viewModel<ChatVM> { params ->
        ChatVM(
            id = params.get(),
            context = get(),
            settingsStore = get(),
            conversationRepo = get(),
            chatAttachmentRepository = get(),
            memoryRepository = get(),
            chatService = get(),
            updateChecker = get(),
            appScope = get(),
            appStorageRepository = get(),
            modelMetadataResolver = get(),
        )
    }
    viewModelOf(::ChatDrawerVM)
    viewModelOf(::SettingVM)
    viewModelOf(::DebugVM)
    viewModelOf(::HistoryVM)
    viewModelOf(::AssistantVM)
    viewModel<AssistantDetailVM> {
        AssistantDetailVM(
            id = it.get(),
            settingsStore = get(),
            memoryRepository = get(),
            conversationRepository = get(),
            chatEpisodeDAO = get(),
            providerManager = get(),
            appStorageRepository = get(),
            embeddingService = get(),
            workspaceRepository = get(),
            skillManager = get(),
        )
    }
    viewModel<MemoryFileVM> {
        MemoryFileVM(
            memoryId = it[0],
            path = it[1],
            memoryRepository = get(),
        )
    }
    viewModelOf(::TranslatorVM)
    viewModel<ShareHandlerVM> {
        ShareHandlerVM(
            text = it.get(),
            settingsStore = get(),
        )
    }
    viewModelOf(::BackupVM)
    viewModelOf(::QuickStartVM)
    viewModelOf(::ImgGenVM)
    viewModelOf(::MediaCreationSessionsVM)
    viewModel<MediaCreationVM> {
        MediaCreationVM(
            id = it.get(),
            context = get(),
            settingsStore = get(),
            repository = get(),
            service = get(),
            remoteFileStore = get(),
            appScope = get(),
        )
    }
    viewModelOf(::PromptVM)
    viewModelOf(::QuickMessagesVM)
    viewModelOf(::SkillsVM)
    viewModelOf(::SkillDetailVM)
    viewModelOf(::WorkspaceVM)
    viewModel<WorkspaceDetailVM> {
        WorkspaceDetailVM(
            id = it.get(),
            repository = get(),
            environmentManager = get(),
        )
    }
    viewModel<WorkspaceSshEditorVM> {
        WorkspaceSshEditorVM(
            id = it.getOrNull(),
            repository = get(),
        )
    }
    viewModelOf(::FavoriteVM)
    viewModelOf(::SearchVM)
    viewModelOf(::StatsVM)
}
