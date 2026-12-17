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
        // nome falado que não está todo num contato não inventa um parecido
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

    @Test fun nomeSalvoComArtigo() {
        val pai = Contact("Meu Pai", "11 96666-5555")
        val mae = Contact("Minha Mãe", "11 96666-4444")
        val lista = agenda + pai + mae
        assertEquals(MatchResult.Single(pai), ContactMatcher.match("meu pai", emptyList(), lista))
        assertEquals(MatchResult.Single(pai), ContactMatcher.match("pai", emptyList(), lista))
        assertEquals(MatchResult.Single(mae), ContactMatcher.match("minha mae", emptyList(), lista))
    }

    @Test fun mesmoNomeComDoisNumerosNaoEAmbiguo() {
        val trabalho = Contact("João Silva", "11 3333-2222")
        assertEquals(MatchResult.Single(joao), ContactMatcher.match("joao silva", emptyList(), listOf(joao, trabalho)))
        // nomes diferentes continuam ambíguos
        assertTrue(ContactMatcher.match("joao", emptyList(), listOf(joao, trabalho, joaoPedro)) is MatchResult.Ambiguous)
    }

    private val carlosCurto = Contact("Al Souza", "11 93333-4444")
}
