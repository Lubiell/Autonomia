package app.centralv6.media

import app.centralv6.core.Text

/**
 * Playlists salvas: "tocar minha playlist" lê os nomes e pergunta qual tocar.
 * Sem Android, para dar para testar.
 */
object PlaylistChooser {
    /** O assistente lê todas em voz alta: mais que isso fica longo demais na estrada. */
    const val MAX = 6

    sealed interface Choice {
        data class Picked(val name: String) : Choice
        data object Cancel : Choice
        data object None : Choice
    }

    /** Sem vazias, sem repetidas (ignorando maiúsculas e acentos), no máximo [MAX]. */
    fun clean(names: List<String>): List<String> =
        names.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(Text::normalize).take(MAX)

    /** "Qual playlist? Rock, Estrada ou Samba." */
    fun question(names: List<String>): String {
        val list = if (names.size <= 1) names.joinToString() else names.dropLast(1).joinToString(", ") + " ou " + names.last()
        return "Qual playlist? $list."
    }

    private val ordinals = listOf(
        setOf("primeira", "primeiro", "1", "um", "uma"),
        setOf("segunda", "segundo", "2", "dois", "duas"),
        setOf("terceira", "terceiro", "3", "tres"),
        setOf("quarta", "quarto", "4", "quatro"),
        setOf("quinta", "quinto", "5", "cinco"),
        setOf("sexta", "sexto", "6", "seis"),
    )
    private val cancelWords = setOf("cancelar", "cancela", "nenhuma", "nenhum", "esquece", "nada", "deixa pra la", "nao")
    private val filler = Regex("^(?:(?:quero|pode ser|toca|tocar|toque|coloca|colocar|a|o|playlist|numero|opcao) )+")

    /**
     * "Tocar playlist samba": se o nome pedido é (parte de) uma playlist salva, usa a salva
     * (com o link do Spotify, se tiver). Senão devolve null e quem chamou busca pelo nome falado.
     */
    fun saved(query: String, names: List<String>): String? {
        // Não usa o pick: lá "uma"/"tres" é posição e um nome salvo dentro da frase vale; aqui o
        // pedido é nome livre ("uma noite de samba", "rock internacional") e escolheria a errada.
        val q = Text.normalize(query)
        if (q.isEmpty()) return null
        val norm = names.map(Text::normalize)
        norm.indexOf(q).takeIf { it >= 0 }?.let { return names[it] }
        if (q.length < 3) return null
        return norm.indices.filter { norm[it].contains(q) }.singleOrNull()?.let { names[it] }
    }

    /** Entende a resposta: o nome (ou parte dele), "a segunda", "número 2", ou "nenhuma". */
    fun pick(options: List<String>, names: List<String>): Choice {
        val normNames = names.map(Text::normalize)
        for (raw in options) {
            val full = Text.normalize(raw)
            // Nome inteiro primeiro, antes de tirar palavras: "Playlist 2" ou "Nada" são nomes válidos.
            normNames.indexOf(full).takeIf { it >= 0 }?.let { return Choice.Picked(names[it]) }
            val t = full.replace(filler, "").trim()
            if (t.isEmpty()) continue
            normNames.indexOf(t).takeIf { it >= 0 }?.let { return Choice.Picked(names[it]) }
            if (t in cancelWords) return Choice.Cancel
            val idx = ordinals.indexOfFirst { t in it }
            if (idx in names.indices) return Choice.Picked(names[idx])
            // Parte do nome ("estrada" para "Estrada 2025"), com 3 letras ou mais dos dois lados:
            // senão uma playlist "A" casaria com qualquer resposta que tenha a letra a.
            if (t.length >= 3) {
                val hits = normNames.indices.filter { i ->
                    normNames[i].contains(t) || (normNames[i].length >= 3 && t.contains(normNames[i]))
                }
                if (hits.size == 1) return Choice.Picked(names[hits.single()])
            }
            // "a primeira por favor", "segunda opção": vale a primeira palavra.
            val first = ordinals.indexOfFirst { t.substringBefore(' ') in it }
            if (first in names.indices) return Choice.Picked(names[first])
        }
        return Choice.None
    }
}
