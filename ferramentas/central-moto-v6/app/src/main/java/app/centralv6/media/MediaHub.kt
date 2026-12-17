package app.centralv6.media

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.MediaStore
import android.app.SearchManager
import android.view.KeyEvent
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Controle de música de qualquer app compatível com os controles de mídia do Android
 * (Spotify, YouTube Music, Deezer...). Lê a faixa atual e manda play/pause/próxima.
 */
class MediaHub(private val context: Context) {
    data class NowPlaying(val title: String? = null, val artist: String? = null, val app: String? = null, val playing: Boolean = false, val access: Boolean = false)

    private val audio = context.getSystemService(AudioManager::class.java)
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, MediaAccessService::class.java)
    private var controller: MediaController? = null
    private val _now = MutableStateFlow(NowPlaying())
    val now: StateFlow<NowPlaying> = _now
    private var listening = false
    var onTrackChanged: ((NowPlaying) -> Unit)? = null
    /**
     * Botões do capacete no Modo viagem: a Central V6 é quem recebe as teclas de mídia. Sem player
     * visível, a tecla mandada daqui voltaria para nós; quem pôs isto manda a tecla por fora.
     */
    var keyBypass: ((Int) -> Boolean)? = null
    private var stoppedAt = 0L

    /** A sessão da própria Central V6 (botões do capacete, teste dos botões) não é o player de música. */
    private fun List<MediaController>?.player() = this?.firstOrNull { it.packageName != context.packageName }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> attach(list.player()) }

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish(logChange = true)
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish(logChange = false)
        override fun onSessionDestroyed() = attach(null)
    }

    /** Começa a acompanhar. Sem "acesso a notificações" o Android não deixa; aí só os botões funcionam. */
    fun start() {
        if (!Permissions.notificationAccess(context)) {
            _now.value = NowPlaying(access = false)
            return
        }
        if (!listening) {
            runCatching { sessions.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent) }
                .onSuccess { listening = true }
                .onFailure { EventLog.add("Sem acesso às sessões de mídia: ${it.message}") }
        }
        attach(runCatching { sessions.getActiveSessions(listenerComponent).player() }.getOrNull())
    }

    private fun attach(c: MediaController?) {
        if (c?.sessionToken == controller?.sessionToken && c != null) return
        controller?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback)
        if (c != null) EventLog.add("Player ativo: ${appLabel(c.packageName)}")
        publish(logChange = false)
    }

    private fun publish(logChange: Boolean) {
        val c = controller
        val meta = c?.metadata
        val playing = c?.playbackState?.state == PlaybackState.STATE_PLAYING
        val old = _now.value
        val n = NowPlaying(
            title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            app = c?.packageName?.let(::appLabel),
            playing = playing,
            access = true,
        )
        _now.value = n
        if (old.playing && !n.playing) stoppedAt = SystemClock.elapsedRealtime()
        if (old.playing != n.playing && c != null) EventLog.add(if (playing) "Música: tocando" else "Música: pausada")
        if (logChange && n.title != null && n.title != old.title) {
            EventLog.add("Faixa: ${n.title}${n.artist?.let { " — $it" } ?: ""}")
            onTrackChanged?.invoke(n)
        }
    }

    fun play() = controller?.transportControls?.play() ?: key(KeyEvent.KEYCODE_MEDIA_PLAY)
    fun pause() = controller?.transportControls?.pause() ?: key(KeyEvent.KEYCODE_MEDIA_PAUSE)
    fun next() = controller?.transportControls?.skipToNext() ?: key(KeyEvent.KEYCODE_MEDIA_NEXT)
    fun previous() = controller?.transportControls?.skipToPrevious() ?: key(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    fun togglePlay() = if (_now.value.playing) pause() else play()
    fun stop() = controller?.transportControls?.stop() ?: key(KeyEvent.KEYCODE_MEDIA_STOP)
    fun fastForward() = controller?.transportControls?.fastForward() ?: key(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
    fun rewind() = controller?.transportControls?.rewind() ?: key(KeyEvent.KEYCODE_MEDIA_REWIND)
    val isPlaying get() = _now.value.playing

    /** Tocava agora ou parou há pouco (a chamada costuma pausar a música antes do aviso chegar). */
    fun playedRecently(windowMs: Long = 5_000) = isPlaying || SystemClock.elapsedRealtime() - stoppedAt < windowMs

    fun volumeUp() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, 0)
    fun volumeDown() = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, 0)

    /** NEEDS_SCREEN: sem tela aberta (Android 10+) não dá para abrir o app de música. */
    enum class SearchRoute { SESSION, APP, FAILED, NEEDS_SCREEN }

    /** Android 10+ bloqueia abrir app a partir do fundo (assistente pelo botão no Modo viagem, sem tela). */
    private fun cannotOpen(host: Context) = host !is Activity && Build.VERSION.SDK_INT >= 29

    /**
     * "Tocar playlist X". Primeiro pede direto à sessão de música ativa (funciona com a
     * tela bloqueada, sem abrir nada), se ela aceitar busca e for do app escolhido.
     * Senão abre o app de música com MEDIA_PLAY_FROM_SEARCH (Spotify e YouTube Music
     * aceitam; o resultado depende do app). Abrir o app precisa de uma tela aberta, e com a
     * tela bloqueada o app só aparece depois de desbloquear.
     */
    fun playFromSearch(activity: Context, query: String, playlist: Boolean, packageName: String): SearchRoute {
        val c = controller
        val actions = c?.playbackState?.actions ?: 0L
        if (c != null && (packageName.isBlank() || c.packageName == packageName) &&
            (actions and PlaybackState.ACTION_PLAY_FROM_SEARCH) != 0L
        ) {
            val extras = Bundle().apply {
                if (playlist) {
                    putString(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/playlist")
                    putString("android.intent.extra.playlist", query)
                }
            }
            if (runCatching { c.transportControls.playFromSearch(query, extras) }.isSuccess) {
                EventLog.add("Busca de música enviada direto ao ${c.packageName}")
                return SearchRoute.SESSION
            }
        }
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            if (playlist) {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/playlist")
                putExtra("android.intent.extra.playlist", query)
            }
            if (packageName.isNotBlank()) setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (cannotOpen(activity)) {
            EventLog.add("Busca de música: sem tela aberta não dá para abrir o app de música")
            return SearchRoute.NEEDS_SCREEN
        }
        return if (runCatching { activity.startActivity(i) }.isSuccess) SearchRoute.APP else SearchRoute.FAILED
    }

    /**
     * Playlist salva pelo link: toca exatamente aquela playlist no Spotify.
     * 1) Sessão do Spotify já aberta e que aceita tocar por endereço: pede direto (sem abrir tela) e
     *    confere por até 4 s se começou a tocar outra coisa; se não, segue para o passo 2.
     * 2) Senão abre o Spotify na playlist com ":play" no fim (pede para começar a tocar; o resultado
     *    depende da versão do Spotify). null = Spotify não instalado: quem chamou busca pelo nome.
     */
    suspend fun playSpotifyPlaylist(activity: Context, id: String): SearchRoute? {
        val spotify = runCatching {
            if (Permissions.notificationAccess(context)) sessions.getActiveSessions(listenerComponent).firstOrNull { it.packageName == SpotifyLink.PACKAGE } else null
        }.getOrNull()
        val actions = spotify?.playbackState?.actions ?: 0L
        if (spotify != null && (actions and PlaybackState.ACTION_PLAY_FROM_URI) != 0L) {
            val before = trackKey(spotify)
            val wasPlaying = spotify.playbackState?.state == PlaybackState.STATE_PLAYING
            val stamp = spotify.playbackState?.lastPositionUpdateTime
            if (runCatching { spotify.transportControls.playFromUri(Uri.parse(SpotifyLink.uri(id)), Bundle()) }.isSuccess) {
                // O Spotify pode aceitar o pedido e não fazer nada: só conta se passou a tocar, trocou de música
                // ou mandou estado novo de reprodução (cobre a mesma playlist recomeçando na mesma faixa).
                repeat(16) {
                    delay(250)
                    val state = spotify.playbackState
                    val playing = state?.state == PlaybackState.STATE_PLAYING
                    if (playing && (!wasPlaying || trackKey(spotify) != before || state?.lastPositionUpdateTime != stamp)) {
                        EventLog.add("Playlist pelo link: pedido direto ao Spotify aberto")
                        return SearchRoute.SESSION
                    }
                }
                EventLog.add("Playlist pelo link: o Spotify não começou a tocar pelo pedido direto; abrindo o Spotify")
            }
        }
        // Depois da espera a tela de voz pode ter fechado: abrir por ela falharia calado.
        if (activity is android.app.Activity && (activity.isFinishing || activity.isDestroyed)) {
            EventLog.add("Playlist pelo link: a tela de voz fechou antes de abrir o Spotify")
            return SearchRoute.FAILED
        }
        if (cannotOpen(activity)) {
            EventLog.add("Playlist pelo link: sem tela aberta não dá para abrir o Spotify")
            return SearchRoute.NEEDS_SCREEN
        }
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(SpotifyLink.uri(id) + ":play")).apply {
            setPackage(SpotifyLink.PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return if (runCatching { activity.startActivity(i) }.isSuccess) {
            EventLog.add(
                if (spotify == null) "Playlist pelo link: abri o Spotify na playlist"
                else "Playlist pelo link: o Spotify aberto não aceita pedido direto; abri o Spotify na playlist",
            )
            SearchRoute.APP
        } else {
            EventLog.add("Playlist pelo link: Spotify não encontrado; buscando pelo nome")
            null
        }
    }

    private fun trackKey(c: MediaController): String? = c.metadata?.let {
        it.getString(MediaMetadata.METADATA_KEY_MEDIA_ID) ?: (it.getString(MediaMetadata.METADATA_KEY_TITLE) + "|" + it.getString(MediaMetadata.METADATA_KEY_ARTIST))
    }

    /** Sem sessão visível: manda a tecla de mídia para o último player, como faria o capacete. */
    private fun key(code: Int) {
        if (keyBypass?.invoke(code) == true) return
        dispatchKey(code)
    }

    /** Aperta e solta a tecla de mídia: o Android entrega ao app de música da vez. */
    fun dispatchKey(code: Int) {
        val t = SystemClock.uptimeMillis()
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        audio.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)
}
