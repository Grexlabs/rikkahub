package com.grexlabs.ai.ui.pages.extensions.workspace

import androidx.compose.runtime.Composable
import com.grexlabs.ai.data.db.entity.WorkspaceEntity

@Composable
internal fun WorkspaceEntity.statusLabel(): String = shellStatus.toShellStatusLabel()
