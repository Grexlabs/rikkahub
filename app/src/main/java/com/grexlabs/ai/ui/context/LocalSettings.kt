package com.grexlabs.ai.ui.context

import androidx.compose.runtime.compositionLocalOf
import com.grexlabs.ai.data.datastore.Settings

val LocalSettings = compositionLocalOf<Settings> {
    error("No SettingsStore provided")
}
