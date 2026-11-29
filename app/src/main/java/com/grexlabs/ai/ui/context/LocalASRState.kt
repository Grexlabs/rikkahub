package com.grexlabs.ai.ui.context

import androidx.compose.runtime.compositionLocalOf
import com.grexlabs.ai.ui.hooks.CustomAsrState

val LocalASRState = compositionLocalOf<CustomAsrState> { error("Not provided yet") }

