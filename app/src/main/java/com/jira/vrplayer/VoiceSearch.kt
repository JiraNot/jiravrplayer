package com.jira.vrplayer

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

internal class VoiceSearch(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null

    fun start(status: (String) -> Unit, result: (String) -> Unit) {
        cancel()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            status("Voice search is unavailable on this phone")
            return
        }
        listen(
            Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context),
            status, result
        )
    }

    private fun listen(local: Boolean, status: (String) -> Unit, result: (String) -> Unit) {
        val engine = if (local && Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = engine
        engine.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (recognizer === engine) status("Listening…")
            }
            override fun onEndOfSpeech() {
                if (recognizer === engine) status("Recognizing…")
            }
            override fun onResults(results: Bundle?) {
                if (recognizer !== engine) return
                val words = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()?.trim().orEmpty()
                cancel()
                if (words.isEmpty()) status("No speech recognized. Try again.") else result(words)
            }
            override fun onError(error: Int) {
                if (recognizer !== engine) return
                cancel()
                if (local && error in listOf(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_CLIENT)) {
                    listen(false, status, result)
                } else {
                    status(when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed"
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized. Try again."
                        else -> "Voice search could not start. Try again or type."
                    })
                }
            }
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        status("Starting microphone…")
        engine.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        })
    }

    fun cancel() {
        val engine = recognizer ?: return
        recognizer = null
        engine.cancel()
        engine.destroy()
    }
}
