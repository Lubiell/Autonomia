package app.centralv6.voice

import android.app.KeyguardManager
import android.content.Context
import android.os.BatteryManager
import app.centralv6.calls.CallManager
import app.centralv6.calls.Contact
import app.centralv6.calls.MatchResult
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.core.Text
import app.centralv6.media.MediaHub
import app.centralv6.media.PlaylistChooser
import android.Manifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** O que o assistente faz depois de agir. */
sealed interface Outcome {
    /** Responde em voz (null = a ação já se faz ouvir, ex.: próxima música). */
    data class Say(val text: String?) : Outcome
    /** Pede "sim" antes de ligar. */
    data class ConfirmCall(val contact: Contact) : Outcome
    /** Lê as playlists salvas e pergunta qual tocar. */
    data class ChoosePlaylist(val names: List<String>) : Outcome
}

/**
 * Executa um [Command]. Recebe a tela aberta (ou o serviço do Modo viagem, sem tela: aí não abre apps)
 * porque abrir discador/app de música exige primeiro plano.
 * [beforeMusic] roda logo antes de mexer na música (fechar o microfone do capacete e soltar a pausa
 * que o assistente pôs na música para ouvir), senão a música voltaria pelo canal de chamada.
 */
class CommandExecutor(private val activity: Context, private val beforeMusic: () -> Unit = {}) {
    private val app = activity.central

    suspend fun execute(cmd: Command): Outcome {
        EventLog.add("Comando: $cmd")
        val locked = activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (blocksCallWhenLocked(cmd, app.settings.current.callsWhenLocked, locked)) {
            EventLog.add("Ligação recusada: tela bloqueada e opção \"Ligar com a tela bloqueada\" desligada")
            return Outcome.Say("Ligar com a tela bloqueada está desligado. Desbloqueie o celular para ligar.")
        }
        val media = app.media
        val calls = app.calls
        return when (cmd) {
            Command.Play -> { beforeMusic(); media.play(); Outcome.Say(null) }
            Command.Pause -> {
                // A música já está pausada pela escuta do assistente: pausa de vez, solta a pausa da escuta
                // e, se o app de música retomar ao recuperar o som, pausa de novo.
                media.pause()
                beforeMusic()
                delay(600)
                if (media.isPlaying) media.pause()
                Outcome.Say(null)
            }
            Command.Next -> { beforeMusic(); media.next(); Outcome.Say(null) }
            Command.Previous -> { beforeMusic(); media.previous(); Outcome.Say(null) }
            Command.VolumeUp -> { repeat(2) { media.volumeUp() }; Outcome.Say("Volume aumentado") }
            Command.VolumeDown -> { repeat(2) { media.volumeDown() }; Outcome.Say("Volume diminuído") }
            Command.NowPlaying -> {
                val n = media.now.value
                Outcome.Say(when {
                    !n.access -> "Para saber a música, libere o acesso a notificações da Central V6."
                    n.title == null -> "Nenhuma música identificada agora."
                    else -> "Tocando ${n.title}${n.artist?.let { ", de $it" } ?: ""}${n.app?.let { ", no $it" } ?: ""}."
                })
            }
            is Command.PlaySearch -> playSearch(cmd)
            is Command.Call -> callTarget(cmd.target)
            Command.Redial -> {
                val number = calls.lastDialedNumber()
                    ?: return Outcome.Say(if (Permissions.granted(app, Manifest.permission.READ_CALL_LOG)) "Não encontrei o último número discado." else "Preciso da permissão de registro de chamadas.")
                Outcome.ConfirmCall(Contact(calls.nameFor(number) ?: Text.spellPhoneNumber(number), number))
            }
            Command.Answer -> Outcome.Say(when {
                calls.phase() != CallManager.Phase.RINGING -> "Nenhuma ligação tocando."
                !calls.canAnswer -> "Neste Android, atenda pelo botão verde do capacete."
                calls.answer() -> null
                else -> "Não consegui atender. Confira a permissão de chamadas."
            })
            Command.Reject, Command.HangUp -> Outcome.Say(when {
                calls.phase() == CallManager.Phase.IDLE -> "Nenhuma ligação ativa."
                !calls.canEndCall -> "Neste Android, segure o botão verde do capacete para recusar, ou toque nele para desligar."
                calls.endCall() -> null
                else -> "Não consegui encerrar a ligação."
            })
            Command.WhoIsCalling -> {
                val s = calls.status.value
                Outcome.Say(when {
                    calls.phase() != CallManager.Phase.RINGING -> "Ninguém está ligando agora."
                    s.phase == CallManager.Phase.RINGING -> "Ligação de ${s.name ?: s.number?.let(Text::spellPhoneNumber) ?: "número desconhecido"}."
                    else -> "O telefone está tocando. Ligue o Modo viagem para eu saber quem é."
                })
            }
            Command.Battery -> {
                val bm = app.getSystemService(BatteryManager::class.java)
                val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                Outcome.Say("Bateria do celular em $pct por cento${if (bm.isCharging) ", carregando" else ""}.")
            }
            is Command.RoadMode -> {
                val was = app.settings.current.roadMode
                if (was != cmd.on) app.settings.update { it.copy(roadMode = cmd.on) }
                EventLog.add("Modo estrada por voz: ${if (cmd.on) "ligado" else "desligado"}")
                Outcome.Say(when {
                    was == cmd.on -> "O modo estrada já estava ${if (cmd.on) "ligado" else "desligado"}."
                    cmd.on -> "Modo estrada ligado."
                    else -> "Modo estrada desligado."
                })
            }
            Command.Cancel -> Outcome.Say("Cancelado.")
            is Command.Unknown -> Outcome.Say("Não entendi. Nada foi feito.")
        }
    }

    private suspend fun playSearch(cmd: Command.PlaySearch): Outcome {
        val s = app.settings.current
        if (cmd.query == null) {
            return when (s.playlists.size) {
                0 -> { beforeMusic(); app.media.play(); Outcome.Say("Nenhuma playlist salva no app. Retomando a música.") }
                1 -> playFound(s.playlists.single(), playlist = true)
                else -> Outcome.ChoosePlaylist(s.playlists)
            }
        }
        val saved = if (cmd.playlist) PlaylistChooser.saved(cmd.query, s.playlists) else null
        if (saved != null && saved != cmd.query) EventLog.add("Playlist pedida \"${cmd.query}\" = salva \"$saved\"")
        return playFound(saved ?: cmd.query, cmd.playlist)
    }

    /**
     * Toca uma playlist (ou música/artista) pelo nome no app de música. Playlist salva pelo link do
     * Spotify toca exatamente aquela; se o Spotify não estiver instalado, busca pelo nome.
     */
    suspend fun playFound(query: String, playlist: Boolean): Outcome {
        beforeMusic()
        val s = app.settings.current
        val route = (if (playlist) s.spotifyIdFor(query) else null)?.let { app.media.playSpotifyPlaylist(activity, it) }
            ?: app.media.playFromSearch(activity, query, playlist, s.musicPackage)
        return when (route) {
            MediaHub.SearchRoute.SESSION -> Outcome.Say(null)
            MediaHub.SearchRoute.APP -> Outcome.Say(
                if (activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true)
                    "Abri o aplicativo de música. Desbloqueie o celular para ele tocar."
                else null,
            )
            MediaHub.SearchRoute.FAILED -> Outcome.Say("Não consegui abrir o aplicativo de música.")
            MediaHub.SearchRoute.NEEDS_SCREEN -> Outcome.Say(
                "Com a tela desligada não consigo abrir o aplicativo de música. Deixe o Spotify aberto, tocando ou pausado, e peça de novo.",
            )
        }
    }

    private suspend fun callTarget(target: String): Outcome {
        if (!Permissions.granted(app, Manifest.permission.READ_CONTACTS) && app.settings.current.favorites.isEmpty()) {
            return Outcome.Say("Preciso da permissão de contatos para ligar pelo nome.")
        }
        // A agenda pode ter milhares de contatos: a consulta sai da thread da tela.
        return when (val m = withContext(Dispatchers.IO) { app.calls.match(target) }) {
            is MatchResult.Single -> Outcome.ConfirmCall(m.contact)
            is MatchResult.Ambiguous -> Outcome.Say("Encontrei ${m.options.joinToString(" e ") { it.name }}. Repita com o nome completo.")
            MatchResult.None -> Outcome.Say("Não encontrei $target nos contatos.")
        }
    }

    fun placeCall(contact: Contact): Boolean = app.calls.call(activity, contact.number)
}
