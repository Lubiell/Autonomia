package app.centralv6.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.centralv6.BuildConfig
import app.centralv6.calls.Contact
import app.centralv6.buttons.ButtonConfigActivity
import app.centralv6.buttons.ButtonTestActivity
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.core.Text
import app.centralv6.media.PlaylistChooser
import app.centralv6.media.SpotifyLink
import app.centralv6.media.SpotifyNames
import app.centralv6.service.RideService
import app.centralv6.update.Updater
import app.centralv6.voice.VoiceCommandActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@Composable
fun Dashboard(
    resumeTick: Int,
    pickedContact: MutableStateFlow<Contact?>,
    onRequestPermissions: (Array<String>) -> Unit,
    onPickContact: () -> Unit,
) {
    val ctx = LocalContext.current
    val app = ctx.central
    val headset by app.headset.state.collectAsState()
    val now by app.media.now.collectAsState()
    val settings by app.settings.values.collectAsState()
    val riding by RideService.running.collectAsState()
    val log by EventLog.entries.collectAsState()
    val battery = rememberBattery(ctx)
    val missing = remember(resumeTick) { Permissions.missing(ctx) }
    val notifAccess = remember(resumeTick) { Permissions.notificationAccess(ctx) }
    val batteryFree = remember(resumeTick) { Permissions.batteryUnrestricted(ctx) }
    val picked by pickedContact.collectAsState()

    LazyColumn(
        // safeDrawingPadding: no Android 15+ a tela vai até as bordas; sem isso o topo
        // (e a chave do Modo viagem) fica embaixo da barra de status.
        Modifier.fillMaxSize().background(Palette.bg).safeDrawingPadding().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Central V6", color = Palette.text, fontSize = 28.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        }

        // Modo viagem: a linha inteira é a chave, grande o bastante para luva.
        item {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (riding) Palette.cardHigh else Palette.card)
                    .toggleable(value = riding, role = Role.Switch, onValueChange = { on ->
                    if (on) {
                        if (!Permissions.bluetoothAllowed(ctx)) EventLog.add("Conceda a permissão de Bluetooth antes do Modo viagem")
                        else {
                            if (missing.isNotEmpty()) EventLog.add("Modo viagem sem: ${missing.joinToString("; ") { it.why }}")
                            RideService.start(ctx)
                        }
                    } else RideService.stop(ctx)
                    })
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Modo viagem", color = Palette.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (riding) "ligado" else "desligado", color = Palette.muted, fontSize = 14.sp)
                }
                Switch(checked = riding, onCheckedChange = null)
            }
        }

        // Status
        item {
            // IntrinsicSize.Min + fillMaxHeight: os três quadros ficam da mesma altura.
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusTile(
                    "Capacete",
                    headset.hfpDevice ?: headset.a2dpDevice ?: if (!headset.permission) "sem permissão" else "não conectado",
                    headset.connected,
                    detail = listOfNotNull(
                        if (headset.hfpDevice != null) "chamadas" else null,
                        if (headset.a2dpDevice != null) "música" else null,
                        if (headset.micOpen) "mic aberto" else null,
                    ).joinToString(" · ").ifEmpty { null },
                )
                StatusTile("Bluetooth", if (headset.bluetoothOn) "ligado" else "desligado", headset.bluetoothOn)
                StatusTile("Bateria", "${battery.first}%", battery.first > 20 || battery.second, detail = if (battery.second) "carregando" else null)
            }
        }

        // Assistente
        item {
            WideButton("🎙  Assistente de voz", Palette.accent, Color.Black, height = 96) {
                ctx.startActivity(Intent(ctx, VoiceCommandActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        // Música
        item {
            Card {
                Text("Música", color = Palette.muted, fontSize = 14.sp)
                Text(
                    when {
                        !now.access -> "Libere o acesso a notificações para ver a música"
                        now.title == null -> "Nada tocando"
                        else -> now.title!!
                    },
                    color = Palette.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = if (now.access) 1 else 2, overflow = TextOverflow.Ellipsis,
                )
                listOfNotNull(now.artist, now.app).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                    Text(it, color = Palette.muted, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("⏮", Palette.cardHigh, Palette.text) { app.media.previous() }
                    BigButton(if (now.playing) "⏸" else "▶", Palette.accent, Color.Black) { app.media.togglePlay() }
                    BigButton("⏭", Palette.cardHigh, Palette.text) { app.media.next() }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("Vol −", Palette.cardHigh, Palette.text, height = 64) { app.media.volumeDown() }
                    BigButton("Vol +", Palette.cardHigh, Palette.text, height = 64) { app.media.volumeUp() }
                }
            }
        }

        // Chamadas
        item {
            Card {
                Text("Chamadas", color = Palette.muted, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                settings.favorites.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { f ->
                            BigButton("📞 ${f.alias ?: f.name}", Palette.cardHigh, Palette.text, height = 64) {
                                app.calls.call(ctx, f.number)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("↻ Rediscar", Palette.cardHigh, Palette.text, height = 64) {
                        app.calls.lastDialedNumber()?.let { app.calls.call(ctx, it) } ?: EventLog.add("Sem último número (ou sem permissão)")
                    }
                    BigButton("+ Favorito", Palette.cardHigh, Palette.text, height = 64) { onPickContact() }
                }
                if (settings.favorites.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    settings.favorites.forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${f.alias?.let { "\"$it\" → " } ?: ""}${f.name}", color = Palette.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            TextButton(onClick = { app.settings.update { v -> v.copy(favorites = v.favorites - f) } }) { Text("remover", color = Palette.bad) }
                        }
                    }
                }
            }
        }


        // Permissões e configuração do botão
        item {
            Card {
                Text("Configuração", color = Palette.muted, fontSize = 14.sp)
                if (missing.isEmpty()) Text("Permissões: todas concedidas ✔", color = Palette.ok, fontSize = 16.sp)
                else {
                    missing.forEach { Text("• ${it.why}", color = Palette.text, fontSize = 15.sp) }
                    Spacer(Modifier.height(8.dp))
                    WideButton("Conceder permissões", Palette.accent, Color.Black, height = 56) {
                        onRequestPermissions(missing.map { it.permission }.toTypedArray())
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (!notifAccess) {
                    Text("Acesso a notificações: necessário para ler a música atual.", color = Palette.text, fontSize = 15.sp)
                    // "Configuração restrita" só existe do Android 13 em diante.
                    if (android.os.Build.VERSION.SDK_INT >= 33) Text(
                        "Se aparecer \"Configuração restrita\" (APK instalado fora da Play Store): abra Informações do app > ⋮ (canto superior) > Permitir configurações restritas, e tente de novo.",
                        color = Palette.muted, fontSize = 13.sp,
                    )
                    WideButton("Liberar acesso a notificações", Palette.cardHigh, Palette.text, height = 56) {
                        ctx.startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                } else Text("Acesso a notificações ✔", color = Palette.ok, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                if (!batteryFree) {
                    Text("Bateria: o Android pode fechar o Modo viagem com a tela desligada. Em Bateria, escolha \"Sem restrições\".", color = Palette.text, fontSize = 15.sp)
                    WideButton("Abrir ajustes de bateria do app", Palette.cardHigh, Palette.text, height = 56) {
                        ctx.startActivity(
                            Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                } else Text("Bateria sem restrições ✔", color = Palette.ok, fontSize = 16.sp)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Botão do capacete: segure o botão de telefone (verde) do V6 Plus. Se o Android perguntar qual app usar, escolha \"Central V6\" e \"Sempre\". Se abrir o Bixby ou o Google direto (Samsung): Configurações > Aplicativos > Escolher aplicativos padrão > Aplicativo de assistente digital > \"Nenhum\", e teste de novo.",
                    color = Palette.muted, fontSize = 14.sp,
                )
            }
        }

        // Preferências
        item {
            Card {
                Text("Preferências", color = Palette.muted, fontSize = 14.sp)
                Toggle("Pedir \"sim\" antes de ligar", settings.confirmCalls) { c -> app.settings.update { it.copy(confirmCalls = c) } }
                Toggle("Ligar por voz com a tela bloqueada", settings.callsWhenLocked) { c -> app.settings.update { it.copy(callsWhenLocked = c) } }
                Toggle("Anunciar quem está ligando", settings.announceCaller) { c -> app.settings.update { it.copy(announceCaller = c) } }
                Toggle("Retomar música após ligação", settings.resumeMusicAfterCall) { c -> app.settings.update { it.copy(resumeMusicAfterCall = c) } }
                Toggle("Avisar bateria fraca (20%, 10%, 5%)", settings.batteryAlerts) { c -> app.settings.update { it.copy(batteryAlerts = c) } }
                Toggle("Falar o nome de cada música nova", settings.announceTrack) { c -> app.settings.update { it.copy(announceTrack = c) } }
                Toggle("Modo estrada: bipe antes de ouvir, voz mais lenta e música pausada na fala", settings.roadMode) { c -> app.settings.update { it.copy(roadMode = c) } }
                Spacer(Modifier.height(8.dp))
                Text("App de música padrão (para \"tocar playlist\")", color = Palette.text, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Spotify" to "com.spotify.music", "YT Music" to "com.google.android.apps.youtube.music", "Qualquer" to "").forEach { (label, pkg) ->
                        val sel = settings.musicPackage == pkg
                        BigButton(label, if (sel) Palette.accent else Palette.cardHigh, if (sel) Color.Black else Palette.text, height = 52) {
                            app.settings.update { it.copy(musicPackage = pkg) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // Playlists salvas: "tocar minha playlist" lê os nomes e pergunta qual tocar.
                Text("Minhas playlists (\"tocar minha playlist\")", color = Palette.text, fontSize = 15.sp)
                Text(
                    "O assistente fala os nomes e pergunta qual tocar. Com uma só, toca direto. Cole o link da playlist do Spotify (Compartilhar > Copiar link) para tocar exatamente ela (playlist privada: escreva o nome antes do link), ou escreva o nome como está no app de música.",
                    color = Palette.muted, fontSize = 13.sp,
                )
                settings.playlists.forEachIndexed { i, name ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${i + 1}. $name", color = Palette.text, fontSize = 16.sp)
                            if (settings.spotifyIdFor(name) != null) Text("pelo link do Spotify", color = Palette.muted, fontSize = 12.sp)
                        }
                        TextButton(onClick = { app.settings.update { v -> v.copy(playlists = v.playlists - name) } }) {
                            Text("remover", color = Palette.bad)
                        }
                    }
                }
                if (settings.playlists.size < PlaylistChooser.MAX) {
                    var newPlaylist by remember { mutableStateOf("") }
                    var busy by remember { mutableStateOf(false) }
                    var message by remember { mutableStateOf<String?>(null) }
                    val scope = rememberCoroutineScope()
                    val add: () -> Unit = add@{
                        val text = newPlaylist.trim()
                        if (text.isEmpty() || busy) return@add
                        when (val link = SpotifyLink.parse(text)) {
                            SpotifyLink.Parsed.NotLink -> {
                                app.settings.update { v -> v.copy(playlists = PlaylistChooser.clean(v.playlists + text)) }
                                newPlaylist = ""
                                message = null
                            }
                            SpotifyLink.Parsed.ShortLink ->
                                message = "Link curto não funciona. No Spotify, use Compartilhar > Copiar link e cole de novo."
                            SpotifyLink.Parsed.NotPlaylist ->
                                message = "Esse link não é de playlist do Spotify."
                            is SpotifyLink.Parsed.Playlist -> {
                                val save: (String) -> Unit = { name ->
                                    var existing: String? = null
                                    app.settings.update { v ->
                                        // Nome repetido (mesmo com outra caixa ou acento): fica o nome que já estava
                                        // e o link passa a ser o novo.
                                        existing = v.playlists.firstOrNull { Text.normalize(it) == Text.normalize(name) }
                                        val saved = existing ?: name
                                        v.copy(
                                            playlists = PlaylistChooser.clean(v.playlists + saved),
                                            spotifyIds = v.spotifyIds.filterKeys { Text.normalize(it) != Text.normalize(saved) } + (saved to link.id),
                                        )
                                    }
                                    EventLog.add("Playlist adicionada pelo link")
                                    newPlaylist = ""
                                    message = existing?.let { "$it já estava na lista; agora toca pelo link" } ?: "Adicionada: $name"
                                }
                                // Nome escrito junto do link vale sem consultar o Spotify (serve para playlist privada).
                                val typed = SpotifyLink.nameBeside(text)
                                if (typed != null) {
                                    save(typed)
                                } else {
                                    busy = true
                                    message = "Buscando o nome da playlist…"
                                    scope.launch {
                                        val found = SpotifyNames.lookup(link.id)
                                        busy = false
                                        when (found) {
                                            is SpotifyNames.Lookup.Found -> save(found.name)
                                            SpotifyNames.Lookup.NotPublic -> message =
                                                "Essa playlist é privada no Spotify, então o nome não aparece. Escreva o nome antes do link " +
                                                    "(ex.: Estrada https://open.spotify.com/…) ou deixe a playlist pública no Spotify."
                                            SpotifyNames.Lookup.Failed -> message =
                                                "Não consegui ler o nome da playlist. Confira a internet e tente de novo, " +
                                                    "ou escreva o nome antes do link."
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newPlaylist,
                            onValueChange = { newPlaylist = it },
                            label = { Text("Nome ou link da playlist") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { add() }),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = add,
                            enabled = newPlaylist.isNotBlank() && !busy,
                            modifier = Modifier.height(56.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Color.Black),
                        ) { Text("Adicionar") }
                    }
                    message?.let { Text(it, color = Palette.muted, fontSize = 13.sp) }
                } else {
                    Text("Limite de ${PlaylistChooser.MAX} playlists: o assistente lê todas em voz alta.", color = Palette.muted, fontSize = 13.sp)
                }
            }
        }

        // Atualização automática
        item {
            val update by app.updater.state.collectAsState()
            val scope = rememberCoroutineScope()
            Card {
                Text("Atualização", color = Palette.muted, fontSize = 14.sp)
                Text("Versão instalada: ${BuildConfig.VERSION_NAME}", color = Palette.text, fontSize = 16.sp)
                Toggle("Atualizar automaticamente (baixa sozinho, nunca com o Modo viagem ligado)", settings.autoUpdate) { c ->
                    app.settings.update { it.copy(autoUpdate = c) }
                }
                Text(
                    when (val u = update) {
                        Updater.State.Idle -> "Confere a cada 12 h e ao abrir o app."
                        Updater.State.Checking -> "Procurando…"
                        Updater.State.UpToDate -> "Você está na versão mais nova."
                        is Updater.State.Downloading -> "Baixando a versão ${u.versionCode}…"
                        is Updater.State.Ready -> "Versão ${u.versionCode} pronta para instalar."
                        is Updater.State.Failed -> u.message
                    },
                    color = Palette.muted, fontSize = 14.sp,
                )
                Spacer(Modifier.height(8.dp))
                val ready = update as? Updater.State.Ready
                if (ready != null) {
                    WideButton("Instalar atualização (versão ${ready.versionCode})", Palette.accent, Color.Black, height = 64) {
                        (ctx as? Activity)?.let(app.updater::install)
                    }
                } else {
                    WideButton("Procurar atualização agora", Palette.cardHigh, Palette.text, height = 56) {
                        scope.launch { app.updater.checkAndDownload(force = true) }
                    }
                }
            }
        }

        // Diagnóstico
        item {
            Card {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Diagnóstico", color = Palette.muted, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { EventLog.clear() }) { Text("limpar") }
                }
                Text("Aperte cada botão do V6 Plus e veja aqui o que chegou ao celular.", color = Palette.muted, fontSize = 13.sp)
                Spacer(Modifier.height(8.dp))
                WideButton("Teste dos botões do capacete", Palette.cardHigh, Palette.text, height = 64) {
                    ctx.startActivity(Intent(ctx, ButtonTestActivity::class.java))
                }
                Spacer(Modifier.height(8.dp))
                WideButton("Funções dos botões (tela desligada)", Palette.cardHigh, Palette.text, height = 64) {
                    ctx.startActivity(Intent(ctx, ButtonConfigActivity::class.java))
                }
                Spacer(Modifier.height(8.dp))
                if (log.isEmpty()) Text("Nenhum evento ainda.", color = Palette.muted, fontSize = 14.sp)
                log.take(40).forEach { e -> Text("${e.time}  ${e.text}", color = Palette.text, fontSize = 13.sp) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // Apelido do favorito escolhido na agenda.
    picked?.let { contact ->
        var alias by remember(contact) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pickedContact.value = null },
            title = { Text("Novo favorito: ${contact.name}") },
            text = {
                Column {
                    Text("Apelido para o comando de voz (opcional). Ex.: \"minha esposa\".")
                    OutlinedTextField(value = alias, onValueChange = { alias = it }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    app.settings.update { v -> v.copy(favorites = v.favorites + contact.copy(alias = alias.trim().ifBlank { null })) }
                    pickedContact.value = null
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { pickedContact.value = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun rememberBattery(ctx: Context): Pair<Int, Boolean> {
    val state = produceState(0 to false) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                value = level to (st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL)
            }
        }
        ContextCompat.registerReceiver(ctx, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        awaitDispose { ctx.unregisterReceiver(receiver) }
    }
    return state.value
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.card).padding(16.dp),
    ) { content() }
}

@Composable
private fun RowScope.StatusTile(title: String, value: String, ok: Boolean, detail: String? = null) {
    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(Palette.card).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.size(10.dp).clip(CircleShape).background(if (ok) Palette.ok else Palette.bad))
            Spacer(Modifier.size(6.dp))
            Text(title, color = Palette.muted, fontSize = 12.sp, maxLines = 1)
        }
        Text(value, color = Palette.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        detail?.let { Text(it, color = Palette.muted, fontSize = 12.sp, maxLines = 2) }
    }
}

@Composable
private fun RowScope.BigButton(label: String, bg: Color, fg: Color, height: Int = 80, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(height.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        // Margem menor que a padrão (24 dp): em linhas de 3 botões o texto não cabia ("YT Mu…").
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        val size = if (label.length <= 2) 30.sp else 18.sp
        // Encolhe a letra só o necessário para o texto inteiro caber (fonte grande do celular, tela estreita).
        Text(
            label, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = size, stepSize = 1.sp),
        )
    }
}

/** Botão de largura total (fora de uma linha). */
@Composable
private fun WideButton(label: String, bg: Color, fg: Color, height: Int = 80, onClick: () -> Unit) {
    Row { BigButton(label, bg, fg, height, onClick) }
}

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // A linha inteira liga e desliga (alvo de no mínimo 56 dp, para luva).
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Palette.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.size(8.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
