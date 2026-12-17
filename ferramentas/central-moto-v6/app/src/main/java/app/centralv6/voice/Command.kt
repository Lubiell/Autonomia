package app.centralv6.voice

/** Comandos que o assistente entende. Tudo que não casa vira [Unknown] e não executa nada. */
sealed interface Command {
    data object Play : Command
    data object Pause : Command
    data object Next : Command
    data object Previous : Command
    data object VolumeUp : Command
    data object VolumeDown : Command
    data object NowPlaying : Command
    /** query == null ("tocar minha playlist"): nenhuma salva retoma a música, uma toca direto, várias pergunta qual. */
    data class PlaySearch(val query: String?, val playlist: Boolean) : Command
    data class Call(val target: String) : Command
    data object Redial : Command
    data object Answer : Command
    data object Reject : Command
    data object HangUp : Command
    data object WhoIsCalling : Command
    data object Battery : Command
    /** "ligar/desligar modo estrada": muda a chave da tela (bipe, voz lenta, música pausada na fala). */
    data class RoadMode(val on: Boolean) : Command
    data object Cancel : Command
    data class Unknown(val text: String) : Command
}

/** Comandos que fazem o celular ligar para alguém (bloqueáveis com a tela bloqueada). */
val Command.placesCall: Boolean get() = this is Command.Call || this == Command.Redial

/** Ligação por voz recusada: tela bloqueada e a opção "Ligar por voz com a tela bloqueada" desligada. */
fun blocksCallWhenLocked(cmd: Command, callsWhenLocked: Boolean, screenLocked: Boolean): Boolean =
    cmd.placesCall && !callsWhenLocked && screenLocked

enum class Confirmation { YES, NO, UNKNOWN }
