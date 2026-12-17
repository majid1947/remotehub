package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Backup for phones where the system voice screen (RecognizerIntent) is missing: listens inside the app
 * with Android's SpeechRecognizer. Needs the microphone permission and a speech service (Google app).
 * Must be used from the main thread.
 */
class SpeechCapture(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(onHeard: (List<String>) -> Unit, onFailure: (String) -> Unit) {
        stop()
        val speech = try {
            SpeechRecognizer.createSpeechRecognizer(context)
        } catch (e: Exception) {
            onFailure(UNAVAILABLE_MESSAGE)
            return
        }
        recognizer = speech
        speech.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onResults(results: Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                stop()
                if (heard.isEmpty()) onFailure("I did not hear anything. Try again.") else onHeard(heard)
            }

            override fun onError(error: Int) {
                stop()
                onFailure(
                    when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I did not hear anything. Try again."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice needs an internet connection."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Allow the microphone to use voice commands."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice is busy. Try again in a moment."
                        else -> UNAVAILABLE_MESSAGE
                    }
                )
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        try {
            speech.startListening(intent)
        } catch (e: Exception) {
            stop()
            onFailure(UNAVAILABLE_MESSAGE)
        }
    }

    fun stop() {
        recognizer?.let {
            runCatching { it.cancel() }
            runCatching { it.destroy() }
        }
        recognizer = null
    }

    companion object {
        const val UNAVAILABLE_MESSAGE =
            "Voice needs the Google app (speech recognition). Install or enable it, then try again."
    }
}
