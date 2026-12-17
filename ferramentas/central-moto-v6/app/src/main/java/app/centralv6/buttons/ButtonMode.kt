package app.centralv6.buttons

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.core.content.IntentCompat
import app.centralv6.calls.CallManager
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.voice.Command
import app.centralv6.voice.VoiceSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * Botões do capacete com a tela desligada, dentro do Modo viagem.
 *
 * O Android entrega as teclas de música do capacete (tocar/pausar, próxima, anterior) ao app que
 * tocou som por último e tem sessão de mídia ativa. Por isso a Central V6 mantém uma sessão
 * "tocando" e um som mudo: recebe as teclas, faz a função escolhida para cada uma na tela
 * "Funções dos botões" e repassa o resto ao app de música. Quando o app de música volta a tocar
 * (ele passa a ser "o último que tocou"), o som mudo recomeça para as teclas voltarem para cá.
 *
 * O assistente aberto por aqui roda sem tela, no próprio serviço (microfone liberado pelo tipo
 * "microfone" do Modo viagem), então funciona com a tela desligada.
 */
class ButtonMode(private val context: Context, private val scope: CoroutineScope, private val micReady: () -> Boolean) {
    private val app = context.central
    private val audio = context.getSystemService(AudioManager::class.java)
    private var session: MediaSession? = null
    private var silence: AudioTrack? = null
    private var pendingToggle: Job? = null
    private var voiceJob: Job? = null
    /** O pedido em andamento foi aberto pelo botão do assistente (apertar de novo cancela). */
    private var voiceIsAssistant = false
    private var watchJob: Job? = null
    /** Até quando as teclas que chegam são as que nós mesmos mandamos ao app de música (ignoradas). */
    private var bypassUntil = 0L
    private var paused = false
    private val bypass: (Int) -> Boolean = { sendAround(it) }

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            val ev = IntentCompat.getParcelableExtra(mediaButtonIntent, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java) ?: return false
            // Só o aperto: segurar repete o evento "apertado", e o soltar não conta.
            if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
                // No Diagnóstico: mostra se os botões do capacete chegam (também com a tela desligada).
                EventLog.add("Botões do capacete: chegou ${KeyEvent.keyCodeToString(ev.keyCode)}")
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
    }

    /** false = não ligou (falta o acesso a notificações, sem ele não dá para repassar a música). */
    fun start(): Boolean {
        if (!Permissions.notificationAccess(context)) {
            EventLog.add("Botões do capacete: falta liberar o acesso a notificações da Central V6 (para repassar a música)")
            return false
        }
        session = MediaSession(context, "CentralV6Botoes").apply {
            setCallback(callback)
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 26) setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setPlaybackState(playingState())
            isActive = true
        }
        startSilence()
        app.media.keyBypass = bypass
        current = this
        // App de música voltou a tocar: as teclas iriam para ele. Recomeça o som mudo logo depois.
        watchJob = scope.launch {
            app.media.now.map { it.playing }.distinctUntilChanged().filter { it }.collect {
                delay(800)
                reassert()
            }
        }
        EventLog.add("Botões do capacete: ligados (funcionam com a tela desligada)")
        return true
    }

    fun stop() {
        watchJob?.cancel()
        pendingToggle?.cancel()
        voiceJob?.cancel()
        if (app.media.keyBypass === bypass) app.media.keyBypass = null
        stopSilence()
        session?.let { it.isActive = false; it.release() }
        session = null
        if (current === this) current = null
        EventLog.add("Botões do capacete: desligados")
    }

    /** Teste dos botões aberto: ele recebe as teclas; aqui fica quieto até o fim do teste. */
    fun pauseForTest() {
        paused = true
        session?.isActive = false
        stopSilence()
    }

    fun resumeAfterTest() {
        paused = false
        session?.isActive = true
        reassert()
    }

    /** Volta a ser "o último que tocou", para as teclas do capacete chegarem aqui. */
    private fun reassert() {
        val s = session ?: return
        if (paused || SystemClock.uptimeMillis() < bypassUntil) return
        stopSilence()
        startSilence()
        s.setPlaybackState(playingState())
    }

    private fun startSilence() {
        silence = silentTrack() ?: run { EventLog.add("Botões do capacete: não consegui tocar o som mudo"); null }
    }

    private fun stopSilence() {
        silence?.let { runCatching { it.stop() }; it.release() }
        silence = null
    }

    private fun onSignal(signal: Signal) {
        if (paused || ButtonTestBus.onAssistant != null) return
        if (SystemClock.uptimeMillis() < bypassUntil) {
            EventLog.add("Botões do capacete: nenhum app de música recebeu a tecla")
            return
        }
        val slot = ButtonFunctions.slotFor(signal) ?: return
        if (slot == ButtonSlot.TOGGLE && ButtonFunctions.wantsDouble(app.settings.current.buttonActions)) {
            val pending = pendingToggle
            if (pending?.isActive == true) {
                pending.cancel()
                pendingToggle = null
                run(ButtonSlot.TOGGLE_DOUBLE, signal)
            } else {
                pendingToggle = scope.launch {
                    delay(ButtonFunctions.DOUBLE_TAP_MS)
                    pendingToggle = null
                    run(ButtonSlot.TOGGLE, signal)
                }
            }
            return
        }
        run(slot, signal)
    }

    private fun run(slot: ButtonSlot, signal: Signal) {
        val s = app.settings.current
        val action = s.buttonActions[slot] ?: ButtonAction.DEFAULT
        EventLog.add("Botão do capacete: ${slot.label} → ${ButtonFunctions.actionLabel(slot, action)}")
        // Em ligação, só música: nada de abrir o assistente ou falar por cima.
        if (app.calls.phase() != CallManager.Phase.IDLE && action != ButtonAction.DEFAULT && !ButtonFunctions.isMusicOnly(action)) {
            EventLog.add("Botão do capacete: ignorado durante a ligação")
            return
        }
        when (action) {
            ButtonAction.DEFAULT -> when (slot) {
                ButtonSlot.ASSISTANT -> voice(null)
                ButtonSlot.TOGGLE_DOUBLE -> { forward(signal); forward(signal) }
                else -> forward(signal)
            }
            ButtonAction.ASSISTANT -> voice(null)
            ButtonAction.NOTHING -> Unit
            else -> {
                val cmd = ButtonFunctions.commandFor(action, s.roadMode, app.media.isPlaying) ?: return
                if (ButtonFunctions.isMusicOnly(action)) music(cmd) else voice(cmd)
            }
        }
    }

    /** O normal: a mesma tecla vai para o app de música. */
    private fun forward(signal: Signal) {
        val m = app.media
        when (signal) {
            Signal.PLAY -> m.play()
            Signal.PAUSE -> m.pause()
            Signal.PLAY_PAUSE -> m.togglePlay()
            Signal.NEXT -> m.next()
            Signal.PREVIOUS -> m.previous()
            Signal.STOP -> m.stop()
            Signal.FAST_FORWARD -> m.fastForward()
            Signal.REWIND -> m.rewind()
            else -> Unit
        }
    }

    private fun music(cmd: Command) {
        val m = app.media
        when (cmd) {
            Command.Play -> m.play()
            Command.Pause -> m.pause()
            Command.Next -> m.next()
            Command.Previous -> m.previous()
            Command.VolumeUp -> m.volumeUp()
            Command.VolumeDown -> m.volumeDown()
            else -> Unit
        }
    }

    /**
     * Assistente sem tela. Apertar o botão do assistente de novo com ele ouvindo cancela; qualquer
     * outro pedido troca o que estiver em andamento pelo novo.
     */
    private fun voice(initial: Command?) {
        val running = voiceJob?.takeIf { it.isActive }
        val cancelOnly = running != null && initial == null && voiceIsAssistant
        if (running != null) app.speaker.stop()
        voiceIsAssistant = initial == null
        voiceJob = scope.launch {
            running?.cancelAndJoin()
            if (cancelOnly) {
                EventLog.add("Assistente cancelado pelo botão do capacete")
                return@launch
            }
            val me = coroutineContext.job
            try {
                // Tela do assistente aberta (botão de telefone do capacete): ela fecha e este segue.
                VoiceSession.claim(this@ButtonMode) { me.cancelAndJoin() }
                if (initial == null) {
                    val screenOff = context.getSystemService(PowerManager::class.java)?.isInteractive == false
                    EventLog.add("Assistente acionado (botão do capacete no Modo viagem${if (screenOff) ", tela desligada" else ""})")
                    if (!micReady()) EventLog.add("Aviso: microfone com a tela desligada não liberado; desligue e ligue o Modo viagem com o app aberto")
                }
                VoiceSession(context).run(initial)
            } finally {
                VoiceSession.release(this@ButtonMode)
            }
        }
    }

    /**
     * Sem player visível (nenhum app de música aberto): a tecla mandada daqui voltaria para nós.
     * Sai da frente por um instante para o Android entregar a tecla ao último app de música.
     */
    private fun sendAround(code: Int): Boolean {
        val s = session ?: return false
        EventLog.add("Botões do capacete: nenhum player aberto; mandei ${KeyEvent.keyCodeToString(code)} ao último app de música")
        bypassUntil = SystemClock.uptimeMillis() + BYPASS_MS
        s.isActive = false
        stopSilence()
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        scope.launch {
            delay(BYPASS_MS)
            if (session === s && !paused) {
                s.isActive = true
                reassert()
            }
        }
        return true
    }

    companion object {
        private const val BYPASS_MS = 1_500L
        /** O modo ligado agora (null = desligado). Usado pelo teste dos botões para dar licença. */
        var current: ButtonMode? = null
            private set
    }
}
