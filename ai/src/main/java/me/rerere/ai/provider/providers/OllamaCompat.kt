package me.rerere.ai.provider.providers

import me.rerere.ai.provider.ProviderSetting

fun ProviderSetting.OpenAI.isLikelyOllama(): Boolean {
    val normalized = baseUrl.lowercase()
    return normalized.contains("ollama") || normalized.contains(":11434")
}
