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
        if (BuildConfig.DEBUG) Log.i("CentralV6", text)
        val e = Entry(fmt.format(Date()), text)
        _entries.update { (listOf(e) + it).take(MAX) }
    }

    fun clear() = _entries.update { emptyList() }
}
