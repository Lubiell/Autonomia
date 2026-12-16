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

    // IDs do Spotify: 22 caracteres base62. O link pode vir com texto junto ("Ouça Estrada https://…"):
    // procura em qualquer ponto, mas o domínio tem de começar no início, depois de espaço ou logo após
    // "http(s)://" (assim "golpe.com//open.spotify.com/…" não passa). Pontuação de fim de frase depois do ID é aceita.
    private val webRe = Regex(
        """(?:^|[\s(<"'])(?:https?://)?open\.spotify\.com/(?:intl-[a-z]{2}(?:-[a-z]{2})?/)?(?:user/[^/?#\s]+/)?playlist/([A-Za-z0-9]{22})(?=$|[/?#\s.,;:!)>"'])""",
        RegexOption.IGNORE_CASE,
    )
    private val uriRe = Regex("""(?:^|[\s(<"'])spotify:(?:user:[^:\s]+:)?playlist:([A-Za-z0-9]{22})(?=$|[\s.,;!)>"'])""")
    private val shortRe = Regex("""(?:^|[\s(<"'])(?:https?://)?(?:spotify\.link|spoti\.fi|spotify\.app\.link)/""", RegexOption.IGNORE_CASE)
    // Outros links do Spotify (álbum, música…). "spotify:" só conta como link no formato spotify:tipo:id,
    // para não recusar um nome digitado como "Spotify: Top Hits".
    private val anySpotifyRe = Regex("""(?:^|[\s(<"'])(?:https?://)?(?:[a-z0-9-]+\.)*spotify\.com/|(?:^|\s)spotify:[a-z]+:[A-Za-z0-9]""", RegexOption.IGNORE_CASE)
    private val urlRe = Regex("""(?:^|[\s(<"'])https?://""", RegexOption.IGNORE_CASE)

    fun parse(text: String): Parsed {
        val t = text.trim()
        // O ID diferencia maiúsculas: só o domínio e o caminho são lidos sem diferenciar.
        webRe.find(t)?.let { return Parsed.Playlist(it.groupValues[1]) }
        uriRe.find(t)?.let { return Parsed.Playlist(it.groupValues[1]) }
        return when {
            shortRe.containsMatchIn(t) -> Parsed.ShortLink
            anySpotifyRe.containsMatchIn(t) -> Parsed.NotPlaylist
            urlRe.containsMatchIn(t) -> Parsed.NotPlaylist
            else -> Parsed.NotLink
        }
    }

    private val linkToken = Regex("""^[(<"']*(?:https?://)?(?:[a-z0-9-]+\.)*(?:spotify\.com|spotify\.link|spoti\.fi|spotify\.app\.link)/\S*$|^[(<"']*spotify:[a-z]+:\S*$""", RegexOption.IGNORE_CASE)

    /**
     * Nome escrito junto do link ("Estrada https://open.spotify.com/playlist/…" → "Estrada").
     * null quando só veio o link. Serve para playlist privada, cujo nome o Spotify não mostra sem login.
     */
    fun nameBeside(text: String): String? =
        text.trim().split(Regex("""\s+""")).filterNot { linkToken.matches(it) }.joinToString(" ")
            .trim { it.isWhitespace() || it in ":-–—|()<>\"'" }
            .takeIf { it.isNotEmpty() }

    /** O que o Spotify entende para tocar ("spotify:playlist:ID"). */
    fun uri(id: String) = "spotify:playlist:$id"

    /** Serviço público do Spotify que devolve o nome da playlist (sem login). Leva só o link limpo. */
    fun oembedUrl(id: String): String =
        "https://open.spotify.com/oembed?url=" + URLEncoder.encode("https://open.spotify.com/playlist/$id", "UTF-8")
}
