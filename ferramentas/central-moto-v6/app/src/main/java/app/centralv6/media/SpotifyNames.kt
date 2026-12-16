package app.centralv6.media

import app.centralv6.BuildConfig
import app.centralv6.core.EventLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Nome da playlist pelo serviço público do Spotify (oEmbed). Só é chamado quando a pessoa cola um link. */
object SpotifyNames {
    sealed interface Lookup {
        data class Found(val name: String) : Lookup
        /** 404: playlist privada (ou apagada). O Spotify só mostra o nome para quem está logado. */
        data object NotPublic : Lookup
        data object Failed : Lookup
    }

    suspend fun lookup(id: String): Lookup = withContext(Dispatchers.IO) {
        var notFound = false
        val name = runCatching {
            val conn = URL(SpotifyLink.oembedUrl(id)).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.setRequestProperty("User-Agent", "CentralV6/${BuildConfig.VERSION_NAME}")
                if (conn.responseCode == 404) notFound = true
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(json).optString("title").trim().takeIf { it.isNotEmpty() }
            } finally {
                conn.disconnect()
            }
        }.onFailure { EventLog.add("Playlist do Spotify: não consegui ler o nome (${it.javaClass.simpleName}: ${it.message})") }
            .getOrNull()
        when {
            name != null -> Lookup.Found(name)
            notFound -> Lookup.NotPublic
            else -> Lookup.Failed
        }
    }
}
