package app.centralv6.buttons

import android.content.Context
import android.os.PowerManager
import android.os.SystemClock
import android.view.KeyEvent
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
    private var keys: KeySession? = null
    private var pendingToggle: Job? = null
    private var voiceJob: Job? = null
    /** O pedido em andamento foi aberto pelo botão do assistente (apertar de novo cancela). */
    private var voiceIsAssistant = false
    private var watchJob: Job? = null
    /** Até quando as teclas que chegam são as que nós mesmos mandamos ao app de música (ignoradas). */
    private var bypassUntil = 0L
    private var paused = false
    /** O teste dos botões viu um aperto que manda dois tocar/pausar (ex.: segurar o B no V6 Plus Riders). */
    private var doubleSeen = false
    /** Quando cada sinal rodou uma função pela última vez (para não rodar duas vezes no mesmo aperto). */
    private val lastRun = mutableMapOf<ButtonSlot, Long>()
    private val bypass: (Int) -> Boolean = { sendAround(it) }

    /** false = não ligou (falta o acesso a notificações, sem ele não dá para repassar a música). */
    fun start(): Boolean {
        if (!Permissions.notificationAccess(context)) {
            EventLog.add("Botões do capacete: falta liberar o acesso a notificações da Central V6 (para repassar a música)")
            return false
        }
        keys = KeySession(context, "CentralV6Botoes") { signal, keyCode ->
            // No Diagnóstico: mostra se os botões do capacete chegam (também com a tela desligada).
            if (keyCode != null) EventLog.add("Botões do capacete: chegou ${KeyEvent.keyCodeToString(keyCode)}")
            onSignal(signal)
        }.also {
            if (!it.start()) EventLog.add("Botões do capacete: não consegui tocar o som mudo")
        }
        app.media.keyBypass = bypass
        doubleSeen = ButtonFunctions.doubleSeen(ButtonTestActivity.load(context))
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
        keys?.stop()
        keys = null
        if (current === this) current = null
        EventLog.add("Botões do capacete: desligados")
    }

    /** Teste dos botões aberto: ele recebe as teclas; aqui fica quieto até o fim do teste. */
    fun pauseForTest() {
        paused = true
        keys?.setActive(false)
    }

    fun resumeAfterTest() {
        paused = false
        doubleSeen = ButtonFunctions.doubleSeen(ButtonTestActivity.load(context))
        keys?.setActive(true)
    }

    /** Volta a ser "o último que tocou", para as teclas do capacete chegarem aqui. */
    private fun reassert() {
        if (paused || SystemClock.uptimeMillis() < bypassUntil) return
        keys?.restartSilence()
    }

    private fun onSignal(signal: Signal) {
        if (paused || ButtonTestBus.onAssistant != null) return
        if (SystemClock.uptimeMillis() < bypassUntil) {
            EventLog.add("Botões do capacete: nenhum app de música recebeu a tecla")
            return
        }
        val slot = ButtonFunctions.slotFor(signal) ?: return
        if (slot == ButtonSlot.TOGGLE && ButtonFunctions.wantsDouble(app.settings.current.buttonActions, doubleSeen)) {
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
        // Alguns botões mandam o mesmo sinal duas vezes num aperto só: a 2ª fecharia o assistente que a 1ª abriu.
        // Só para o que fala ou abre o microfone: apertar "próxima" várias vezes seguidas tem que valer.
        val now = SystemClock.uptimeMillis()
        val guarded = action != ButtonAction.DEFAULT && !ButtonFunctions.isMusicOnly(action)
        if (guarded) {
            val last = lastRun[slot]
            if (last != null && now - last < ButtonFunctions.REPEAT_MS) {
                EventLog.add("Botão do capacete: ${slot.label} repetido no mesmo aperto, ignorado")
                return
            }
        }
        EventLog.add("Botão do capacete: ${slot.label} → ${ButtonFunctions.actionLabel(slot, action)}")
        // Em ligação, só música: nada de abrir o assistente ou falar por cima.
        if (app.calls.phase() != CallManager.Phase.IDLE && action != ButtonAction.DEFAULT && !ButtonFunctions.isMusicOnly(action)) {
            EventLog.add("Botão do capacete: ignorado durante a ligação")
            return
        }
        if (guarded) lastRun[slot] = now
        when (action) {
            // O botão do assistente não chega aqui (vem pela tela de voz), e o toque duplo só é
            // separado quando tem função própria: o normal é sempre repassar a tecla.
            ButtonAction.DEFAULT -> forward(signal)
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
        val k = keys ?: return false
        EventLog.add("Botões do capacete: nenhum player aberto; mandei ${KeyEvent.keyCodeToString(code)} ao último app de música")
        bypassUntil = SystemClock.uptimeMillis() + BYPASS_MS
        k.setActive(false)
        app.media.dispatchKey(code)
        scope.launch {
            delay(BYPASS_MS)
            if (keys === k && !paused) k.setActive(true)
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
