package app.centralv6.buttons

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import app.centralv6.core.EventLog

/**
 * Durante o teste dos botões, a Central V6 fica no lugar do player de música para receber as
 * teclas que o capacete manda (o Android entrega play/próxima/anterior só ao app que tocou por
 * último): pausa o app de música, abre uma sessão de mídia própria e toca silêncio.
 * Também ouve mudanças de volume e o botão do assistente (que abre a tela de voz).
 * Tudo é desfeito em [stop]: a música do outro app volta sozinha.
 */
class ButtonCapture(private val context: Context, private val onSignal: (Signal) -> Unit) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var session: MediaSession? = null
    private var silence: AudioTrack? = null
    private var focus: Any? = null
    private val focusListener = AudioManager.OnAudioFocusChangeListener { }
    private var receiverOn = false

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val type = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
            if (type != AudioManager.STREAM_MUSIC && type != STREAM_BLUETOOTH_SCO && type != AudioManager.STREAM_VOICE_CALL) return
            val now = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
            val before = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)
            if (now < 0 || before < 0 || now == before) return
            onSignal(if (now > before) Signal.VOLUME_UP else Signal.VOLUME_DOWN)
        }
    }

    fun start() {
        requestFocus()
        session = MediaSession(context, "CentralV6TesteBotoes").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val ev = IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
                    // Só o aperto: segurar repete o evento "apertado", e o soltar não conta.
                    if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
                        EventLog.add("Teste dos botões: tecla ${KeyEvent.keyCodeToString(ev.keyCode)}")
                        onSignal(ButtonPlan.signalForKey(ev.keyCode))
                    }
                    return true
                }
                // Alguns Android passam o comando do Bluetooth direto como ação, sem tecla.
                override fun onPlay() = onSignal(Signal.PLAY)
                override fun onPause() = onSignal(Signal.PAUSE)
                override fun onSkipToNext() = onSignal(Signal.NEXT)
                override fun onSkipToPrevious() = onSignal(Signal.PREVIOUS)
                override fun onStop() = onSignal(Signal.STOP)
                override fun onFastForward() = onSignal(Signal.FAST_FORWARD)
                override fun onRewind() = onSignal(Signal.REWIND)
            })
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 26) setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setPlaybackState(playingState())
            isActive = true
        }
        startSilence()
        ContextCompat.registerReceiver(context, volumeReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        receiverOn = true
        EventLog.add("Teste dos botões: a Central V6 está recebendo as teclas do capacete")
    }

    fun stop() {
        if (receiverOn) { runCatching { context.unregisterReceiver(volumeReceiver) }; receiverOn = false }
        silence?.let { runCatching { it.stop() }; it.release() }
        silence = null
        session?.let { it.isActive = false; it.release() }
        session = null
        abandonFocus()
    }

    private fun startSilence() {
        silence = silentTrack() ?: run { EventLog.add("Teste dos botões: não consegui tocar o silêncio"); null }
    }

    private fun requestFocus() {
        if (Build.VERSION.SDK_INT >= 26) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setOnAudioFocusChangeListener(focusListener).build()
            audio.requestAudioFocus(req)
            focus = req
        } else {
            @Suppress("DEPRECATION")
            audio.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            focus = focusListener
        }
    }

    private fun abandonFocus() {
        when (val f = focus) {
            null -> return
            is AudioManager.OnAudioFocusChangeListener -> @Suppress("DEPRECATION") audio.abandonAudioFocus(f)
            else -> if (Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest(f as AudioFocusRequest)
        }
        focus = null
    }

    companion object {
        /** AudioManager.STREAM_BLUETOOTH_SCO é escondido no SDK; o valor é 6. */
        private const val STREAM_BLUETOOTH_SCO = 6
    }
}

/**
 * Silêncio em loop (meio segundo repetido): para o Android, a Central V6 passa a ser o app que está
 * tocando e recebe as teclas de mídia. null = o aparelho não deixou criar o som.
 */
internal fun silentTrack(): AudioTrack? {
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

/** Ponte com a tela de voz: durante o teste, o botão do assistente é registrado em vez de abrir o assistente. */
object ButtonTestBus {
    @Volatile var onAssistant: (() -> Unit)? = null
}

/** Estado da sessão de mídia de teclas que a Central V6 anuncia: "tocando", aceitando todas as teclas. */
internal fun playingState(): PlaybackState = PlaybackState.Builder()
    .setActions(
        PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP or
            PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND,
    )
    .setState(PlaybackState.STATE_PLAYING, 0, 1f)
    .build()
