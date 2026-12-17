package app.centralv6.buttons

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.view.KeyEvent
import androidx.core.content.IntentCompat

/**
 * Sessão de mídia "tocando" + som mudo: o Android entrega as teclas de música do capacete ao app
 * que tocou por último e tem sessão ativa, então elas passam a chegar à Central V6.
 * Usada pelo teste dos botões e pelas funções dos botões no Modo viagem.
 * [onKey] recebe o sinal e o código da tecla (null quando o Android manda a ação sem tecla).
 */
internal class KeySession(
    private val context: Context,
    private val name: String,
    private val onKey: (Signal, Int?) -> Unit,
) {
    private var session: MediaSession? = null
    private var silence: AudioTrack? = null

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val ev = IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            // Só o aperto: segurar repete o evento "apertado", e o soltar não conta.
            if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) onKey(ButtonPlan.signalForKey(ev.keyCode), ev.keyCode)
            return true
        }
        // Alguns Android passam o comando do Bluetooth direto como ação, sem tecla.
        override fun onPlay() = onKey(Signal.PLAY, null)
        override fun onPause() = onKey(Signal.PAUSE, null)
        override fun onSkipToNext() = onKey(Signal.NEXT, null)
        override fun onSkipToPrevious() = onKey(Signal.PREVIOUS, null)
        override fun onStop() = onKey(Signal.STOP, null)
        override fun onFastForward() = onKey(Signal.FAST_FORWARD, null)
        override fun onRewind() = onKey(Signal.REWIND, null)
    }

    /** false = a sessão abriu, mas o som mudo não tocou (as teclas podem não chegar). */
    fun start(): Boolean {
        session = MediaSession(context, name).apply {
            setCallback(callback)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 26) setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setPlaybackState(playingState())
            isActive = true
        }
        silence = silentTrack()
        return silence != null
    }

    fun stop() {
        stopSilence()
        session?.let { it.isActive = false; it.release() }
        session = null
    }

    /** Sai da frente (não recebe teclas nem toca) ou volta a receber. */
    fun setActive(on: Boolean) {
        session?.isActive = on
        if (on) restartSilence() else stopSilence()
    }

    /** Recomeça o som mudo: volta a ser "o último que tocou", para as teclas voltarem para cá. */
    fun restartSilence() {
        val s = session ?: return
        stopSilence()
        silence = silentTrack()
        s.setPlaybackState(playingState())
    }

    private fun stopSilence() {
        silence?.let { runCatching { it.stop() }; it.release() }
        silence = null
    }
}

/** Ponte com a tela de voz: durante o teste, o botão do assistente é registrado em vez de abrir o assistente. */
object ButtonTestBus {
    @Volatile var onAssistant: (() -> Unit)? = null
}

/** Silêncio em loop (meio segundo repetido). null = o aparelho não deixou criar o som. */
private fun silentTrack(): AudioTrack? {
    val rate = 44_100
    val frames = rate / 2
    val bytes = frames * 2 * 2 // estéreo, 16 bits
    val track = runCatching {
        AudioTrack(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build(),
            bytes, AudioTrack.MODE_STATIC, AudioManager.AUDIO_SESSION_ID_GENERATE,
        )
    }.getOrNull() ?: return null
    track.write(ShortArray(frames * 2), 0, frames * 2)
    track.setLoopPoints(0, frames, -1)
    return if (runCatching { track.play() }.isSuccess) track else { track.release(); null }
}

/** Estado anunciado: "tocando", aceitando todas as teclas. */
private fun playingState(): PlaybackState = PlaybackState.Builder()
    .setActions(
        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND,
    )
    .setState(PlaybackState.STATE_PLAYING, 0, 1f)
    .build()
