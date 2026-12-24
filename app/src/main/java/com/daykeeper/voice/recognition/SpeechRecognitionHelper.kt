package com.daykeeper.voice.recognition

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import javax.inject.Inject
import javax.inject.Singleton

class SpeechRecognitionHelper(
    private val context: Context
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var currentCallback: Callback? = null

    interface Callback {
        fun onResult(text: String)
        fun onError(error: String)
    }

    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun requestPermission() {
        if (context is Activity) {
            ActivityCompat.requestPermissions(
                context as Activity,
                arrayOf(android.Manifest.permission.RECORD_AUDIO),
                1001
            )
        }
    }

    fun isRecognitionAvailable(): Boolean {
        return SpeechRecognizer.isRecognitionAvailable(context)
    }

    fun getSupportedLanguages(): List<String> {
        // This would query the recognizer for supported languages
        return listOf("en-US", "en-IN", "ml-IN", "hi-IN")
    }

    fun startListening(
        language: String = "en-US",
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        startListening(
            language = language,
            callback = object : Callback {
                override fun onResult(text: String) = onResult(text)
                override fun onError(error: String) = onError(error)
            }
        )
    }

    fun startListening(language: String = "en-US", callback: Callback) {
        if (!hasPermission()) {
            callback.onError("Microphone permission not granted")
            return
        }

        if (speechRecognizer != null) {
            speechRecognizer?.destroy()
        }

        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        currentCallback = callback

        val listener = object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) {}

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                val errorMessage = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                    SpeechRecognizer.ERROR_NETWORK -> "Network error"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech detected"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognition service busy"
                    SpeechRecognizer.ERROR_SERVER -> "Server error"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
                    else -> "Unknown error: $error"
                }
                callback.onError(errorMessage)
                destroy()
            }

            override fun onResults(results: android.os.Bundle) {
                val matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (matches != null && matches.isNotEmpty()) {
                    val bestMatch = matches[0]
                    callback.onResult(bestMatch)
                } else {
                    callback.onError("No speech recognized")
                }
                destroy()
            }

            override fun onPartialResults(partialResults: android.os.Bundle) {}

            override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
        }

        speechRecognizer?.setRecognitionListener(listener)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Prefer offline recognition if available
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
        }

        try {
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            callback.onError("Failed to start listening: ${e.message}")
            destroy()
        }
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
        destroy()
    }

    fun cancelListening() {
        speechRecognizer?.cancel()
        destroy()
    }

    private fun destroy() {
        speechRecognizer?.destroy()
        speechRecognizer = null
        currentCallback = null
    }
}