package app.centralv6.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun p(s: String) = CommandParser.parse(s)

    @Test fun exemplosDoPedido() {
        assertEquals(Command.Call("joao"), p("Oi assistente, ligar para João."))
        assertEquals(Command.Call("minha esposa"), p("Oi assistente, ligar para minha esposa."))
        assertEquals(Command.HangUp, p("Cancelar ligação."))
        assertEquals(Command.PlaySearch(null, playlist = true), p("Tocar minha playlist."))
        assertEquals(Command.Next, p("Próxima música."))
        assertEquals(Command.Previous, p("Voltar música."))
        assertEquals(Command.VolumeUp, p("Aumentar volume."))
        assertEquals(Command.VolumeDown, p("Diminuir volume."))
        assertEquals(Command.WhoIsCalling, p("Quem está ligando?"))
        assertEquals(Command.Battery, p("Quanto está a bateria do celular?"))
    }

    @Test fun modoEstradaPorVoz() {
        val on = Command.RoadMode(on = true)
        val off = Command.RoadMode(on = false)
        assertEquals(on, p("Oi assistente, ligar modo estrada."))
        assertEquals(on, p("liga o modo estrada"))
        assertEquals(on, p("ativar modo de estrada"))
        assertEquals(on, p("modo estrada ligado"))
        assertEquals(off, p("Desligar modo estrada"))
        assertEquals(off, p("desliga o modo estrada"))
        assertEquals(off, p("desativar o modo de estrada"))
        assertEquals(off, p("modo estrada desligado"))
        // Não pode virar ligação nem encerrar chamada.
        assertEquals(Command.HangUp, p("desligar"))
        assertEquals(Command.Call("estrada"), p("ligar para estrada"))
        assertEquals(Command.Unknown("modo estrada"), p("modo estrada"))
    }

    @Test fun variacoesFaladas() {
        assertEquals(Command.Call("joao"), p("liga pro João"))
        assertEquals(Command.Call("maria silva"), p("chamar Maria Silva"))
        assertEquals(Command.Redial, p("ligar de novo"))
        assertEquals(Command.Redial, p("rediscar"))
        assertEquals(Command.Answer, p("atender"))
        assertEquals(Command.Reject, p("recusar chamada"))
        assertEquals(Command.Pause, p("pausar música"))
        assertEquals(Command.Pause, p("pausa"))
        assertEquals(Command.Play, p("tocar música"))
        assertEquals(Command.Play, p("continuar"))
        assertEquals(Command.Next, p("pular"))
        assertEquals(Command.NowPlaying, p("que música é essa"))
        assertEquals(Command.NowPlaying, p("o que está tocando"))
        assertEquals(Command.PlaySearch("rock nacional", playlist = true), p("tocar a playlist rock nacional"))
        assertEquals(Command.PlaySearch("legiao urbana", playlist = false), p("tocar Legião Urbana"))
        assertEquals(Command.Cancel, p("cancelar"))
    }

    @Test fun naDuvidaNaoFazNada() {
        assertEquals(Command.Unknown("ligar"), p("ligar"))
        assertEquals(Command.Unknown("oi assistente"), p("oi assistente"))
        assertEquals(Command.Unknown("qual é a próxima cidade?"), p("qual é a próxima cidade?"))
        assertEquals(Command.Unknown(""), p(""))
    }

    @Test fun soLigarERediscarContamComoLigacao() {
        assertEquals(true, CommandParser.parse("ligar para maria").placesCall)
        assertEquals(true, CommandParser.parse("rediscar").placesCall)
        for (t in listOf("atender", "recusar", "desligar", "próxima música", "quem está ligando")) {
            assertEquals(t, false, CommandParser.parse(t).placesCall)
        }
    }

    @Test fun nomeDoAplicativoNaoViraNomeDaPlaylist() {
        // Visto no celular: "tocar playlist do Spotify" buscava uma playlist chamada "spotify".
        assertEquals(Command.PlaySearch(null, playlist = true), p("tocar playlist do Spotify"))
        assertEquals(Command.PlaySearch(null, playlist = true), p("tocar minha playlist no Spotify"))
        assertEquals(Command.PlaySearch("rock", playlist = true), p("tocar playlist rock no Spotify"))
        assertEquals(Command.PlaySearch("legiao urbana", playlist = false), p("tocar Legião Urbana no YouTube Music"))
        assertEquals(Command.Play, p("tocar Spotify"))
        assertEquals(Command.Play, p("tocar no Spotify"))
        // Nome que só contém a palavra continua igual.
        assertEquals(Command.PlaySearch("spotify wrapped 2025", playlist = true), p("tocar playlist spotify wrapped 2025"))
    }

    @Test fun pedidoDePlaylistSemNomePerguntaQual() {
        for (t in listOf("tocar minha playlist", "tocar uma playlist", "tocar minhas playlists", "tocar playlist", "toca a playlist do Spotify")) {
            assertEquals(t, Command.PlaySearch(null, playlist = true), p(t))
        }
    }

    @Test fun playlistEscritaDeOutroJeitoTambemPerguntaQual() {
        // O reconhecimento às vezes separa a palavra ou põe cortesia no fim: antes isso virava
        // busca de música ("play list", "ai") e o Spotify abria sem perguntar qual playlist.
        for (t in listOf("tocar play list", "toca a Play List", "tocar uma playlist aí", "toca a playlist pra mim",
            "bota uma playlist por favor", "tocar minhas play lists", "coloca uma plei list aí pra mim")) {
            assertEquals(t, Command.PlaySearch(null, playlist = true), p(t))
        }
        assertEquals(Command.PlaySearch("rock nacional", playlist = true), p("tocar play list rock nacional"))
        assertEquals(Command.PlaySearch("samba", playlist = true), p("toca a playlist samba aí"))
        assertEquals(Command.PlaySearch("legiao urbana", playlist = false), p("toca Legião Urbana por favor"))
    }

    @Test fun cortesiaNoFimNaoAtrapalhaOutrosComandos() {
        assertEquals(Command.Next, p("próxima música aí"))
        assertEquals(Command.Play, p("toca aí"))
        assertEquals(Command.RoadMode(on = true), p("ligar modo estrada por favor"))
        assertEquals(Command.Call("joao"), p("ligar para João agora"))
        // "play" sozinho continua sendo play.
        assertEquals(Command.Play, p("play"))
    }

    @Test fun trocarAMusicaEProxima() {
        assertEquals(Command.Next, p("trocar a música"))
        assertEquals(Command.Next, p("muda de música"))
        assertEquals(Command.Play, p("tocar a música"))
    }

    @Test fun confirmacaoValeSoAHipoteseMaisProvavel() {
        // Vento: "sem" em primeiro e "sim" em segundo não pode virar ligação.
        assertEquals(Confirmation.UNKNOWN, CommandParser.confirmationFrom(listOf("sem", "sim")))
        assertEquals(Confirmation.NO, CommandParser.confirmationFrom(listOf("não", "sim")))
        assertEquals(Confirmation.YES, CommandParser.confirmationFrom(listOf("sim", "sem")))
        assertEquals(Confirmation.UNKNOWN, CommandParser.confirmationFrom(emptyList()))
    }

    @Test fun ligacaoBloqueadaComTelaBloqueada() {
        val ligar = p("ligar para maria")
        val rediscar = p("rediscar")
        assertEquals(true, blocksCallWhenLocked(ligar, callsWhenLocked = false, screenLocked = true))
        assertEquals(true, blocksCallWhenLocked(rediscar, callsWhenLocked = false, screenLocked = true))
        assertEquals(false, blocksCallWhenLocked(ligar, callsWhenLocked = true, screenLocked = true))
        assertEquals(false, blocksCallWhenLocked(ligar, callsWhenLocked = false, screenLocked = false))
        assertEquals(false, blocksCallWhenLocked(p("próxima música"), callsWhenLocked = false, screenLocked = true))
        assertEquals(false, blocksCallWhenLocked(p("atender"), callsWhenLocked = false, screenLocked = true))
    }

    @Test fun confirmacao() {
        assertEquals(Confirmation.YES, CommandParser.parseConfirmation("Sim"))
        assertEquals(Confirmation.YES, CommandParser.parseConfirmation("pode ligar"))
        assertEquals(Confirmation.NO, CommandParser.parseConfirmation("não"))
        assertEquals(Confirmation.NO, CommandParser.parseConfirmation("não, cancela"))
        assertEquals(Confirmation.UNKNOWN, CommandParser.parseConfirmation("talvez"))
    }

    @Test fun somEMusicaNaoViramLigacao() {
        assertEquals(Command.Play, p("liga o som"))
        assertEquals(Command.Play, p("ligar a música"))
        assertEquals(Command.Pause, p("desliga o som"))
        assertEquals(Command.Pause, p("desligar a música"))
        assertTrue(p("ligar o rádio") is Command.Unknown)
        assertEquals(Command.Call("pedro"), p("liga pro Pedro"))
    }

    @Test fun nomeDaMusicaSemOArtigoNaFrente() {
        assertEquals(Command.PlaySearch("evidencias", playlist = false), p("toca a música Evidências"))
        assertEquals(Command.PlaySearch("roberto carlos", playlist = false), p("tocar as músicas do Roberto Carlos"))
        assertEquals(Command.PlaySearch("legiao urbana", playlist = false), p("toca a banda Legião Urbana no Spotify"))
        assertEquals(Command.PlaySearch("rock", playlist = false), p("toca rock"))
        assertEquals(Command.PlaySearch("raul seixas", playlist = false), p("toca disco do Raul Seixas"))
        // Sem artigo nem preposição, "banda"/"disco" fazem parte do nome.
        assertEquals(Command.PlaySearch("disco voador", playlist = false), p("toca disco voador"))
        assertEquals(Command.PlaySearch("banda mais bonita da cidade", playlist = false), p("toca banda mais bonita da cidade"))
    }

    @Test fun qualquerMusicaEProximaAnteriorFaladasDeOutroJeito() {
        listOf("toca uma música aí", "bota um som", "colocar música", "toca alguma coisa", "voltar a tocar").forEach {
            assertEquals(it, Command.Play, p(it))
        }
        listOf("toca a próxima", "pula essa", "outra música").forEach { assertEquals(it, Command.Next, p(it)) }
        listOf("tocar a anterior", "volta uma").forEach { assertEquals(it, Command.Previous, p(it)) }
        listOf("parar de tocar", "silêncio").forEach { assertEquals(it, Command.Pause, p(it)) }
        assertEquals(Command.VolumeUp, p("volume mais"))
        assertEquals(Command.VolumeUp, p("aumentar o volume da música"))
        assertEquals(Command.VolumeDown, p("volume menos"))
    }
}
