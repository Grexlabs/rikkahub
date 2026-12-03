package com.grexlabs.ai.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import com.grexlabs.ai.R
import com.grexlabs.ai.ui.theme.PresetTheme
import com.grexlabs.ai.ui.theme.sakuraColorScheme

val SakuraThemePreset by lazy {
    PresetTheme(
        id = "sakura",
        name = { Text(stringResource(id = R.string.theme_name_sakura)) },
        standardLight = sakuraColorScheme(dark = false),
        standardDark = sakuraColorScheme(dark = true),
    )
}
