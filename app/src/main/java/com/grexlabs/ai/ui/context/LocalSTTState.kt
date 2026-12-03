package com.grexlabs.ai.ui.context

import androidx.compose.runtime.compositionLocalOf
import com.grexlabs.ai.ui.hooks.CustomSttState

val LocalSTTState = compositionLocalOf<CustomSttState> { error("Not provided yet") }
