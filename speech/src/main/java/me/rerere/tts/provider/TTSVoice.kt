package me.rerere.tts.provider

import kotlinx.serialization.Serializable
import kotlin.uuid.Uuid

@Serializable
data class TTSVoice(
    val id: Uuid = Uuid.random(),
    val name: String = "",
    val providerVoiceId: String = "",
    val locale: String? = null,
    val pitch: Float = 1.0f,
    val speed: Float = 1.0f,
    val model: String? = null,
    val emotion: String? = null,
    val languageType: String? = null,
    val enginePackageName: String? = null,
    val requiresNetwork: Boolean = false,
)
