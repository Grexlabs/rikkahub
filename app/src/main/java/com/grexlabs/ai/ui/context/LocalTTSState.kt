package com.grexlabs.ai.ui.context

import androidx.compose.runtime.compositionLocalOf
import com.grexlabs.ai.ui.hooks.CustomTtsState

val LocalTTSState = compositionLocalOf<CustomTtsState> { error("Not provided yet") }
