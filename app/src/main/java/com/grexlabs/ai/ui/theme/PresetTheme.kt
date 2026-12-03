package com.grexlabs.ai.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.grexlabs.ai.ui.theme.presets.AutumnThemePreset
import com.grexlabs.ai.ui.theme.presets.BlackThemePreset
import com.grexlabs.ai.ui.theme.presets.OceanThemePreset
import com.grexlabs.ai.ui.theme.presets.SakuraThemePreset
import com.grexlabs.ai.ui.theme.presets.SeafoamMintThemePreset
import com.grexlabs.ai.ui.theme.presets.SpringThemePreset

const val SeafoamMintThemeId = "seafoam_mint"

private const val LegacyNightskyBlueThemeId = "nightsky_blue"

data class PresetTheme(
    val id: String,
    val name: @Composable () -> Unit,
    val standardLight: ColorScheme,
    val standardDark: ColorScheme,
) {
    fun getColorScheme(dark: Boolean): ColorScheme {
        return if (dark) standardDark else standardLight
    }
}

val PresetThemes by lazy {
    listOf(
        BlackThemePreset,
        SeafoamMintThemePreset,
        OceanThemePreset,
        SakuraThemePreset,
        SpringThemePreset,
        AutumnThemePreset,
    )
}

fun normalizePresetThemeId(id: String): String {
    return when (id) {
        LegacyNightskyBlueThemeId -> SeafoamMintThemeId
        else -> id
    }
}

fun findPresetTheme(id: String): PresetTheme {
    val normalizedId = normalizePresetThemeId(id)
    return PresetThemes.find { it.id == normalizedId } ?: BlackThemePreset
}
