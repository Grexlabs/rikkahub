package me.rerere.ai.provider

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ImageGenerationMethod {
    @SerialName("diffusion")
    DIFFUSION,

    @SerialName("multimodal")
    MULTIMODAL,
}
