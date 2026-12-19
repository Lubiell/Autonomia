package app.centralv6.buttons

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.view.KeyEvent
import androidx.core.content.ContextCompat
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
    private var keys: KeySession? = null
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
            // No Diagnóstico: de quanto para quanto, e de qual som (separa o botão − do intercom mexendo no volume).
            val name = when (type) { AudioManager.STREAM_MUSIC -> "música"; STREAM_BLUETOOTH_SCO -> "Bluetooth de voz"; else -> "ligação" }
            EventLog.add("Teste dos botões: volume mudou ($name: $before → $now)")
            onSignal(if (now > before) Signal.VOLUME_UP else Signal.VOLUME_DOWN)
        }
    }

    fun start() {
        requestFocus()
        keys = KeySession(context, "CentralV6TesteBotoes") { signal, keyCode ->
            keyCode?.let { EventLog.add("Teste dos botões: tecla ${KeyEvent.keyCodeToString(it)}") }
            onSignal(signal)
        }.also { if (!it.start()) EventLog.add("Teste dos botões: não consegui tocar o silêncio") }
        ContextCompat.registerReceiver(context, volumeReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        receiverOn = true
        EventLog.add("Teste dos botões: a Central V6 está recebendo as teclas do capacete")
    }

    fun stop() {
        if (receiverOn) { runCatching { context.unregisterReceiver(volumeReceiver) }; receiverOn = false }
        keys?.stop()
        keys = null
        abandonFocus()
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
