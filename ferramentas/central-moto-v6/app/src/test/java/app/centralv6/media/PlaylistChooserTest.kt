package app.centralv6.media

import app.centralv6.media.PlaylistChooser.Choice
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistChooserTest {
    private val salvas = listOf("Rock Nacional", "Estrada", "Samba de Raiz")

    @Test fun perguntaComOsNomes() {
        assertEquals("Qual playlist? Rock Nacional, Estrada ou Samba de Raiz.", PlaylistChooser.question(salvas))
        assertEquals("Qual playlist? Rock ou Samba.", PlaylistChooser.question(listOf("Rock", "Samba")))
    }

    @Test fun respostaPeloNome() {
        assertEquals(Choice.Picked("Estrada"), PlaylistChooser.pick(listOf("estrada"), salvas))
        assertEquals(Choice.Picked("Samba de Raiz"), PlaylistChooser.pick(listOf("a playlist samba de raiz"), salvas))
        assertEquals(Choice.Picked("Rock Nacional"), PlaylistChooser.pick(listOf("rock"), salvas))
        assertEquals(Choice.Picked("Samba de Raiz"), PlaylistChooser.pick(listOf("pode ser samba"), salvas))
    }

    @Test fun respostaPelaPosicao() {
        assertEquals(Choice.Picked("Rock Nacional"), PlaylistChooser.pick(listOf("a primeira"), salvas))
        assertEquals(Choice.Picked("Estrada"), PlaylistChooser.pick(listOf("número 2"), salvas))
        assertEquals(Choice.Picked("Samba de Raiz"), PlaylistChooser.pick(listOf("terceira"), salvas))
        assertEquals(Choice.None, PlaylistChooser.pick(listOf("quarta"), salvas))
    }

    @Test fun cancelarOuNaoEntender() {
        assertEquals(Choice.Cancel, PlaylistChooser.pick(listOf("nenhuma"), salvas))
        assertEquals(Choice.Cancel, PlaylistChooser.pick(listOf("cancelar"), salvas))
        assertEquals(Choice.None, PlaylistChooser.pick(listOf("pagode"), salvas))
        assertEquals(Choice.None, PlaylistChooser.pick(emptyList(), salvas))
        // "ra" é curto demais para casar com parte de "Samba de Raiz".
        assertEquals(Choice.None, PlaylistChooser.pick(listOf("ra"), salvas))
    }

    @Test fun nomePedidoUsaAPlaylistSalva() {
        // "tocar playlist samba" toca a salva "Samba de Raiz" (com o link dela), não uma busca por "samba".
        assertEquals("Samba de Raiz", PlaylistChooser.saved("samba", salvas))
        assertEquals("Estrada", PlaylistChooser.saved("estrada", salvas))
        assertEquals("Rock Nacional", PlaylistChooser.saved("rock nacional", salvas))
        assertEquals(null, PlaylistChooser.saved("pagode", salvas))
        assertEquals(null, PlaylistChooser.saved("rock", emptyList()))
        // Revisão: nome livre não pode virar posição nem casar com um nome salvo menor que ele.
        assertEquals(null, PlaylistChooser.saved("uma noite de samba", salvas))
        assertEquals(null, PlaylistChooser.saved("tres amigos", salvas))
        assertEquals(null, PlaylistChooser.saved("segunda", salvas))
        assertEquals(null, PlaylistChooser.saved("rock internacional", listOf("Rock", "Estrada")))
        assertEquals("Rock", PlaylistChooser.saved("rock", listOf("Rock", "Estrada")))
        // "a" casaria com quase tudo: curto demais.
        assertEquals(null, PlaylistChooser.saved("ra", salvas))
    }

    @Test fun usaAProximaHipoteseSeAPrimeiraNaoServe() {
        assertEquals(Choice.Picked("Estrada"), PlaylistChooser.pick(listOf("entrada", "estrada"), salvas))
    }

    @Test fun nomeQueSaoDuasSalvasNaoEscolheNenhuma() {
        assertEquals(Choice.None, PlaylistChooser.pick(listOf("rock"), listOf("Rock Nacional", "Rock Internacional")))
    }

    @Test fun nomesQueParecemOutraCoisa() {
        // Revisão: "playlist 2" não pode virar "a segunda"; "Nada" é nome, não cancelar.
        assertEquals(Choice.Picked("Playlist 2"), PlaylistChooser.pick(listOf("playlist 2"), listOf("Rock", "Playlist 2")))
        assertEquals(Choice.Picked("Nada"), PlaylistChooser.pick(listOf("nada"), listOf("Rock", "Nada")))
        // Playlist de nome curto não casa com qualquer resposta que contenha a letra.
        assertEquals(Choice.Picked("Rock"), PlaylistChooser.pick(listOf("a segunda opção"), listOf("A", "Rock")))
    }

    @Test fun posicaoComPalavrasDepois() {
        assertEquals(Choice.Picked("Estrada"), PlaylistChooser.pick(listOf("a segunda por favor"), salvas))
        assertEquals(Choice.Picked("Rock Nacional"), PlaylistChooser.pick(listOf("primeira opção"), salvas))
    }

    @Test fun listaLimpa() {
        assertEquals(listOf("Rock", "Samba"), PlaylistChooser.clean(listOf(" Rock ", "", "rock", "Samba")))
        assertEquals(PlaylistChooser.MAX, PlaylistChooser.clean((1..10).map { "P$it" }).size)
    }
}
