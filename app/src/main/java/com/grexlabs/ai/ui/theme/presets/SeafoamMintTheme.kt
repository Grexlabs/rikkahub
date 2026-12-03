package com.grexlabs.ai.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.grexlabs.ai.R
import com.grexlabs.ai.ui.theme.PresetTheme
import com.grexlabs.ai.ui.theme.SeafoamMintThemeId
import com.grexlabs.ai.ui.theme.seafoamMintColorScheme

val SeafoamMintThemePreset by lazy {
    PresetTheme(
        id = SeafoamMintThemeId,
        name = { Text(stringResource(id = R.string.theme_name_seafoam_mint)) },
        standardLight = seafoamMintColorScheme(dark = false),
        standardDark = seafoamMintColorScheme(dark = true),
    )
}
