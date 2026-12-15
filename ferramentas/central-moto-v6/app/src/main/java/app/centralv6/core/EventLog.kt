package app.centralv6.core

import android.util.Log
import app.centralv6.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Registro de diagnóstico mostrado na tela inicial. Serve para validar no capacete real
 * o que cada botão do V6 Plus realmente manda para o celular.
 */
object EventLog {
    data class Entry(val time: String, val text: String)

    private const val MAX = 200
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    fun add(text: String) {
        // Log do sistema (logcat) só em build de desenvolvimento ou emulador, e sem números de telefone:
        // no celular de verdade, nomes e falas ficam só na tela do app.
        if (BuildConfig.DEBUG || Device.isEmulator) Log.i("CentralV6", redactNumbers(text))
        val e = Entry(fmt.format(Date()), text)
        _entries.update { (listOf(e) + it).take(MAX) }
    }

    fun clear() = _entries.update { emptyList() }

    /** Troca sequências de 4+ dígitos (com espaço, traço, parêntese ou +) por "…". */
    private val phoneLike = Regex("""[+(]?\d[\d ()-]{2,}\d""")

    fun redactNumbers(text: String): String = phoneLike.replace(text) { m ->
        if (m.value.count(Char::isDigit) >= 4) "…" else m.value
    }
}
