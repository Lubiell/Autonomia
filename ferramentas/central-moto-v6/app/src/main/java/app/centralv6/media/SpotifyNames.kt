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
    suspend fun title(id: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(SpotifyLink.oembedUrl(id)).openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 10_000
                conn.readTimeout = 10_000
                conn.setRequestProperty("User-Agent", "CentralV6/${BuildConfig.VERSION_NAME}")
                if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
                val json = conn.inputStream.bufferedReader().use { it.readText() }
                JSONObject(json).optString("title").trim().takeIf { it.isNotEmpty() }
            } finally {
                conn.disconnect()
            }
        }.onFailure { EventLog.add("Playlist do Spotify: não consegui ler o nome (${it.javaClass.simpleName}: ${it.message})") }
            .getOrNull()
    }
}
