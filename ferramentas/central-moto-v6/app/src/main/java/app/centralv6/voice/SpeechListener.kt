package app.centralv6.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import app.centralv6.core.EventLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reconhecimento de fala em pt-BR pelo serviço de voz do Android (normalmente o Google).
 * Deixa o serviço escolher entre online e offline: pedir "só offline" falha quando o
 * pacote de português não está baixado no celular.
 * Deve ser usado na thread principal.
 */
class SpeechListener(private val context: Context) {
    fun available() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Último erro do reconhecedor (null = sem erro). 12/13 = idioma indisponível no serviço. */
    var lastError: Int? = null
        private set

    /** Devolve as alternativas reconhecidas (a mais provável primeiro) ou lista vazia. */
    suspend fun listen(timeoutMs: Long = 10_000): List<String> {
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        val result = CompletableDeferred<List<String>>()
        lastError = null
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                result.complete(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
            }
            override fun onError(error: Int) {
                lastError = error
                if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    EventLog.add("Reconhecimento de voz: erro $error")
                }
                result.complete(emptyList())
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
        }
        return try {
            recognizer.startListening(intent)
            withTimeoutOrNull(timeoutMs) { result.await() } ?: emptyList()
        } finally {
            recognizer.destroy()
        }
    }
}
