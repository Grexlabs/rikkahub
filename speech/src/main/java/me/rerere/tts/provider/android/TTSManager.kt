package me.rerere.tts.provider.android

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import me.rerere.common.platform.android.OkHttpPlatformHttpClient
import me.rerere.tts.model.AudioChunk
import me.rerere.tts.model.TTSModelInfo
import me.rerere.tts.model.TTSRequest
import me.rerere.tts.provider.TTSProviderSetting
import me.rerere.tts.provider.TtsSpeechGenerator
import me.rerere.tts.provider.providers.CartesiaTTSProvider
import me.rerere.tts.provider.providers.DeepSeekTTSProvider
import me.rerere.tts.provider.providers.ElevenLabsTTSProvider
import me.rerere.tts.provider.providers.FishAudioTTSProvider
import me.rerere.tts.provider.providers.GeminiTTSProvider
import me.rerere.tts.provider.providers.GroqTTSProvider
import me.rerere.tts.provider.providers.MiMoTTSProvider
import me.rerere.tts.provider.providers.MiniMaxTTSProvider
import me.rerere.tts.provider.providers.OpenAITTSProvider
import me.rerere.tts.provider.providers.PlayHTTTSProvider
import me.rerere.tts.provider.providers.QwenTTSProvider
import me.rerere.tts.provider.providers.StepTTSProvider
import me.rerere.tts.provider.providers.VolcengineTTSProvider
import me.rerere.tts.provider.providers.XAITTSProvider
import me.rerere.tts.provider.providers.android.SystemTTSProvider
import okhttp3.OkHttpClient
import kotlin.time.Duration.Companion.seconds

class TTSManager(private val context: Context) : TtsSpeechGenerator {
    private fun client(timeoutSeconds: Long) = OkHttpPlatformHttpClient(
        OkHttpClient.Builder()
            .readTimeout(timeoutSeconds.seconds)
            .build()
    )

    private val openAIProvider = OpenAITTSProvider()
    private val geminiProvider = GeminiTTSProvider()
    private val systemProvider = SystemTTSProvider(context)
    private val miniMaxProvider = MiniMaxTTSProvider()
    private val elevenLabsProvider = ElevenLabsTTSProvider()
    private val qwenProvider = QwenTTSProvider()
    private val fishAudioProvider = FishAudioTTSProvider()
    private val groqProvider = GroqTTSProvider()
    private val xaiProvider = XAITTSProvider()
    private val miMoProvider = MiMoTTSProvider()
    private val stepProvider = StepTTSProvider()
    private val volcengineProvider = VolcengineTTSProvider()
    private val deepSeekProvider = DeepSeekTTSProvider()
    private val cartesiaProvider = CartesiaTTSProvider(httpClient = client(60))
    private val playHTProvider = PlayHTTTSProvider(httpClient = client(90))

    override fun generateSpeech(
        providerSetting: TTSProviderSetting,
        request: TTSRequest
    ): Flow<AudioChunk> {
        return when (providerSetting) {
            is TTSProviderSetting.OpenAI -> openAIProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Gemini -> geminiProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.SystemTTS -> systemProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.MiniMax -> miniMaxProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.ElevenLabs -> elevenLabsProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Qwen -> qwenProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.FishAudio -> fishAudioProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Groq -> groqProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.XAI -> xaiProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.MiMo -> miMoProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Step -> stepProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Volcengine -> volcengineProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.DeepSeek -> deepSeekProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.Cartesia -> cartesiaProvider.generateSpeech(providerSetting, request)
            is TTSProviderSetting.PlayHT -> playHTProvider.generateSpeech(providerSetting, request)
        }
    }

    suspend fun listModels(providerSetting: TTSProviderSetting): List<TTSModelInfo> =
        withContext(Dispatchers.IO) {
            when (providerSetting) {
                is TTSProviderSetting.OpenAI -> openAIProvider.listModels(providerSetting)
                is TTSProviderSetting.Gemini -> geminiProvider.listModels(providerSetting)
                is TTSProviderSetting.SystemTTS -> emptyList()
                is TTSProviderSetting.MiniMax -> emptyList()
                is TTSProviderSetting.ElevenLabs -> elevenLabsProvider.listModels(providerSetting)
                is TTSProviderSetting.Qwen -> emptyList()
                is TTSProviderSetting.FishAudio -> emptyList()
                is TTSProviderSetting.Groq -> emptyList()
                is TTSProviderSetting.XAI -> emptyList()
                is TTSProviderSetting.MiMo -> emptyList()
                is TTSProviderSetting.Step -> emptyList()
                is TTSProviderSetting.Volcengine -> emptyList()
                is TTSProviderSetting.DeepSeek -> emptyList()
                is TTSProviderSetting.Cartesia -> cartesiaProvider.listModels(providerSetting)
                is TTSProviderSetting.PlayHT -> playHTProvider.listModels(providerSetting)
            }
        }

    fun getPromptGuidance(providerSetting: TTSProviderSetting): String =
        when (providerSetting) {
            is TTSProviderSetting.OpenAI -> openAIProvider.promptGuidance
            is TTSProviderSetting.Gemini -> geminiProvider.promptGuidance
            is TTSProviderSetting.SystemTTS -> systemProvider.promptGuidance
            is TTSProviderSetting.MiniMax -> miniMaxProvider.promptGuidance
            is TTSProviderSetting.ElevenLabs -> elevenLabsProvider.promptGuidance
            is TTSProviderSetting.Qwen -> qwenProvider.promptGuidance
            is TTSProviderSetting.FishAudio -> fishAudioProvider.promptGuidance
            is TTSProviderSetting.Groq -> groqProvider.promptGuidance
            is TTSProviderSetting.XAI -> xaiProvider.promptGuidance
            is TTSProviderSetting.MiMo -> miMoProvider.promptGuidance
            is TTSProviderSetting.Step -> stepProvider.promptGuidance
            is TTSProviderSetting.Volcengine -> volcengineProvider.promptGuidance
            is TTSProviderSetting.DeepSeek -> deepSeekProvider.promptGuidance
            is TTSProviderSetting.Cartesia -> cartesiaProvider.promptGuidance
            is TTSProviderSetting.PlayHT -> playHTProvider.promptGuidance
        }
}
