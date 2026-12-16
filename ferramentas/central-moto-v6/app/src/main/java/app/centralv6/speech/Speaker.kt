package app.centralv6.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import app.centralv6.core.EventLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Fala em português pelo intercomunicador (TTS do Android).
 * Abaixa a música enquanto fala (foco de áudio "duck") e devolve o volume ao terminar.
 * No Modo estrada ([SpeechStyle]) fala mais devagar e pausa a música em vez de abaixar.
 * Nunca mexe no volume do aparelho: aumentar volume no capacete arrisca o ouvido.
 */
class Speaker(context: Context, private val roadMode: () -> Boolean = { false }) : TextToSpeech.OnInitListener {
    /** MEDIA: sai pelo canal de música (A2DP). CALL: sai pelo canal de voz (SCO), usado durante o assistente. */
    enum class Route { MEDIA, CALL }

    private val audio = context.getSystemService(AudioManager::class.java)
    private val tts = TextToSpeech(context.applicationContext, this)
    private var ready = false
    private val readySignal = CompletableDeferred<Unit>()
    private val pending = mutableListOf<Pair<String, Route>>()
    private val waiters = ConcurrentHashMap<String, CompletableDeferred<Unit>>()
    private val counter = AtomicInteger()
    private val active = AtomicInteger()
    // newSetFromMap e não newKeySet: este só existe a partir do Android 7.
    private val inFlight: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap())
    private var focusRequest: Any? = null // AudioFocusRequest (8.0+) ou o listener da API antiga
    private val legacyFocusListener = AudioManager.OnAudioFocusChangeListener { }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            EventLog.add("Erro: voz do Android (TTS) não iniciou")
            return
        }
        val r = tts.setLanguage(Locale.forLanguageTag("pt-BR"))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            EventLog.add("Aviso: voz em português não instalada no Android (Configurações > Saída de texto para fala)")
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) {}
            override fun onDone(id: String) = finished(id)
            @Suppress("OVERRIDE_DEPRECATION") override fun onError(id: String) { finished(id) }
            override fun onError(id: String, errorCode: Int) = finished(id)
        })
        ready = true
        readySignal.complete(Unit)
        pending.toList().forEach { (t, route) -> speak(t, route) }
        pending.clear()
    }

    fun speak(text: String, route: Route = Route.MEDIA): String? {
        if (!ready) { pending += text to route; return null }
        val id = "u${counter.incrementAndGet()}"
        val usage = if (route == Route.CALL) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE
        val attrs = AudioAttributes.Builder().setUsage(usage).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        val style = SpeechStyle.of(roadMode())
        tts.setAudioAttributes(attrs)
        tts.setSpeechRate(style.rate)
        inFlight += id
        if (active.getAndIncrement() == 0) requestFocus(attrs, style.pauseMusic)
        if (tts.speak(text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) {
            finished(id)
            return null
        }
        return id
    }

    /** Fala e espera terminar (no máximo 20 s), para depois abrir o microfone. */
    suspend fun speakAndWait(text: String, route: Route = Route.MEDIA) {
        // Abertura a frio: o TTS leva até alguns segundos para iniciar; sem esperar, a fala sairia
        // por cima do microfone já aberto.
        withTimeoutOrNull(4_000) { readySignal.await() }
        val id = speak(text, route) ?: return
        val d = CompletableDeferred<Unit>()
        waiters[id] = d
        if (id !in inFlight) { waiters.remove(id); return } // terminou antes de registrar a espera
        if (withTimeoutOrNull(20_000) { d.await() } == null) {
            // TTS travado: sem isso o foco nunca volta e a música fica pausada (Modo estrada).
            EventLog.add("Aviso: a fala demorou demais; devolvendo o som")
            finished(id)
        }
        waiters.remove(id)
    }

    fun stop() { tts.stop(); inFlight.clear(); active.set(0); abandonFocus() }

    // Pausa da música enquanto o assistente ouve: pedido de foco separado do da fala, para
    // a fala (que pede e solta o foco a cada frase) não devolver a música no meio da escuta.
    private val assistantFocusListener = AudioManager.OnAudioFocusChangeListener { }
    private var assistantFocus: Any? = null

    /**
     * Pausa a música (o app de música pausa e retoma sozinho) enquanto o assistente fala e ouve:
     * com a música tocando, o microfone do capacete ouve a música junto e o comando não é entendido.
     */
    fun holdMusic() {
        if (assistantFocus != null) return
        if (Build.VERSION.SDK_INT >= 26) {
            val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(assistantFocusListener).build()
            if (audio.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) assistantFocus = req
        } else {
            @Suppress("DEPRECATION")
            if (audio.requestAudioFocus(assistantFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                assistantFocus = assistantFocusListener
            }
        }
    }

    /** Solta a pausa: a música que tocava antes volta (ou o comando já trocou o que toca). */
    fun releaseMusic() {
        when (val f = assistantFocus) {
            null -> return
            is AudioManager.OnAudioFocusChangeListener -> @Suppress("DEPRECATION") audio.abandonAudioFocus(f)
            else -> if (Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest(f as AudioFocusRequest)
        }
        assistantFocus = null
    }

    /** Bipe curto antes de abrir o microfone (Modo estrada), no mesmo canal da fala. */
    suspend fun beepIfRoadMode(route: Route) {
        if (!SpeechStyle.of(roadMode()).beepBeforeListening) return
        val stream = if (route == Route.CALL) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
        val tone = runCatching { ToneGenerator(stream, 90) }.getOrNull() ?: return
        try {
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 180)
            delay(300) // termina antes do reconhecimento começar, para não ser ouvido como fala
        } finally {
            tone.release()
        }
    }

    private fun finished(id: String) {
        waiters.remove(id)?.complete(Unit)
        if (!inFlight.remove(id)) return // já contado (timeout e depois onDone)
        if (active.decrementAndGet() <= 0) { active.set(0); abandonFocus() }
    }

    private fun requestFocus(attrs: AudioAttributes, pauseMusic: Boolean) {
        // GAIN_TRANSIENT: o app de música pausa e retoma sozinho; MAY_DUCK: só abaixa.
        val gain = if (pauseMusic) AudioManager.AUDIOFOCUS_GAIN_TRANSIENT else AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
        if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(gain).setAudioAttributes(attrs).build()
            focusRequest = req
            audio.requestAudioFocus(req)
        } else {
            val stream = if (attrs.usage == AudioAttributes.USAGE_VOICE_COMMUNICATION) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
            focusRequest = legacyFocusListener
            @Suppress("DEPRECATION")
            audio.requestAudioFocus(legacyFocusListener, stream, gain)
        }
    }

    private fun abandonFocus() {
        when (val f = focusRequest) {
            null -> {}
            is AudioManager.OnAudioFocusChangeListener -> @Suppress("DEPRECATION") audio.abandonAudioFocus(f)
            else -> if (Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest(f as AudioFocusRequest)
        }
        focusRequest = null
    }
}
