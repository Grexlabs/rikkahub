package me.rerere.ai.provider

private val MODEL_FILENAME_EXTENSIONS = setOf("safetensors", "ckpt", "pt", "pth", "bin")

fun Model.withComfyDefaults(): Model {
    val normalizedId = modelId.withDefaultSafetensorsExtension()
    return copy(
        modelId = normalizedId,
        displayName = displayName.ifBlank { normalizedId },
        type = ModelType.IMAGE,
        inputModalities = listOf(Modality.TEXT),
        outputModalities = listOf(Modality.IMAGE),
    )
}

fun String.withDefaultSafetensorsExtension(): String {
    val trimmed = trim()
    if (trimmed.isBlank()) return trimmed
    val extension = trimmed.substringAfterLast('.', missingDelimiterValue = "")
    return if (extension.lowercase() in MODEL_FILENAME_EXTENSIONS) trimmed else "$trimmed.safetensors"
}

fun ProviderSetting.withApiKeyPool(newPool: List<ApiKeyEntry>): ProviderSetting {
    return this
}

fun ProviderSetting.withKeyPoolConfig(newConfig: KeyPoolConfig): ProviderSetting {
    return this
}
