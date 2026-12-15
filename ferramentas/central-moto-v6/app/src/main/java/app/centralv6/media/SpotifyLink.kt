package app.centralv6.media

import java.net.URLEncoder

/**
 * Link de playlist do Spotify ("Compartilhar > Copiar link"). Sem Android, para dar para testar.
 * Guarda só o ID da playlist: os parâmetros de rastreio do link (si, utm_*, sci) são descartados.
 */
object SpotifyLink {
    const val PACKAGE = "com.spotify.music"

    sealed interface Parsed {
        data class Playlist(val id: String) : Parsed
        /** spotify.link/… ou spoti.fi/…: precisaria seguir o redirecionamento (fora do escopo). */
        data object ShortLink : Parsed
        /** Link do Spotify, mas de álbum, música, artista… */
        data object NotPlaylist : Parsed
        /** Não é link: é um nome digitado. */
        data object NotLink : Parsed
    }

    // IDs do Spotify: 22 caracteres base62.
    private val webRe = Regex(
        """^(?:https?://)?open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:user/[^/?#]+/)?playlist/([A-Za-z0-9]{22})(?:[/?#].*)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val uriRe = Regex("""^spotify:(?:user:[^:]+:)?playlist:([A-Za-z0-9]{22})$""")
    private val shortRe = Regex("""^(?:https?://)?(?:spotify\.link|spoti\.fi|spotify\.app\.link)/""", RegexOption.IGNORE_CASE)
    private val anySpotifyRe = Regex("""^(?:https?://)?(?:[a-z0-9-]+\.)*spotify\.com/|^spotify:""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Parsed {
        val t = text.trim()
        // O ID diferencia maiúsculas: só o domínio e o caminho são lidos sem diferenciar.
        webRe.find(t)?.let { return Parsed.Playlist(it.groupValues[1]) }
        uriRe.find(t)?.let { return Parsed.Playlist(it.groupValues[1]) }
        return when {
            shortRe.containsMatchIn(t) -> Parsed.ShortLink
            anySpotifyRe.containsMatchIn(t) -> Parsed.NotPlaylist
            t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true) -> Parsed.NotPlaylist
            else -> Parsed.NotLink
        }
    }

    /** O que o Spotify entende para tocar ("spotify:playlist:ID"). */
    fun uri(id: String) = "spotify:playlist:$id"

    /** Serviço público do Spotify que devolve o nome da playlist (sem login). Leva só o link limpo. */
    fun oembedUrl(id: String): String =
        "https://open.spotify.com/oembed?url=" + URLEncoder.encode("https://open.spotify.com/playlist/$id", "UTF-8")
}
