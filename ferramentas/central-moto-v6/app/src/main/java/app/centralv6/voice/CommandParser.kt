package app.centralv6.voice

import app.centralv6.core.Text

/**
 * Converte a frase reconhecida (pt-BR) em [Command].
 * Regra de segurança: na dúvida, devolve [Command.Unknown]; o executor não age sobre Unknown.
 */
object CommandParser {
    private val wakePrefixes = listOf("oi assistente", "ola assistente", "ok assistente", "ei assistente", "assistente")

    private val callVerbs = Regex("^(?:ligar|liga|ligue|chamar|chama|telefonar|telefona|discar|disca)(?: (?:para|pra|pro|pa|ao|a|o))? (.+)$")
    private val playlistRe = Regex("^(?:tocar|toca|toque|colocar|coloca|botar|bota)(?: a| o| uma| as| minhas)? (?:minha |meu )?playlists?(?: (?:de|do|da|chamada))?(?: (.+))?$")
    private val playSearchRe = Regex("^(?:tocar|toca|toque|colocar|coloca|botar|bota) (.+)$")
    // "do Spotify", "no YouTube Music": é onde tocar, não o nome da playlist ou da música.
    private val appSuffix = Regex("(?:^| )(?:do|no|na|da|pelo|pela|o|a)? ?(?:spotify|youtube music|youtube|deezer|apple music|amazon music|tidal|soundcloud|resso)$")
    private fun withoutApp(q: String) = q.replace(appSuffix, "").trim()
    // O reconhecimento escreve "playlist" de vários jeitos: "play list", "plei list"...
    private val playlistSpelling = Regex("\\b(?:play|plei|pley|plai) ?list(s?)\\b")
    // "toca uma playlist aí", "...pra mim", "...por favor": cortesia, não é nome de playlist nem de música.
    private val trailingFiller = Regex("(?: (?:por favor|pra mim|para mim|pra gente|ai|agora|pra tocar|para tocar))+$")
    // "toca a música Evidências", "toca as músicas do Roberto Carlos": o nome é o que vem depois.
    // "banda", "disco", "álbum"... só saem com artigo ou preposição: "toca disco voador" é nome de música.
    private val searchLead = Regex(
        "^(?:(?:(?:a|o|as|os|uma|um) )?(?:musicas?|cancao|cancoes)(?: (?:de|do|da|dos|das))?" +
            "|(?:a|o|as|os|uma|um) (?:album|disco|artista|banda|cantora?)(?: (?:de|do|da|dos|das))?" +
            "|(?:album|disco|artista|banda|cantora?) (?:de|do|da|dos|das)) ",
    )
    // "liga o som", "ligar o rádio": coisas, não pessoas da agenda.
    private val notPeople = setOf("som", "o som", "musica", "a musica", "radio", "o radio", "a radio", "intercomunicador", "o intercomunicador")

    fun parse(raw: String): Command {
        var t = Text.normalize(raw)
        for (p in wakePrefixes) {
            if (t == p) return Command.Unknown(raw)
            if (t.startsWith("$p ")) { t = t.removePrefix("$p ").trim(); break }
        }
        if (t.isEmpty()) return Command.Unknown(raw)
        t = t.replace(playlistSpelling, "playlist$1").replace(trailingFiller, "").trim()

        // Modo estrada antes das chamadas: "ligar modo estrada" não é ligar para alguém,
        // e "desligar modo estrada" não é encerrar ligação.
        when {
            t.matches(Regex("^(?:ligar|liga|ligue|ativar|ativa|ative|acionar|aciona)(?: o)? modo (?:de )?estrada$")) ||
                t.matches(Regex("^modo (?:de )?estrada (?:ligado|ativado)$")) -> return Command.RoadMode(on = true)
            t.matches(Regex("^(?:desligar|desliga|desligue|desativar|desativa|desative|tirar|tira)(?: o)? modo (?:de )?estrada$")) ||
                t.matches(Regex("^modo (?:de )?estrada (?:desligado|desativado)$")) -> return Command.RoadMode(on = false)
        }

        // Som e música antes das chamadas: "liga o som" não é ligar para alguém.
        when {
            t.matches(Regex("^(?:ligar|liga|ligue|soltar|solta)(?: o| a)? (?:som|musica)$")) -> return Command.Play
            t.matches(Regex("^(?:desligar|desliga|desligue)(?: o| a)? (?:som|musica)$")) -> return Command.Pause
        }

        // Chamadas primeiro: "cancelar ligação" não pode cair em "cancelar".
        when {
            t.matches(Regex("^(?:cancelar|cancela|encerrar|encerra|desligar|desliga|terminar|termina)(?: a)? (?:ligacao|chamada)$")) ||
                t == "desligar" || t == "desliga" -> return Command.HangUp
            t.matches(Regex("^(?:atender|atende|atenda)(?: a)?(?: (?:ligacao|chamada))?$")) -> return Command.Answer
            t.matches(Regex("^(?:recusar|recusa|rejeitar|rejeita|nao atender)(?: a)?(?: (?:ligacao|chamada))?$")) -> return Command.Reject
            t.matches(Regex("^(?:quem (?:esta|ta|e que esta|e que ta) (?:ligando|chamando)|quem liga|quem e)$")) -> return Command.WhoIsCalling
            t.matches(Regex("^(?:rediscar|redisca|ligar de novo|liga de novo|repetir (?:a )?(?:ultima )?ligacao|(?:ligar|liga) (?:para|pra|pro) (?:o )?ultimo numero)$")) -> return Command.Redial
        }
        callVerbs.find(t)?.let { m ->
            val target = m.groupValues[1].trim()
            return if (target.isEmpty() || target in notPeople) Command.Unknown(raw) else Command.Call(target)
        }

        // Mídia
        when {
            t.matches(Regex("^(?:proxima|proximo|pular|pula|avancar|avanca)(?: (?:musica|faixa|cancao))?$")) ||
                t.matches(Regex("^(?:pular|pula|passar|passa) (?:essa|esta)(?: (?:musica|faixa))?$")) ||
                t.matches(Regex("^outra (?:musica|faixa)$")) ||
                t.matches(Regex("^(?:tocar|toca|toque)(?: a)? proxima(?: (?:musica|faixa))?$")) ||
                t.matches(Regex("^(?:passar|passa) (?:a )?(?:musica|faixa)$")) ||
                t.matches(Regex("^(?:trocar|troca|mudar|muda) (?:a |de )?(?:musica|faixa)$")) -> return Command.Next
            t.matches(Regex("^(?:voltar|volta|anterior)(?: a)?(?: (?:musica|faixa))?(?: anterior)?$")) ||
                t.matches(Regex("^(?:musica|faixa) anterior$")) ||
                t.matches(Regex("^(?:tocar|toca|toque)(?: a)? anterior(?: (?:musica|faixa))?$")) ||
                t.matches(Regex("^(?:voltar|volta) uma(?: (?:musica|faixa))?$")) -> return Command.Previous
            t.matches(Regex("^(?:pausar|pausa|pause|parar|para)(?: a)?(?: (?:musica|som|audio))?$")) ||
                t.matches(Regex("^(?:parar|para|pare) de tocar$")) || t == "silencio" -> return Command.Pause
            t.matches(Regex("^(?:aumentar|aumenta|aumente|subir|sobe)(?: o)? (?:volume|som)(?: da musica| do som)?$")) ||
                t == "mais alto" || t == "volume mais alto" || t == "volume mais" -> return Command.VolumeUp
            t.matches(Regex("^(?:diminuir|diminui|diminua|abaixar|abaixa|abaixe|baixar|baixa)(?: o)? (?:volume|som)(?: da musica| do som)?$")) ||
                t == "mais baixo" || t == "volume mais baixo" || t == "volume menos" -> return Command.VolumeDown
            t.matches(Regex("^(?:que|qual)(?: e a)? musica(?: e essa| (?:esta|ta) tocando| e)?$")) ||
                t.matches(Regex("^o que (?:esta|ta) tocando$")) -> return Command.NowPlaying
            t.matches(Regex("^(?:tocar|toca|toque|continuar|continua|play|retomar)(?: a)?(?: musica)?$")) ||
                t.matches(Regex("^(?:voltar|volta) a tocar$")) ||
                // "toca uma música aí", "bota um som": qualquer música, não uma busca por "uma música".
                t.matches(Regex("^(?:tocar|toca|toque|colocar|coloca|botar|bota)(?: (?:uma|um|alguma))? (?:musica|som|coisa)$")) -> return Command.Play
        }
        playlistRe.find(t)?.let { m ->
            val name = withoutApp(m.groupValues[1].trim())
            return Command.PlaySearch(name.ifEmpty { null }, playlist = true)
        }
        playSearchRe.find(t)?.let { m ->
            val q = withoutApp(m.groupValues[1].trim()).replace(searchLead, "").trim()
            return if (q.isEmpty()) Command.Play else Command.PlaySearch(q, playlist = false)
        }

        // Outros
        when {
            t.contains("bateria") -> return Command.Battery
            t == "cancelar" || t == "cancela" || t == "esquece" || t == "deixa pra la" || t == "nada" -> return Command.Cancel
        }
        return Command.Unknown(raw)
    }

    /**
     * Confirmação de ligação: vale só a hipótese mais provável do reconhecimento.
     * Com vento, "sem" na primeira e "sim" na segunda não pode virar ligação.
     */
    fun confirmationFrom(options: List<String>): Confirmation =
        options.firstOrNull()?.let(::parseConfirmation) ?: Confirmation.UNKNOWN

    fun parseConfirmation(raw: String): Confirmation {
        val t = Text.normalize(raw)
        val yes = setOf("sim", "pode", "pode ligar", "confirmo", "confirmar", "isso", "liga", "ligar", "sim pode", "pode sim", "claro", "positivo")
        val no = setOf("nao", "cancelar", "cancela", "negativo", "nao ligar", "nao liga", "esquece", "para")
        return when {
            t in yes -> Confirmation.YES
            t in no || t.startsWith("nao ") -> Confirmation.NO
            else -> Confirmation.UNKNOWN
        }
    }
}
