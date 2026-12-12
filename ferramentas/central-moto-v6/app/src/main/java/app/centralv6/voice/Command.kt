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
    /** query == null: "tocar minha playlist" -> usa a playlist favorita configurada. */
    data class PlaySearch(val query: String?, val playlist: Boolean) : Command
    data class Call(val target: String) : Command
    data object Redial : Command
    data object Answer : Command
    data object Reject : Command
    data object HangUp : Command
    data object WhoIsCalling : Command
    data object Battery : Command
    data object Cancel : Command
    data class Unknown(val text: String) : Command
}

enum class Confirmation { YES, NO, UNKNOWN }
