package app.centralv6.core

import android.content.Context
import app.centralv6.calls.Contact
import app.centralv6.media.PlaylistChooser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** Preferências do usuário, guardadas só no aparelho. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("central_v6", Context.MODE_PRIVATE)

    data class Values(
        val confirmCalls: Boolean = true,
        /** false: "ligar para…" e "rediscar" não funcionam com a tela bloqueada. */
        val callsWhenLocked: Boolean = true,
        val announceCaller: Boolean = true,
        val resumeMusicAfterCall: Boolean = true,
        val batteryAlerts: Boolean = true,
        val announceTrack: Boolean = false,
        /** Vento e barulho: voz mais lenta, pausa a música na fala, bipe antes de ouvir. */
        val roadMode: Boolean = true,
        val musicPackage: String = "",
        /** Baixa versões novas sozinho (nunca com o Modo viagem ligado) e avisa para instalar. */
        val autoUpdate: Boolean = true,
        /** Playlists salvas: "tocar minha playlist" lê os nomes e pergunta qual. */
        val playlists: List<String> = emptyList(),
        val favorites: List<Contact> = emptyList(),
    )

    private val _values = MutableStateFlow(load())
    val values: StateFlow<Values> = _values
    val current: Values get() = _values.value

    fun update(transform: (Values) -> Values) {
        val v = transform(current)
        val favs = JSONArray()
        v.favorites.forEach { favs.put(JSONObject().put("name", it.name).put("number", it.number).put("alias", it.alias ?: "")) }
        prefs.edit()
            .putBoolean("confirmCalls", v.confirmCalls)
            .putBoolean("callsWhenLocked", v.callsWhenLocked)
            .putBoolean("announceCaller", v.announceCaller)
            .putBoolean("resumeMusicAfterCall", v.resumeMusicAfterCall)
            .putBoolean("batteryAlerts", v.batteryAlerts)
            .putBoolean("announceTrack", v.announceTrack)
            .putBoolean("roadMode", v.roadMode)
            .putString("musicPackage", v.musicPackage)
            .putBoolean("autoUpdate", v.autoUpdate)
            .putString("playlists", JSONArray(PlaylistChooser.clean(v.playlists)).toString())
            .putString("favorites", favs.toString())
            .apply()
        _values.value = v
    }

    /** Quem tinha só a "Playlist favorita" (versão anterior) começa com ela na lista. */
    private fun loadPlaylists(): List<String> {
        val saved = prefs.getString("playlists", null)
            ?: return PlaylistChooser.clean(listOf(prefs.getString("favoritePlaylist", "") ?: ""))
        return runCatching {
            val arr = JSONArray(saved)
            PlaylistChooser.clean((0 until arr.length()).map { arr.getString(it) })
        }.getOrDefault(emptyList())
    }

    private fun load(): Values {
        val favs = runCatching {
            val arr = JSONArray(prefs.getString("favorites", "[]"))
            (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Contact(o.getString("name"), o.getString("number"), o.optString("alias").ifBlank { null })
            }
        }.getOrDefault(emptyList())
        return Values(
            confirmCalls = prefs.getBoolean("confirmCalls", true),
            callsWhenLocked = prefs.getBoolean("callsWhenLocked", true),
            announceCaller = prefs.getBoolean("announceCaller", true),
            resumeMusicAfterCall = prefs.getBoolean("resumeMusicAfterCall", true),
            batteryAlerts = prefs.getBoolean("batteryAlerts", true),
            announceTrack = prefs.getBoolean("announceTrack", false),
            roadMode = prefs.getBoolean("roadMode", true),
            musicPackage = prefs.getString("musicPackage", "") ?: "",
            autoUpdate = prefs.getBoolean("autoUpdate", true),
            playlists = loadPlaylists(),
            favorites = favs,
        )
    }
}
