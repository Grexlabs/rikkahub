package com.grexlabs.ai.ui.pages.developer

import androidx.lifecycle.ViewModel
import com.grexlabs.ai.data.ai.AILoggingManager

class DeveloperVM(
    private val aiLoggingManager: AILoggingManager
) : ViewModel() {
    val logs = aiLoggingManager.getLogs()
}
