package com.grexlabs.ai.ui.hooks

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/**
 * Shared-element hero container for media creation transitions.
 * Delegates to [heroAnimation] when a shared transition scope is active.
 */
@Composable
fun Modifier.heroContainer(key: Any, shape: Shape): Modifier {
    return this.heroAnimation(key)
}
