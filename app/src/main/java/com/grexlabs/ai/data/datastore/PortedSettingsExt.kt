package com.grexlabs.ai.data.datastore

import com.grexlabs.ai.data.model.AssistantSearchMode
import com.grexlabs.ai.data.sync.BackupCleanupResult

internal fun FontSettings.normalize(): FontSettings {
    return copy(
        useSameFontForHeadersAndContent = true,
        contentFont = headerFont
    )
}

internal fun DisplaySetting.normalizeFontSettings(): DisplaySetting {
    return copy(fontSettings = fontSettings.normalize())
}

fun Settings.sanitize(): Pair<Settings, BackupCleanupResult> {
    var invalidSearchModeCount = 0
    var orphanedTagReferences = 0
    var orphanedModelReferences = 0

    val sanitizedAssistants = assistants.map { assistant ->
        when (val mode = assistant.searchMode) {
            is AssistantSearchMode.Provider -> {
                if (mode.index < 0 || mode.index >= searchServices.size) {
                    invalidSearchModeCount++
                    assistant.copy(searchMode = AssistantSearchMode.Off)
                } else {
                    assistant
                }
            }
            else -> assistant
        }
    }

    val validTagIds = assistantTags.map { it.id }.toSet()
    val cleanedAssistants = sanitizedAssistants.map { assistant ->
        val validTags = assistant.tags.filter { it in validTagIds }
        if (validTags.size != assistant.tags.size) {
            orphanedTagReferences += assistant.tags.size - validTags.size
            assistant.copy(tags = validTags)
        } else {
            assistant
        }
    }

    val allModelIds = providers.flatMap { it.models.map { model -> model.id } }.toSet()
    val cleanedFavorites = favoriteModels.filter { it in allModelIds }
    orphanedModelReferences += favoriteModels.size - cleanedFavorites.size

    val cleanedTextSelectionActions = textSelectionConfig.actions.map { action ->
        val modelId = action.modelId
        if (modelId != null && modelId !in allModelIds) {
            orphanedModelReferences++
            action.copy(modelId = null)
        } else {
            action
        }
    }

    val clampedSearchSelected = if (searchServices.isNotEmpty()) {
        searchServiceSelected.coerceIn(0, searchServices.size - 1)
    } else {
        0
    }

    val cleanedSettings = copy(
        assistants = cleanedAssistants,
        favoriteModels = cleanedFavorites,
        searchServiceSelected = clampedSearchSelected,
        textSelectionConfig = textSelectionConfig.copy(actions = cleanedTextSelectionActions),
    )

    val result = BackupCleanupResult(
        invalidSearchModeCount = invalidSearchModeCount,
        orphanedTagReferences = orphanedTagReferences,
        orphanedModelReferences = orphanedModelReferences,
    )

    return cleanedSettings to result
}
