package com.grexlabs.ai.ui.hooks

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * Speech-to-text backed by Android's built-in [SpeechRecognizer].
 *
 * It uses the device speech service (Google on most phones), so dictation works
 * without downloading any model into the app. If the platform recognizer is not
 * available the app falls back to the bundled sherpa model (see `STT.kt`).
 */
class PlatformSpeechState internal constructor(
    val context: Context,
) {
    var isListening by mutableStateOf(false)
        private set
    var isFinalizing by mutableStateOf(false)
        private set
    var transcript by mutableStateOf("")
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    /** BCP-47 tags offered in the composer language menu. */
    val supportedLanguages: List<Pair<String, String>> = listOf(
        "en-IN" to "English (IN)",
        "hi-IN" to "हिन्दी (IN)",
        "bn-IN" to "বাংলা (IN)",
    )

    var languageTag: String = "en-IN"

    private var recognizer: SpeechRecognizer? = null
    private var baseText: String = ""

    val isAvailable: Boolean
        get() = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)

    val hasPermission: Boolean
        get() = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (!isAvailable) {
            errorMessage = "Speech recognition is not available on this device"
            return
        }
        if (!hasPermission) {
            errorMessage = "Microphone permission is required for dictation"
            return
        }
        stop()
        // New session: the transcript only holds the new speech. The text that was
        // already in the composer is kept by the caller as the base.
        transcript = ""
        baseText = ""
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.forLanguageTag(languageTag))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        val instance = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (instance == null) {
            errorMessage = "Could not start the speech recognizer"
            return
        }
        recognizer = instance
        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                isFinalizing = true
            }

            override fun onError(error: Int) {
                isListening = false
                isFinalizing = false
                errorMessage = when (error) {
                    SpeechRecognizer.ERROR_NETWORK -> "Network error while recognizing speech"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission denied"
                    SpeechRecognizer.ERROR_CLIENT -> "Speech recognition client error"
                    else -> "Speech recognition failed ($error)"
                }
            }

            override fun onResults(results: Bundle?) {
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                isListening = false
                isFinalizing = false
                if (text.isNotBlank()) {
                    transcript = joinTranscript(baseText, text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (text.isNotBlank()) {
                    transcript = joinTranscript(baseText, text)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        runCatching { instance.startListening(intent) }.onFailure {
            errorMessage = "Could not start dictation: ${it.message}"
        }
        isListening = true
        errorMessage = null
    }

    fun stop() {
        recognizer?.let { instance ->
            // SpeechRecognizer.stop() is not exposed in the public SDK stub, so the
            // recognizer is cancelled. The transcript captured so far is kept.
            runCatching { instance.cancel() }
        }
        recognizer = null
        isListening = false
        isFinalizing = false
    }

    fun cancel() {
        stop()
        transcript = ""
        baseText = ""
    }

    fun clearError() {
        errorMessage = null
    }

    private fun joinTranscript(base: String, addition: String): String {
        val head = base.trimEnd()
        if (head.isEmpty()) return addition
        return "$head $addition"
    }
}

/** Remembers a [PlatformSpeechState] bound to the current composition. */
@Composable
fun rememberPlatformSpeechState(): PlatformSpeechState {
    val context = LocalContext.current
    val state = remember(context) { PlatformSpeechState(context.applicationContext) }
    DisposableEffect(state) {
        onDispose { state.stop() }
    }
    return state
}
