package com.grexlabs.ai.ui.context

import androidx.compose.runtime.staticCompositionLocalOf
import com.grexlabs.ai.data.datastore.Settings

val LocalSettings = staticCompositionLocalOf<Settings> {
    error("No SettingsStore provided")
}
