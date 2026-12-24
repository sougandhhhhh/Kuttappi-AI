package com.daykeeper.voice.tts

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidTtsEngine @Inject constructor(
    @ApplicationContext context: Context
) : VoiceOutputEngine, TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var malayalamSupported = false
    private var pendingMessage: String? = null

    private var currentOnStart: (() -> Unit)? = null
    private var currentOnDone: (() -> Unit)? = null
    private var currentOnError: (() -> Unit)? = null

    override val isMalayalamAvailable: Boolean
        get() = malayalamSupported

    override var statusMessage: String? = null
        private set

    init {
        tts = TextToSpeech(context, this)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ready = false
            malayalamSupported = false
            statusMessage = "TTS engine unavailable on this device."
            return
        }

        val engine = tts ?: return
        val mlLocale = Locale("ml", "IN")
        val mlResult = engine.isLanguageAvailable(mlLocale)

        if (mlResult >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = mlLocale
            malayalamSupported = true
            statusMessage = null
        } else {
            val mlGeneric = engine.isLanguageAvailable(Locale("ml"))
            if (mlGeneric >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = Locale("ml")
                malayalamSupported = true
                statusMessage = null
            } else {
                // Honest reporting — do not pretend Malayalam TTS is installed
                malayalamSupported = false
                statusMessage = "Malayalam voice pack is not installed on this device."
                engine.language = Locale("en", "IN")
            }
        }

        engine.setSpeechRate(0.95f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                currentOnStart?.invoke()
            }

            override fun onDone(utteranceId: String?) {
                currentOnDone?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                currentOnError?.invoke()
            }
        })
        ready = true
        pendingMessage?.let {
            pendingMessage = null
            speak(it, currentOnStart ?: {}, currentOnDone ?: {}, currentOnError ?: {})
        }
    }

    override fun speak(
        text: String,
        onStart: () -> Unit,
        onDone: () -> Unit,
        onError: () -> Unit
    ) {
        currentOnStart = onStart
        currentOnDone = onDone
        currentOnError = onError

        if (!ready) {
            pendingMessage = text
            return
        }

        val engine = tts
        if (engine == null) {
            onError()
            return
        }

        val params = Bundle()
        val id = UUID.randomUUID().toString()
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, id)
        if (res != TextToSpeech.SUCCESS) {
            onError()
        }
    }

    override fun setPreferredLanguage(isMalayalam: Boolean) {
        val engine = tts ?: return
        if (!ready) return
        runCatching {
            if (isMalayalam && malayalamSupported) {
                val mlLocale = Locale("ml", "IN")
                engine.language = if (engine.isLanguageAvailable(mlLocale) >= TextToSpeech.LANG_AVAILABLE) {
                    mlLocale
                } else {
                    Locale("ml")
                }
            } else {
                engine.language = Locale("en", "IN")
            }
        }
    }

    override fun stop() {
        runCatching { tts?.stop() }
    }

    override fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        ready = false
    }
}
