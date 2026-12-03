package com.grexlabs.ai.di

import com.grexlabs.ai.ui.activity.AssistantOverlayVM
import com.grexlabs.ai.ui.activity.TextSelectionVM
import com.grexlabs.ai.ui.pages.developer.DeveloperVM
import com.grexlabs.ai.ui.pages.menu.MenuVM
import com.grexlabs.ai.ui.pages.onboarding.OnboardingVM
import com.grexlabs.ai.ui.pages.setting.locallm.SettingLocalLlmViewModel
import com.grexlabs.ai.ui.pages.setting.localstt.SettingLocalSttViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * ViewModels introduced by the lastchat UI port that are not covered by [viewModelModule].
 *
 * Every constructor parameter is resolved with `get()`, so the singleton each VM depends on
 * must be registered somewhere in the Koin graph (see `di/`).
 *
 * NOTE: `portedUiModule` still has to be added to the `modules(...)` list in
 * `app/src/main/java/com/grexlabs/ai/RikkaHubApp.kt` — that file is outside `di/` and was not edited here.
 */
val portedUiModule = module {
    // ui/activity — text selection menu + floating assistant overlay
    viewModelOf(::TextSelectionVM)
    viewModelOf(::AssistantOverlayVM)

    // ported pages
    viewModelOf(::DeveloperVM)
    viewModelOf(::MenuVM)
    viewModelOf(::OnboardingVM)

    // on-device local model / speech settings pages
    viewModelOf(::SettingLocalLlmViewModel)
    viewModelOf(::SettingLocalSttViewModel)
}
