package app.centralv6.core

import java.text.Normalizer

/** Utilidades de texto para comparar fala reconhecida com nomes e comandos. */
object Text {
    private val accents = Regex("\\p{Mn}+")
    private val nonWord = Regex("[^a-z0-9 ]")
    private val spaces = Regex("\\s+")

    /** "Ligar pra JOÃO!" -> "ligar pra joao" */
    fun normalize(s: String): String {
        val noAccents = accents.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
        return spaces.replace(nonWord.replace(noAccents, " "), " ").trim()
    }

    /** Número de telefone falado dígito a dígito, para o TTS não ler "onze bilhões...". */
    fun spellPhoneNumber(number: String): String {
        val digits = number.filter { it.isDigit() }
        if (digits.isEmpty()) return "número desconhecido"
        return digits.toList().joinToString(" ")
    }
}
