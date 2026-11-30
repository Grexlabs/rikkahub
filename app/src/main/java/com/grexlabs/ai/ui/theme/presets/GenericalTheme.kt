package com.grexlabs.ai.ui.theme.presets

import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.grexlabs.ai.R
import com.grexlabs.ai.ui.theme.PresetTheme

/**
 * Generical — Grexlabs premium neutral design.
 *
 * Light: pure white canvas, soft neutral gray containers (#F1F2F4 / #E8EAED / #F8F9FA),
 * near-black primary pills (#1F2328), sky-blue character accent (#0EA5E9) with the
 * soft light-blue pill (#DDF1FC), hairline outlines (#E0E2E6).
 * Dark: near-black canvas (#0E1013) with elevated neutral surfaces.
 */
val GenericalThemePreset by lazy {
    PresetTheme(
        id = "generical",
        name = {
            Text(stringResource(id = R.string.theme_name_generical))
        },
        standardLight = lightScheme,
        standardDark = darkScheme,
    )
}

// ── Light ────────────────────────────────────────────────────────────
private val primaryLight = Color(0xFF1F2328)
private val onPrimaryLight = Color(0xFFFFFFFF)
private val primaryContainerLight = Color(0xFFF1F2F4)
private val onPrimaryContainerLight = Color(0xFF111315)
private val secondaryLight = Color(0xFF0EA5E9)
private val onSecondaryLight = Color(0xFF052634)
private val secondaryContainerLight = Color(0xFFDDF1FC)
private val onSecondaryContainerLight = Color(0xFF0B2A38)
private val tertiaryLight = Color(0xFF0284C7)
private val onTertiaryLight = Color(0xFFFFFFFF)
private val tertiaryContainerLight = Color(0xFFDDF1FC)
private val onTertiaryContainerLight = Color(0xFF0B2A38)
private val errorLight = Color(0xFFD93025)
private val onErrorLight = Color(0xFFFFFFFF)
private val errorContainerLight = Color(0xFFFDECEC)
private val onErrorContainerLight = Color(0xFFD93025)
private val backgroundLight = Color(0xFFFFFFFF)
private val onBackgroundLight = Color(0xFF111315)
private val surfaceLight = Color(0xFFFFFFFF)
private val onSurfaceLight = Color(0xFF111315)
private val surfaceVariantLight = Color(0xFFF1F2F4)
private val onSurfaceVariantLight = Color(0xFF5F6368)
private val outlineLight = Color(0xFFC9CDD3)
private val outlineVariantLight = Color(0xFFE0E2E6)
private val scrimLight = Color(0xFF000000)
private val inverseSurfaceLight = Color(0xFF111315)
private val inverseOnSurfaceLight = Color(0xFFF1F2F4)
private val inversePrimaryLight = Color(0xFFFFFFFF)
private val surfaceDimLight = Color(0xFFE3E5E8)
private val surfaceBrightLight = Color(0xFFFFFFFF)
private val surfaceContainerLowestLight = Color(0xFFFFFFFF)
private val surfaceContainerLowLight = Color(0xFFF8F9FA)
private val surfaceContainerLight = Color(0xFFF1F2F4)
private val surfaceContainerHighLight = Color(0xFFE8EAED)
private val surfaceContainerHighestLight = Color(0xFFDDE0E4)

// ── Dark ─────────────────────────────────────────────────────────────
private val primaryDark = Color(0xFFE8EAED)
private val onPrimaryDark = Color(0xFF111315)
private val primaryContainerDark = Color(0xFF262A30)
private val onPrimaryContainerDark = Color(0xFFE8EAED)
private val secondaryDark = Color(0xFF7DD3FC)
private val onSecondaryDark = Color(0xFF00344A)
private val secondaryContainerDark = Color(0xFF0B2B3D)
private val onSecondaryContainerDark = Color(0xFFC8E9FB)
private val tertiaryDark = Color(0xFF38BDF8)
private val onTertiaryDark = Color(0xFF00344A)
private val tertiaryContainerDark = Color(0xFF0B2B3D)
private val onTertiaryContainerDark = Color(0xFFC8E9FB)
private val errorDark = Color(0xFFF28B82)
private val onErrorDark = Color(0xFF410002)
private val errorContainerDark = Color(0xFF3A1512)
private val onErrorContainerDark = Color(0xFFF28B82)
private val backgroundDark = Color(0xFF0E1013)
private val onBackgroundDark = Color(0xFFE8EAED)
private val surfaceDark = Color(0xFF0E1013)
private val onSurfaceDark = Color(0xFFE8EAED)
private val surfaceVariantDark = Color(0xFF1C1F24)
private val onSurfaceVariantDark = Color(0xFF9BA1A9)
private val outlineDark = Color(0xFF3C424A)
private val outlineVariantDark = Color(0xFF2A2E34)
private val scrimDark = Color(0xFF000000)
private val inverseSurfaceDark = Color(0xFFE8EAED)
private val inverseOnSurfaceDark = Color(0xFF1C1F24)
private val inversePrimaryDark = Color(0xFF1F2328)
private val surfaceDimDark = Color(0xFF0E1013)
private val surfaceBrightDark = Color(0xFF2E333A)
private val surfaceContainerLowestDark = Color(0xFF0A0C0F)
private val surfaceContainerLowDark = Color(0xFF15181C)
private val surfaceContainerDark = Color(0xFF1C1F24)
private val surfaceContainerHighDark = Color(0xFF262A30)
private val surfaceContainerHighestDark = Color(0xFF2E333A)

private val lightScheme = lightColorScheme(
    primary = primaryLight,
    onPrimary = onPrimaryLight,
    primaryContainer = primaryContainerLight,
    onPrimaryContainer = onPrimaryContainerLight,
    secondary = secondaryLight,
    onSecondary = onSecondaryLight,
    secondaryContainer = secondaryContainerLight,
    onSecondaryContainer = onSecondaryContainerLight,
    tertiary = tertiaryLight,
    onTertiary = onTertiaryLight,
    tertiaryContainer = tertiaryContainerLight,
    onTertiaryContainer = onTertiaryContainerLight,
    error = errorLight,
    onError = onErrorLight,
    errorContainer = errorContainerLight,
    onErrorContainer = onErrorContainerLight,
    background = backgroundLight,
    onBackground = onBackgroundLight,
    surface = surfaceLight,
    onSurface = onSurfaceLight,
    surfaceVariant = surfaceVariantLight,
    onSurfaceVariant = onSurfaceVariantLight,
    outline = outlineLight,
    outlineVariant = outlineVariantLight,
    scrim = scrimLight,
    inverseSurface = inverseSurfaceLight,
    inverseOnSurface = inverseOnSurfaceLight,
    inversePrimary = inversePrimaryLight,
    surfaceDim = surfaceDimLight,
    surfaceBright = surfaceBrightLight,
    surfaceContainerLowest = surfaceContainerLowestLight,
    surfaceContainerLow = surfaceContainerLowLight,
    surfaceContainer = surfaceContainerLight,
    surfaceContainerHigh = surfaceContainerHighLight,
    surfaceContainerHighest = surfaceContainerHighestLight,
)

private val darkScheme = darkColorScheme(
    primary = primaryDark,
    onPrimary = onPrimaryDark,
    primaryContainer = primaryContainerDark,
    onPrimaryContainer = onPrimaryContainerDark,
    secondary = secondaryDark,
    onSecondary = onSecondaryDark,
    secondaryContainer = secondaryContainerDark,
    onSecondaryContainer = onSecondaryContainerDark,
    tertiary = tertiaryDark,
    onTertiary = onTertiaryDark,
    tertiaryContainer = tertiaryContainerDark,
    onTertiaryContainer = onTertiaryContainerDark,
    error = errorDark,
    onError = onErrorDark,
    errorContainer = errorContainerDark,
    onErrorContainer = onErrorContainerDark,
    background = backgroundDark,
    onBackground = onBackgroundDark,
    surface = surfaceDark,
    onSurface = onSurfaceDark,
    surfaceVariant = surfaceVariantDark,
    onSurfaceVariant = onSurfaceVariantDark,
    outline = outlineDark,
    outlineVariant = outlineVariantDark,
    scrim = scrimDark,
    inverseSurface = inverseSurfaceDark,
    inverseOnSurface = inverseOnSurfaceDark,
    inversePrimary = inversePrimaryDark,
    surfaceDim = surfaceDimDark,
    surfaceBright = surfaceBrightDark,
    surfaceContainerLowest = surfaceContainerLowestDark,
    surfaceContainerLow = surfaceContainerLowDark,
    surfaceContainer = surfaceContainerDark,
    surfaceContainerHigh = surfaceContainerHighDark,
    surfaceContainerHighest = surfaceContainerHighestDark,
)
