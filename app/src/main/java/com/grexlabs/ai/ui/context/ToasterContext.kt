package com.grexlabs.ai.ui.context

import androidx.compose.runtime.staticCompositionLocalOf
import com.grexlabs.ai.ui.components.ui.AppToasterState

val LocalToaster = staticCompositionLocalOf<AppToasterState> { error("Not provided") }