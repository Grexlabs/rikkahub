package com.grexlabs.ai.ui.components.ai

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import me.rerere.ai.provider.ProviderSetting

/**
 * lastchat-compatible balance text. Delegates to the grex quota UI, which already
 * handles provider-specific balance/usage queries via [me.rerere.ai.provider.Provider.getQuota].
 */
@Composable
fun ProviderBalanceText(
    providerSetting: ProviderSetting,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    if (!providerSetting.balanceOption.enabled) return
    ProviderQuotaText(
        providerSetting = providerSetting,
        modifier = modifier,
        style = style,
        color = color,
    )
}
