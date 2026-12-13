package app.centralv6.calls

import app.centralv6.core.Text

data class Contact(val name: String, val number: String, val alias: String? = null)

sealed interface MatchResult {
    data class Single(val contact: Contact) : MatchResult
    data class Ambiguous(val options: List<Contact>) : MatchResult
    data object None : MatchResult
}

/**
 * Encontra o contato pelo nome falado. Nunca escolhe sozinho entre dois candidatos
 * diferentes: devolve [MatchResult.Ambiguous] e o assistente pede para repetir.
 */
object ContactMatcher {
    private const val MIN_PREFIX = 3
    private val leading = Regex("^(?:o|a|os|as|meu|minha|pro|pra|para) ")

    fun match(spoken: String, favorites: List<Contact>, contacts: List<Contact>): MatchResult {
        val full = Text.normalize(spoken)
        if (full.isEmpty()) return MatchResult.None

        // 1) Apelido de favorito ("minha esposa"), com e sem artigo.
        val stripped = leading.replace(full, "")
        favorites.filter { f -> f.alias?.let { Text.normalize(it) }?.let { it == full || it == stripped || leading.replace(it, "") == stripped } == true }
            .let { if (it.isNotEmpty()) return pick(it) }

        val all = favorites + contacts
        // 2) Nome igual.
        all.filter { Text.normalize(it.name) == stripped }.let { if (it.isNotEmpty()) return pick(it) }

        // 3) Todas as palavras faladas começam palavras do nome ("joao" -> "João Silva").
        //    Começo de palavra só com 3 letras ou mais: "ligar para a" não pode achar "Ana".
        val words = stripped.split(" ").filter { it.isNotEmpty() }
        if (words.isEmpty()) return MatchResult.None
        fun fits(spokenWord: String, nameWord: String) =
            if (spokenWord.length >= MIN_PREFIX) nameWord.startsWith(spokenWord) else nameWord == spokenWord
        all.filter { c ->
            val nameWords = Text.normalize(c.name).split(" ")
            words.all { w -> nameWords.any { fits(w, it) } } && nameWords.firstOrNull()?.let { fits(words.first(), it) } == true
        }.let { if (it.isNotEmpty()) return pick(it) }

        return MatchResult.None
    }

    /** Mesmo número repetido (contato duplicado, favorito + agenda) conta como um só. */
    private fun pick(found: List<Contact>): MatchResult {
        val unique = found.distinctBy { it.number.filter(Char::isDigit).takeLast(8) }
        return if (unique.size == 1) MatchResult.Single(unique.first()) else MatchResult.Ambiguous(unique.take(3))
    }
}
