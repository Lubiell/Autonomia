package app.centralv6.calls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactMatcherTest {
    private val joao = Contact("João Silva", "+55 11 91234-5678")
    private val joana = Contact("Joana Souza", "11 98888-0000")
    private val joaoPedro = Contact("João Pedro", "11 97777-1111")
    private val esposa = Contact("Ana Lima", "11 95555-2222", alias = "esposa")
    private val agenda = listOf(joao, joana, Contact("Carlos", "11 94444-3333"))

    @Test fun nomeUnico() {
        assertEquals(MatchResult.Single(joao), ContactMatcher.match("joao", emptyList(), agenda))
        assertEquals(MatchResult.Single(joao), ContactMatcher.match("joao silva", emptyList(), agenda + joaoPedro))
    }

    @Test fun apelidoDeFavoritoComArtigo() {
        assertEquals(MatchResult.Single(esposa), ContactMatcher.match("minha esposa", listOf(esposa), agenda))
        assertEquals(MatchResult.Single(esposa), ContactMatcher.match("esposa", listOf(esposa), agenda))
    }

    @Test fun doisJoaoViraAmbiguo() {
        val r = ContactMatcher.match("joao", emptyList(), agenda + joaoPedro)
        assertTrue(r is MatchResult.Ambiguous)
        assertEquals(2, (r as MatchResult.Ambiguous).options.size)
    }

    @Test fun mesmoNumeroDuplicadoNaoEAmbiguo() {
        val dup = Contact("João Silva", "11912345678")
        assertEquals(MatchResult.Single(joao), ContactMatcher.match("joao", emptyList(), listOf(joao, dup)))
    }

    @Test fun inexistente() {
        assertEquals(MatchResult.None, ContactMatcher.match("roberto", emptyList(), agenda))
        // "jo" não pode casar com "Carlos" nem inventar
        assertEquals(MatchResult.None, ContactMatcher.match("silva joao pereira", emptyList(), agenda))
    }

    @Test fun comecoDeNomeSoComTresLetras() {
        val ana = Contact("Ana Lima", "11 95555-2222")
        val lista = listOf(ana, joao, Contact("Carlos", "11 94444-3333"))
        assertEquals(MatchResult.None, ContactMatcher.match("a", emptyList(), lista))
        assertEquals(MatchResult.None, ContactMatcher.match("jo", emptyList(), lista))
        assertEquals(MatchResult.Single(ana), ContactMatcher.match("ana", emptyList(), lista))
        assertEquals(MatchResult.Single(joao), ContactMatcher.match("joa", emptyList(), lista))
        assertEquals(MatchResult.Single(carlosCurto), ContactMatcher.match("al", emptyList(), listOf(carlosCurto, ana)))
    }

    private val carlosCurto = Contact("Al Souza", "11 93333-4444")
}
