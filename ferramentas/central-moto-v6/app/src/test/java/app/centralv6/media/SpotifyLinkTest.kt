package app.centralv6.media

import app.centralv6.media.SpotifyLink.Parsed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SpotifyLinkTest {
    @Test fun linkCopiadoDoSpotifyViraSoOId() {
        val link = "https://open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ?si=ZiYAkopMTyOXmPrKRv2Crg&utm_source=copy-link&sci=spotify%3Acard-config%3A4juzSfxNitufWADQ6IGpPE"
        assertEquals(Parsed.Playlist("3ZRTge56KgVwj79hEucFBJ"), SpotifyLink.parse(link))
        assertEquals(Parsed.Playlist("3ZRTge56KgVwj79hEucFBJ"), SpotifyLink.parse("  $link\n"))
    }

    @Test fun outrosFormatosDePlaylist() {
        val id = "37i9dQZF1DXcBWIGoYBM5M"
        assertEquals(Parsed.Playlist(id), SpotifyLink.parse("https://open.spotify.com/intl-pt/playlist/$id?si=abc"))
        assertEquals(Parsed.Playlist(id), SpotifyLink.parse("open.spotify.com/playlist/$id"))
        assertEquals(Parsed.Playlist(id), SpotifyLink.parse("https://open.spotify.com/user/fulano/playlist/$id"))
        assertEquals(Parsed.Playlist(id), SpotifyLink.parse("spotify:playlist:$id"))
        assertEquals(Parsed.Playlist(id), SpotifyLink.parse("HTTPS://OPEN.SPOTIFY.COM/playlist/$id"))
    }

    @Test fun recusaOQueNaoEPlaylist() {
        assertEquals(Parsed.NotPlaylist, SpotifyLink.parse("https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy"))
        assertEquals(Parsed.NotPlaylist, SpotifyLink.parse("https://open.spotify.com/track/11dFghVXANMlKmJXsNCbNl?si=x"))
        assertEquals(Parsed.NotPlaylist, SpotifyLink.parse("https://open.spotify.com/playlist/curto"))
        assertEquals(Parsed.NotPlaylist, SpotifyLink.parse("https://music.youtube.com/playlist?list=PL123"))
        assertEquals(Parsed.NotPlaylist, SpotifyLink.parse("https://open.spotify.com.golpe.com/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertEquals(Parsed.ShortLink, SpotifyLink.parse("https://spotify.link/AbCdEf123"))
        assertEquals(Parsed.NotLink, SpotifyLink.parse("Rock Nacional"))
        assertEquals(Parsed.NotLink, SpotifyLink.parse(""))
    }

    @Test fun linkColadoComTextoJunto() {
        assertEquals(
            SpotifyLink.Parsed.Playlist("3ZRTge56KgVwj79hEucFBJ"),
            SpotifyLink.parse("Ouça Estrada no Spotify: https://open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ?si=abc"),
        )
        assertEquals(
            SpotifyLink.Parsed.Playlist("3ZRTge56KgVwj79hEucFBJ"),
            SpotifyLink.parse("Estrada spotify:playlist:3ZRTge56KgVwj79hEucFBJ"),
        )
        assertEquals(SpotifyLink.Parsed.ShortLink, SpotifyLink.parse("Ouça isso https://spotify.link/AbCdEf"))
        assertEquals(SpotifyLink.Parsed.NotPlaylist, SpotifyLink.parse("Olha https://open.spotify.com/album/3ZRTge56KgVwj79hEucFBJ"))
        // Domínio parecido no meio do texto continua recusado.
        assertEquals(SpotifyLink.Parsed.NotPlaylist, SpotifyLink.parse("x https://golpe.com/open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ"))
    }

    @Test fun dominioDentroDeOutroLinkNaoPassaEPontuacaoNoFimPassa() {
        assertEquals(SpotifyLink.Parsed.NotPlaylist, SpotifyLink.parse("https://golpe.com//open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ"))
        assertEquals(SpotifyLink.Parsed.NotPlaylist, SpotifyLink.parse("https://golpe.com/?u=https://open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ"))
        for (end in listOf(".", ",", ")", "!")) assertEquals(
            SpotifyLink.Parsed.Playlist("3ZRTge56KgVwj79hEucFBJ"),
            SpotifyLink.parse("Ouça (https://open.spotify.com/playlist/3ZRTge56KgVwj79hEucFBJ$end"),
        )
    }

    @Test fun nomeEscritoJuntoDoLink() {
        val link = "https://open.spotify.com/playlist/352LP76JIjgMkhw0r6WHZn?si=x&utm_source=copy-link"
        assertEquals("Estrada", SpotifyLink.nameBeside("Estrada $link"))
        assertEquals("Rock da Estrada", SpotifyLink.nameBeside("$link Rock da Estrada"))
        assertEquals("Estrada", SpotifyLink.nameBeside("Estrada - $link"))
        assertEquals("Estrada", SpotifyLink.nameBeside("Estrada: spotify:playlist:352LP76JIjgMkhw0r6WHZn"))
        assertEquals("Estrada", SpotifyLink.nameBeside("Estrada (open.spotify.com/playlist/352LP76JIjgMkhw0r6WHZn)"))
        assertEquals(null, SpotifyLink.nameBeside(link))
        assertEquals(null, SpotifyLink.nameBeside("  $link  "))
    }

    @Test fun nomeDigitadoComSpotifyNaoViraLink() {
        assertEquals(SpotifyLink.Parsed.NotLink, SpotifyLink.parse("Spotify: Top Hits"))
        assertEquals(SpotifyLink.Parsed.NotLink, SpotifyLink.parse("spotify:rock"))
        assertEquals(SpotifyLink.Parsed.NotPlaylist, SpotifyLink.parse("spotify:album:3ZRTge56KgVwj79hEucFBJ"))
    }

    @Test fun enderecosQueOAppUsa() {
        assertEquals("spotify:playlist:3ZRTge56KgVwj79hEucFBJ", SpotifyLink.uri("3ZRTge56KgVwj79hEucFBJ"))
        val url = SpotifyLink.oembedUrl("3ZRTge56KgVwj79hEucFBJ")
        assertEquals("https://open.spotify.com/oembed?url=https%3A%2F%2Fopen.spotify.com%2Fplaylist%2F3ZRTge56KgVwj79hEucFBJ", url)
        assertFalse(url.contains("si="))
    }
}

class PlaylistLinkLookupTest {
    @Test fun achaOLinkPeloNomeSemDiferenciarAcentoEMaiuscula() {
        val v = app.centralv6.core.Settings.Values(
            playlists = listOf("Rock Nacional", "Estrada Sem Fim"),
            spotifyIds = mapOf("Estrada Sem Fim" to "37i9dQZF1DXcBWIGoYBM5M"),
        )
        assertEquals("37i9dQZF1DXcBWIGoYBM5M", v.spotifyIdFor("estrada sem fim"))
        assertEquals(null, v.spotifyIdFor("Rock Nacional"))
        assertEquals(null, v.spotifyIdFor("Samba"))
    }
}
