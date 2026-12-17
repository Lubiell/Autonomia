package app.centralv6.voice

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import app.centralv6.buttons.ButtonTestBus
import app.centralv6.central
import app.centralv6.core.Device
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.media.PlaylistChooser
import app.centralv6.speech.Speaker
import app.centralv6.ui.CentralTheme
import app.centralv6.ui.Palette
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select

/**
 * Tela do assistente. Abre quando você segura o botão de telefone do V6 Plus
 * (se a Central V6 for o app escolhido para "comando de voz") ou pelo botão na tela.
 * Fluxo: abre o microfone do capacete -> ouve -> executa -> responde -> fecha.
 */
class VoiceCommandActivity : ComponentActivity() {
    private val status = mutableStateOf("Preparando…")
    private val heard = mutableStateOf("")
    /** Enquanto confirma uma ligação: os botões Sim/Não da tela completam isto. */
    private val tapAnswer = mutableStateOf<CompletableDeferred<Boolean>?>(null)
    /** Enquanto pergunta qual playlist: os nomes e o toque num deles. */
    private val tapPlaylist = mutableStateOf<Pair<List<String>, CompletableDeferred<String>>?>(null)
    private var session: Job? = null
    /** Por onde sai a fala: canal de chamada (SCO) enquanto o microfone do capacete está aberto. */
    private var route = Speaker.Route.MEDIA
    /** Só no emulador: frases de teste, uma por vez de escuta (comando, depois a resposta da pergunta). */
    private var testPhrases: ArrayDeque<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT < 27) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContent {
            CentralTheme {
                Column(
                    Modifier.fillMaxSize().background(Palette.bg).safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(status.value, color = Palette.accent, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Text(heard.value, color = Palette.text, fontSize = 24.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(48.dp))
                    tapAnswer.value?.let { tap ->
                        // Botões grandes para luva: valem junto com a resposta falada.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { tap.complete(true) },
                                modifier = Modifier.weight(1f).height(112.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Palette.ok, contentColor = Color.Black),
                            ) { Text("Sim", fontSize = 30.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { tap.complete(false) },
                                modifier = Modifier.weight(1f).height(112.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Palette.bad, contentColor = Color.White),
                            ) { Text("Não", fontSize = 30.sp, fontWeight = FontWeight.Bold) }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    tapPlaylist.value?.let { (names, tap) ->
                        // Duas por linha: até 6 playlists cabem na tela com botões grandes.
                        names.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { name ->
                                    Button(
                                        onClick = { tap.complete(name) },
                                        modifier = Modifier.weight(1f).height(80.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Color.Black),
                                    ) { Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center) }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Button(
                        onClick = { cancel() },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.cardHigh, contentColor = Palette.text),
                    ) { Text("Cancelar", fontSize = 22.sp) }
                }
            }
        }
        start(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Botão apertado de novo com o pedido anterior ainda terminando (ex.: o Spotify abriu por cima
        // e esta tela ficou atrás, ainda falando): antes o aperto era ignorado e o assistente parecia
        // não responder mais. Agora interrompe o anterior e atende o novo.
        if (session?.isActive == true) {
            EventLog.add("Botão apertado de novo: interrompi o pedido anterior")
            replaced = true
            central.speaker.stop()
        }
        start(intent)
    }

    /** O pedido em andamento foi trocado por um novo: o fim dele não fecha a tela. */
    private var replaced = false

    private fun start(intent: Intent?) {
        // Teste dos botões aberto: o botão do assistente só é registrado lá, sem abrir o assistente.
        ButtonTestBus.onAssistant?.let { mark ->
            EventLog.add("Teste dos botões: chegou o botão do assistente")
            mark()
            finish()
            return
        }
        val origin = if (intent?.action == Intent.ACTION_VOICE_COMMAND) "botão do intercomunicador / comando de voz do sistema" else "tela do app"
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        EventLog.add("Assistente acionado ($origin${if (locked) ", tela bloqueada" else ""})")
        val old = session
        session = lifecycleScope.launch {
            // Espera o anterior fechar o microfone e soltar a música antes de abrir de novo.
            old?.cancelAndJoin()
            replaced = false
            run()
        }
    }

    private suspend fun run() {
        val app = central
        val listener = SpeechListener(this)
        route = Speaker.Route.MEDIA
        try {
            // Pausa a música já: com ela tocando, o microfone ouve a música junto e o pedido não é entendido.
            app.speaker.holdMusic()
            // Só no emulador (teste automático): as frases vêm de um arquivo em vez do microfone,
            // para testar comandos de verdade com a tela bloqueada. Celular de verdade ignora.
            testPhrases = if (Device.isEmulator) {
                File(filesDir, "voice-test.txt").takeIf { it.exists() }?.let { f ->
                    f.readLines().map(String::trim).filter(String::isNotEmpty).also { f.delete() }
                }?.takeIf { it.isNotEmpty() }?.let(::ArrayDeque)
            } else null
            if (testPhrases == null && !Permissions.granted(this, Manifest.permission.RECORD_AUDIO)) {
                status.value = "Sem permissão de microfone"
                app.speaker.speakAndWait("Abra a Central V6 e libere o microfone.")
                return
            }
            if (testPhrases == null && !listener.available()) {
                status.value = "Reconhecimento de voz indisponível"
                app.speaker.speakAndWait("O reconhecimento de voz do Android não está disponível.")
                return
            }
            // Sempre tenta: numa abertura a frio o estado do HFP ainda não chegou, e o Android
            // dá só 5 s para abrirmos o microfone depois do botão do capacete.
            if (Permissions.bluetoothAllowed(this)) {
                status.value = "Abrindo microfone do capacete…"
                if (app.headset.openMic()) route = Speaker.Route.CALL
                else EventLog.add("Microfone do capacete não abriu; usando o do celular")
            }
            // Antes de mexer na música: fecha o microfone do capacete (senão a música sairia pelo canal
            // de chamada), solta a pausa e passa a falar pelo canal de música.
            val executor = CommandExecutor(this) {
                app.headset.closeMic()
                route = Speaker.Route.MEDIA
                app.speaker.releaseMusic()
            }
            // Sem o microfone do capacete, avisa: falar para o celular no bolso não funciona.
            app.speaker.speakAndWait(
                if (route == Speaker.Route.CALL) "Pode falar" else "Microfone do capacete indisponível. Fale perto do celular.",
                route,
            )
            app.speaker.beepIfRoadMode(route)
            status.value = "Ouvindo…"
            val options = hear(listener)
            if (options.isEmpty()) {
                // 12 = idioma não suportado, 13 = idioma indisponível (pacote não baixado e sem internet).
                if (listener.lastError == 12 || listener.lastError == 13) {
                    status.value = "Português indisponível no reconhecimento de voz"
                    app.speaker.speakAndWait("O reconhecimento de voz em português não está disponível. Confira a internet ou baixe o português no serviço de voz do Google.", route)
                } else {
                    status.value = "Não ouvi"
                    app.speaker.speakAndWait("Não ouvi nada.", route)
                }
                return
            }
            heard.value = "“${options.first()}”"
            EventLog.add("Ouvido: ${options.joinToString(" | ")}")
            val cmd = chooseCommand(options)

            when (val outcome = executor.execute(cmd)) {
                is Outcome.Say -> {
                    status.value = outcome.text ?: "Feito"
                    outcome.text?.let { app.speaker.speakAndWait(it, route) }
                }
                is Outcome.ConfirmCall -> {
                    val c = outcome.contact
                    val confirm = app.settings.current.confirmCalls
                    var go = !confirm
                    if (confirm) {
                        status.value = "Ligar para ${c.name}?"
                        val tap = CompletableDeferred<Boolean>()
                        tapAnswer.value = tap
                        go = try {
                            app.speaker.speakAndWait("Ligar para ${c.name}? Diga sim ou não.", route)
                            status.value = "Sim ou não?"
                            if (!tap.isCompleted) app.speaker.beepIfRoadMode(route)
                            // O que vier primeiro: a voz ou o toque na tela.
                            coroutineScope {
                                val spoken = async { if (tap.isCompleted) emptyList() else hear(listener, 6_000) }
                                select {
                                    tap.onAwait { yes ->
                                        spoken.cancel()
                                        EventLog.add("Confirmação pela tela: ${if (yes) "sim" else "não"}")
                                        yes
                                    }
                                    spoken.onAwait { answer ->
                                        EventLog.add("Confirmação ouvida: ${answer.joinToString(" | ")}")
                                        CommandParser.confirmationFrom(answer) == Confirmation.YES
                                    }
                                }
                            }
                        } finally {
                            tapAnswer.value = null
                        }
                        if (!go) {
                            status.value = "Ligação cancelada"
                            app.speaker.speakAndWait("Ligação cancelada.", route)
                        }
                    }
                    if (go) {
                        status.value = "Ligando para ${c.name}"
                        app.speaker.speakAndWait("Ligando para ${c.name}.", route)
                        app.headset.closeMic()
                        if (!executor.placeCall(c)) app.speaker.speak("Não consegui ligar. Confira a permissão de chamadas.")
                    }
                }
                is Outcome.ChoosePlaylist -> choosePlaylist(outcome.names, executor, listener)
            }
        } finally {
            app.headset.closeMic()
            app.speaker.releaseMusic()
            if (!replaced) finish()
        }
    }

    /** Ouve o microfone; no emulador, a próxima frase de teste do arquivo. */
    private suspend fun hear(listener: SpeechListener, timeoutMs: Long = 10_000): List<String> {
        testPhrases?.removeFirstOrNull()?.let {
            EventLog.add("Teste do emulador: frase de arquivo")
            return listOf(it)
        }
        return listener.listen(timeoutMs)
    }

    /** Lê as playlists salvas, pergunta qual e toca a escolhida (pela voz ou pelo toque). */
    private suspend fun choosePlaylist(names: List<String>, executor: CommandExecutor, listener: SpeechListener) {
        val app = central
        status.value = "Qual playlist?"
        val tap = CompletableDeferred<String>()
        tapPlaylist.value = names to tap
        val choice = try {
            app.speaker.speakAndWait(PlaylistChooser.question(names), route)
            if (!tap.isCompleted) app.speaker.beepIfRoadMode(route)
            // O que vier primeiro: a voz ou o toque na tela.
            coroutineScope {
                val spoken = async { if (tap.isCompleted) emptyList() else hear(listener, 8_000) }
                select {
                    tap.onAwait { name ->
                        spoken.cancel()
                        EventLog.add("Playlist escolhida na tela: $name")
                        PlaylistChooser.Choice.Picked(name)
                    }
                    spoken.onAwait { answer ->
                        EventLog.add("Resposta ouvida: ${answer.joinToString(" | ")}")
                        PlaylistChooser.pick(answer, names)
                    }
                }
            }
        } finally {
            tapPlaylist.value = null
        }
        when (choice) {
            is PlaylistChooser.Choice.Picked -> {
                status.value = "Tocando ${choice.name}"
                app.speaker.speakAndWait("Tocando ${choice.name}.", route)
                // playFound fecha o microfone e solta a pausa antes de tocar (beforeMusic).
                val text = (executor.playFound(choice.name, playlist = true) as? Outcome.Say)?.text
                text?.let { status.value = it; app.speaker.speakAndWait(it, route) }
            }
            PlaylistChooser.Choice.Cancel -> {
                status.value = "Cancelado"
                app.speaker.speakAndWait("Cancelado.", route)
            }
            PlaylistChooser.Choice.None -> {
                status.value = "Não entendi qual playlist"
                app.speaker.speakAndWait("Não entendi qual playlist. Nada foi feito.", route)
            }
        }
    }

    /**
     * Comandos de chamada só valem se vierem da hipótese mais provável do reconhecimento.
     * As alternativas de menor ranking só servem para comandos de música, que não fazem mal.
     */
    private fun chooseCommand(options: List<String>): Command {
        val best = CommandParser.parse(options.first())
        if (best !is Command.Unknown) return best
        return options.drop(1).map(CommandParser::parse).firstOrNull { it.isMediaOnly() } ?: best
    }

    private fun Command.isMediaOnly() = when (this) {
        Command.Play, Command.Pause, Command.Next, Command.Previous, Command.VolumeUp, Command.VolumeDown,
        Command.NowPlaying, Command.Battery, is Command.PlaySearch -> true
        else -> false
    }

    private fun cancel() {
        session?.cancel()
        central.speaker.stop()
        central.headset.closeMic()
        central.speaker.releaseMusic()
        EventLog.add("Assistente cancelado na tela")
        finish()
    }
}
