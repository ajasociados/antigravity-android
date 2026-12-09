package com.antigravity.mobile.ui

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class SpeechSpeaker(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false

    private val _speakingMessageId = MutableStateFlow<String?>(null)
    val speakingMessageId: StateFlow<String?> = _speakingMessageId.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val lang = tts?.setLanguage(Locale.forLanguageTag("es-ES"))
                ready = lang != TextToSpeech.LANG_MISSING_DATA &&
                    lang != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ready) {
                    tts?.setLanguage(Locale.getDefault())
                    ready = true
                }
            }
        }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {
                    _speakingMessageId.value = null
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _speakingMessageId.value = null
                }
            })
        }
    }

    fun toggleSpeak(messageId: String, markdownText: String) {
        if (_speakingMessageId.value == messageId) {
            stop()
            return
        }
        if (!ready) return
        val cleanText = sanitizeForSpeech(markdownText)
        if (cleanText.isBlank()) return
        _speakingMessageId.value = messageId
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, messageId)
    }

    fun stop() {
        tts?.stop()
        _speakingMessageId.value = null
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        _speakingMessageId.value = null
    }

    private fun sanitizeForSpeech(markdown: String): String {
        val withoutCodeBlocks = markdown.replace(Regex("```[\\s\\S]*?```"), ". Te dejé el código en pantalla. ")
        return withoutCodeBlocks
            .replace(Regex("[#*`>]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
