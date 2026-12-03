package me.rerere.tts.provider

import kotlinx.serialization.SerialName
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

@Serializable
sealed class TTSProviderSetting {
    abstract val id: Uuid
    abstract val name: String
    abstract val voices: List<TTSVoice>
    abstract val customIconUri: String?

    abstract fun copyProvider(
        id: Uuid = this.id,
        name: String = this.name,
        voices: List<TTSVoice> = this.voices,
        customIconUri: String? = this.customIconUri,
    ): TTSProviderSetting

    fun addVoice(voice: TTSVoice): TTSProviderSetting {
        return copyProvider(voices = voices + voice)
    }

    fun editVoice(voice: TTSVoice): TTSProviderSetting {
        return copyProvider(voices = voices.map { if (it.id == voice.id) voice else it })
    }

    fun delVoice(voice: TTSVoice): TTSProviderSetting {
        return copyProvider(voices = voices.filterNot { it.id == voice.id })
    }

    fun moveVoice(from: Int, to: Int): TTSProviderSetting {
        if (from !in voices.indices || to !in voices.indices || from == to) return this
        val reordered = voices.toMutableList().apply {
            add(to, removeAt(from))
        }
        return copyProvider(voices = reordered)
    }

    @Serializable
    @SerialName("openai")
    data class OpenAI(
        override var id: Uuid = Uuid.random(),
        override var name: String = "OpenAI TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.openai.com/v1",
        val model: String = "gpt-4o-mini-tts",
        val voice: String = "alloy"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("gemini")
    data class Gemini(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Gemini TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
        val model: String = "gemini-2.5-flash-preview-tts",
        val voiceName: String = "Kore"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("system")
    data class SystemTTS(
        override var id: Uuid = Uuid.random(),
        override var name: String = "System TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val speechRate: Float = 1.0f,
        val pitch: Float = 1.0f,
        val enginePackageName: String? = null,
        val voiceName: String? = null,
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("minimax")
    data class MiniMax(
        override var id: Uuid = Uuid.random(),
        override var name: String = "MiniMax TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.minimaxi.com/v1",
        val model: String = "speech-2.5-hd-preview",
        val voiceId: String = "female-shaonv",
        val emotion: String = "calm",
        val speed: Float = 1.0f
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("elevenlabs")
    data class ElevenLabs(
        override var id: Uuid = Uuid.random(),
        override var name: String = "ElevenLabs TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val voiceId: String = "21m00Tcm4TlvDq8ikWAM", // Default "Rachel" voice
        val modelId: String = "eleven_multilingual_v2"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("qwen")
    data class Qwen(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Qwen TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://dashscope.aliyuncs.com/api/v1",
        val model: String = "qwen3-tts-flash",
        val voice: String = "Cherry",
        val languageType: String = "Auto"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("fish-audio")
    data class FishAudio(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Fish Audio TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.fish.audio",
        val model: String = "s2-pro",
        val referenceId: String = "",
        val format: String = "mp3",
        val temperature: Float = 0.7f,
        val topP: Float = 0.7f,
        val speed: Float = 1.0f,
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("cartesia")
    data class Cartesia(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Cartesia TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.cartesia.ai",
        val modelId: String = "sonic-3.5",
        val voiceId: String = "",
        val language: String = "en",
        val outputFormat: String = "mp3",
        val speed: Float = 1.0f,
        val emotion: String = "neutral",
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("playht")
    data class PlayHT(
        override var id: Uuid = Uuid.random(),
        override var name: String = "PlayHT TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val userId: String = "",
        val baseUrl: String = "https://api.play.ht/api/v2",
        val voice: String = "",
        val voiceEngine: String = "PlayHT2.0",
        val quality: String = "medium",
        val outputFormat: String = "mp3",
        val speed: Float = 1.0f,
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }



    @Serializable
    @SerialName("groq")
    data class Groq(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Groq TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.groq.com/openai/v1",
        val model: String = "canopylabs/orpheus-v1-english",
        val voice: String = "austin"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("xai")
    data class XAI(
        override var id: Uuid = Uuid.random(),
        override var name: String = "xAI TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.x.ai/v1",
        val voiceId: String = "eve",
        val language: String = "auto"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("mimo")
    data class MiMo(
        override var id: Uuid = Uuid.random(),
        override var name: String = "MiMo TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.xiaomimimo.com/v1",
        val model: String = "mimo-v2.5-tts",
        val voice: String = "mimo_default"
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("step")
    data class Step(
        override var id: Uuid = Uuid.random(),
        override var name: String = "Step TTS",
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        val apiKey: String = "",
        val baseUrl: String = "https://api.stepfun.com",
        // step-tts-mini | step-tts-vivid | stepaudio-2.5-tts | step-tts-2
        val model: String = "step-tts-mini",
        // 完整 voice-id 列表见开发指南; 默认值与官方 SDK 一致
        val voice: String = "elegantgentle-female",
        // mp3 | wav | pcm | opus | flac; 注意 StepFun API 使用 camelCase 字段名
        val responseFormat: String = "mp3",
        // 0.5 - 2.0, 1.0 为正常语速
        val speed: Float = 1.0f,
        // 0.1 - 2.0, 1.0 为正常音量
        val volume: Float = 1.0f,
        // 8000 | 16000 | 22050 | 24000
        val sampleRate: Int = 24000,
        // 仅 stepaudio-2.5-tts 生效; ≤200 字符, 留空时不下发
        val instruction: String = "",
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(
                id = id,
                name = name,
                voices = voices,
                customIconUri = customIconUri,
            )
        }
    }

    @Serializable
    @SerialName("volcengine")
    data class Volcengine(
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        override val id: Uuid = Uuid.random(),
        override val name: String = "Volcengine TTS",
        val apiKey: String = "",
        val baseUrl: String = "https://openspeech.bytedance.com",
        val resourceId: String = "seed-tts-2.0",
        val speaker: String = "zh_female_vv_uranus_bigtts",
        val speechRate: Int = 0,
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(id = id, name = name, voices = voices, customIconUri = customIconUri)
        }
    }

    @Serializable
    @SerialName("deepseek")
    data class DeepSeek(
        override val voices: List<TTSVoice> = emptyList(),
        override val customIconUri: String? = null,
        override val id: Uuid = Uuid.random(),
        override val name: String = "DeepSeek TTS",
        val apiKey: String = "",
        val baseUrl: String = "https://api.deepseek.com",
        // stella (女声, 默认) | tide (男声)
        val voiceId: String = "stella",
    ) : TTSProviderSetting() {
        override fun copyProvider(
            id: Uuid,
            name: String,
            voices: List<TTSVoice>,
            customIconUri: String?,
        ): TTSProviderSetting {
            return this.copy(id = id, name = name, voices = voices, customIconUri = customIconUri)
        }
    }

    companion object {
        val Types by lazy {
            listOf(
                OpenAI::class,
                Gemini::class,
                SystemTTS::class,
                MiniMax::class,
                ElevenLabs::class,
                Qwen::class,
                FishAudio::class,
                Cartesia::class,
                PlayHT::class,
                Groq::class,
                XAI::class,
                MiMo::class,
                Step::class,
                Volcengine::class,
                DeepSeek::class,
            )
        }
    }
}
