package app.centralv6.voice

import android.Manifest
import android.content.Context
import app.centralv6.central
import app.centralv6.core.Device
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.media.PlaylistChooser
import app.centralv6.speech.Speaker
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select

/** O que a tela mostra durante o pedido. Sem tela (botão do capacete no Modo viagem) nada aparece: só a voz. */
interface VoiceUi {
    fun status(text: String) {}
    fun heard(text: String) {}
    /** Botões Sim/Não enquanto confirma uma ligação (null = esconde). */
    fun yesNo(tap: CompletableDeferred<Boolean>?) {}
    /** Nomes das playlists para tocar num deles (null = esconde). */
    fun playlists(choice: Pair<List<String>, CompletableDeferred<String>>?) {}
}

/**
 * Um pedido ao assistente: abre o microfone do capacete -> ouve -> executa -> responde.
 * Roda na tela do assistente ou, com a tela desligada, direto no serviço do Modo viagem.
 * Usar na thread principal.
 */
class VoiceSession(private val host: Context, private val ui: VoiceUi = object : VoiceUi {}) {
    private val app = host.central
    private val listener = SpeechListener(host)
    /** Por onde sai a fala: canal de chamada (SCO) enquanto o microfone do capacete está aberto. */
    private var route = Speaker.Route.MEDIA
    /** Só no emulador: frases de teste, uma por vez de escuta (comando, depois a resposta da pergunta). */
    private var testPhrases: ArrayDeque<String>? = null
    /** null = ainda não preparou a escuta; true/false = pronto ou sem como ouvir. */
    private var prepared: Boolean? = null

    /** [initial] != null: a função de um botão já disse o que fazer, sem ouvir o pedido. */
    suspend fun run(initial: Command? = null) {
        route = Speaker.Route.MEDIA
        try {
            // Pausa a música já: com ela tocando, o microfone ouve a música junto e o pedido não é entendido.
            app.speaker.holdMusic()
            // Só no emulador (teste automático): as frases vêm de um arquivo em vez do microfone,
            // para testar comandos de verdade com a tela bloqueada. Celular de verdade ignora.
            testPhrases = if (Device.isEmulator) {
                File(host.filesDir, "voice-test.txt").takeIf { it.exists() }?.let { f ->
                    f.readLines().map(String::trim).filter(String::isNotEmpty).also { f.delete() }
                }?.takeIf { it.isNotEmpty() }?.let(::ArrayDeque)
            } else null
            // Antes de mexer na música: fecha o microfone do capacete (senão a música sairia pelo canal
            // de chamada), solta a pausa e passa a falar pelo canal de música.
            val executor = CommandExecutor(host) {
                app.headset.closeMic()
                route = Speaker.Route.MEDIA
                app.speaker.releaseMusic()
            }
            val cmd = initial ?: listenForCommand() ?: return
            when (val outcome = executor.execute(cmd)) {
                is Outcome.Say -> {
                    ui.status(outcome.text ?: "Feito")
                    outcome.text?.let { app.speaker.speakAndWait(it, route) }
                }
                is Outcome.ConfirmCall -> confirmCall(outcome, executor)
                is Outcome.ChoosePlaylist -> if (prepare()) choosePlaylist(outcome.names, executor)
            }
        } finally {
            app.headset.closeMic()
            app.speaker.releaseMusic()
        }
    }

    /** Confere permissão e reconhecimento e abre o microfone do capacete (uma vez por pedido). */
    private suspend fun prepare(): Boolean {
        prepared?.let { return it }
        val ok = when {
            testPhrases == null && !Permissions.granted(host, Manifest.permission.RECORD_AUDIO) -> {
                ui.status("Sem permissão de microfone")
                app.speaker.speakAndWait("Abra a Central V6 e libere o microfone.")
                false
            }
            testPhrases == null && !listener.available() -> {
                ui.status("Reconhecimento de voz indisponível")
                app.speaker.speakAndWait("O reconhecimento de voz do Android não está disponível.")
                false
            }
            else -> {
                // Sempre tenta: numa abertura a frio o estado do HFP ainda não chegou, e o Android
                // dá só 5 s para abrirmos o microfone depois do botão do capacete.
                if (Permissions.bluetoothAllowed(host)) {
                    ui.status("Abrindo microfone do capacete…")
                    if (app.headset.openMic()) route = Speaker.Route.CALL
                    else EventLog.add("Microfone do capacete não abriu; usando o do celular")
                }
                true
            }
        }
        prepared = ok
        return ok
    }

    private suspend fun listenForCommand(): Command? {
        if (!prepare()) return null
        // Sem o microfone do capacete, avisa: falar para o celular no bolso não funciona.
        app.speaker.speakAndWait(
            if (route == Speaker.Route.CALL) "Pode falar" else "Microfone do capacete indisponível. Fale perto do celular.",
            route,
        )
        app.speaker.beepIfRoadMode(route)
        ui.status("Ouvindo…")
        val options = hear()
        if (options.isEmpty()) {
            // 12 = idioma não suportado, 13 = idioma indisponível (pacote não baixado e sem internet).
            if (listener.lastError == 12 || listener.lastError == 13) {
                ui.status("Português indisponível no reconhecimento de voz")
                app.speaker.speakAndWait("O reconhecimento de voz em português não está disponível. Confira a internet ou baixe o português no serviço de voz do Google.", route)
            } else {
                ui.status("Não ouvi")
                app.speaker.speakAndWait("Não ouvi nada.", route)
            }
            return null
        }
        ui.heard("“${options.first()}”")
        EventLog.add("Ouvido: ${options.joinToString(" | ")}")
        return chooseCommand(options)
    }

    private suspend fun confirmCall(outcome: Outcome.ConfirmCall, executor: CommandExecutor) {
        val c = outcome.contact
        val confirm = app.settings.current.confirmCalls
        var go = !confirm
        if (confirm) {
            if (!prepare()) return
            ui.status("Ligar para ${c.name}?")
            val tap = CompletableDeferred<Boolean>()
            ui.yesNo(tap)
            go = try {
                app.speaker.speakAndWait("Ligar para ${c.name}? Diga sim ou não.", route)
                ui.status("Sim ou não?")
                if (!tap.isCompleted) app.speaker.beepIfRoadMode(route)
                // O que vier primeiro: a voz ou o toque na tela.
                coroutineScope {
                    val spoken = async { if (tap.isCompleted) emptyList() else hear(6_000) }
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
                ui.yesNo(null)
            }
            if (!go) {
                ui.status("Ligação cancelada")
                app.speaker.speakAndWait("Ligação cancelada.", route)
            }
        }
        if (go) {
            ui.status("Ligando para ${c.name}")
            app.speaker.speakAndWait("Ligando para ${c.name}.", route)
            app.headset.closeMic()
            if (!executor.placeCall(c)) app.speaker.speak("Não consegui ligar. Confira a permissão de chamadas.")
        }
    }

    /** Ouve o microfone; no emulador, a próxima frase de teste do arquivo. */
    private suspend fun hear(timeoutMs: Long = 10_000): List<String> {
        testPhrases?.removeFirstOrNull()?.let {
            EventLog.add("Teste do emulador: frase de arquivo")
            return listOf(it)
        }
        return listener.listen(timeoutMs)
    }

    /** Lê as playlists salvas, pergunta qual e toca a escolhida (pela voz ou pelo toque). */
    private suspend fun choosePlaylist(names: List<String>, executor: CommandExecutor) {
        ui.status("Qual playlist?")
        val tap = CompletableDeferred<String>()
        ui.playlists(names to tap)
        val choice = try {
            app.speaker.speakAndWait(PlaylistChooser.question(names), route)
            if (!tap.isCompleted) app.speaker.beepIfRoadMode(route)
            // O que vier primeiro: a voz ou o toque na tela.
            coroutineScope {
                val spoken = async { if (tap.isCompleted) emptyList() else hear(8_000) }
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
            ui.playlists(null)
        }
        when (choice) {
            is PlaylistChooser.Choice.Picked -> {
                ui.status("Tocando ${choice.name}")
                app.speaker.speakAndWait("Tocando ${choice.name}.", route)
                // playFound fecha o microfone e solta a pausa antes de tocar (beforeMusic).
                val text = (executor.playFound(choice.name, playlist = true) as? Outcome.Say)?.text
                text?.let { ui.status(it); app.speaker.speakAndWait(it, route) }
            }
            PlaylistChooser.Choice.Cancel -> {
                ui.status("Cancelado")
                app.speaker.speakAndWait("Cancelado.", route)
            }
            PlaylistChooser.Choice.None -> {
                ui.status("Não entendi qual playlist")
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

    companion object {
        private var owner: Any? = null
        private var cancelOwner: (suspend () -> Unit)? = null

        /**
         * Um pedido de cada vez: quem começa um interrompe o de outro dono (tela do assistente x botão
         * no Modo viagem) e espera ele soltar o microfone. Mesmo dono só troca o jeito de cancelar.
         */
        suspend fun claim(who: Any, cancel: suspend () -> Unit) {
            val previous = cancelOwner.takeIf { owner !== who }
            owner = who
            cancelOwner = cancel
            previous?.invoke()
        }

        fun release(who: Any) {
            if (owner === who) { owner = null; cancelOwner = null }
        }
    }
}
