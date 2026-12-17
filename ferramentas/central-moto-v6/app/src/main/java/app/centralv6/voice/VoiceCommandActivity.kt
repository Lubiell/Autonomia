package app.centralv6.voice

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import app.centralv6.buttons.ButtonAction
import app.centralv6.buttons.ButtonFunctions
import app.centralv6.buttons.ButtonSlot
import app.centralv6.buttons.ButtonTestBus
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.ui.CentralTheme
import app.centralv6.ui.Palette
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * Tela do assistente. Abre quando você segura o botão de telefone do V6 Plus
 * (se a Central V6 for o app escolhido para "comando de voz") ou pelo botão na tela.
 * O pedido em si é a [VoiceSession]; esta tela só mostra o andamento e os botões grandes.
 */
class VoiceCommandActivity : ComponentActivity() {
    private val status = mutableStateOf("Preparando…")
    private val heard = mutableStateOf("")
    /** Enquanto confirma uma ligação: os botões Sim/Não da tela completam isto. */
    private val tapAnswer = mutableStateOf<CompletableDeferred<Boolean>?>(null)
    /** Enquanto pergunta qual playlist: os nomes e o toque num deles. */
    private val tapPlaylist = mutableStateOf<Pair<List<String>, CompletableDeferred<String>>?>(null)
    private var session: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT < 27) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        setContent {
            CentralTheme {
                Column(
                    Modifier.fillMaxSize().background(Palette.bg).safeDrawingPadding().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(status.value, color = Palette.accent, fontSize = 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Text(heard.value, color = Palette.text, fontSize = 24.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(48.dp))
                    tapAnswer.value?.let { tap ->
                        // Botões grandes para luva: valem junto com a resposta falada.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                onClick = { tap.complete(true) },
                                modifier = Modifier.weight(1f).height(112.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Palette.ok, contentColor = Color.Black),
                            ) { Text("Sim", fontSize = 30.sp, fontWeight = FontWeight.Bold) }
                            Button(
                                onClick = { tap.complete(false) },
                                modifier = Modifier.weight(1f).height(112.dp),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Palette.bad, contentColor = Color.White),
                            ) { Text("Não", fontSize = 30.sp, fontWeight = FontWeight.Bold) }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    tapPlaylist.value?.let { (names, tap) ->
                        // Duas por linha: até 6 playlists cabem na tela com botões grandes.
                        names.chunked(2).forEach { pair ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                pair.forEach { name ->
                                    Button(
                                        onClick = { tap.complete(name) },
                                        modifier = Modifier.weight(1f).height(80.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Palette.accent, contentColor = Color.Black),
                                    ) { Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, textAlign = TextAlign.Center) }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Button(
                        onClick = { cancel() },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Palette.cardHigh, contentColor = Palette.text),
                    ) { Text("Cancelar", fontSize = 22.sp) }
                }
            }
        }
        start(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Botão apertado de novo com o pedido anterior ainda terminando (ex.: o Spotify abriu por cima
        // e esta tela ficou atrás, ainda falando): antes o aperto era ignorado e o assistente parecia
        // não responder mais. Agora interrompe o anterior e atende o novo.
        start(intent, replacing = session?.isActive == true)
    }

    /** O pedido em andamento foi trocado por um novo: o fim dele não fecha a tela. */
    private var replaced = false

    private fun start(intent: Intent?, replacing: Boolean = false) {
        // Teste dos botões aberto: o botão do assistente só é registrado lá, sem abrir o assistente.
        ButtonTestBus.onAssistant?.let { mark ->
            EventLog.add("Teste dos botões: chegou o botão do assistente")
            mark()
            finish()
            return
        }
        val fromButton = intent?.action == Intent.ACTION_VOICE_COMMAND
        // Função escolhida para o botão do assistente na tela "Funções dos botões".
        val s = central.settings.current
        val action = if (fromButton && s.buttonMode) s.buttonActions[ButtonSlot.ASSISTANT] ?: ButtonAction.DEFAULT else ButtonAction.DEFAULT
        if (action != ButtonAction.DEFAULT && action != ButtonAction.ASSISTANT) {
            EventLog.add("Botão do capacete: ${ButtonSlot.ASSISTANT.label} → ${action.label}")
        }
        if (action == ButtonAction.NOTHING) { finish(); return }
        // Só aqui, depois das saídas acima: se a tela fecha sem pedido novo, o anterior termina normal.
        if (replacing) {
            EventLog.add("Botão apertado de novo: interrompi o pedido anterior")
            replaced = true
            central.speaker.stop()
        }
        val initial = ButtonFunctions.commandFor(action, s.roadMode, central.media.isPlaying)
        val origin = if (fromButton) "botão do intercomunicador / comando de voz do sistema" else "tela do app"
        val locked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        if (initial == null) EventLog.add("Assistente acionado ($origin${if (locked) ", tela bloqueada" else ""})")
        val old = session
        session = lifecycleScope.launch {
            // Espera o anterior fechar o microfone e soltar a música antes de abrir de novo.
            old?.cancelAndJoin()
            // Pedido pelo botão no Modo viagem (sem tela) em andamento: este o substitui.
            VoiceSession.claim(this@VoiceCommandActivity) { takenOver() }
            replaced = false
            run(initial)
        }
    }

    private suspend fun run(initial: Command?) {
        val ui = object : VoiceUi {
            override fun status(text: String) { status.value = text }
            override fun heard(text: String) { heard.value = text }
            override fun yesNo(tap: CompletableDeferred<Boolean>?) { tapAnswer.value = tap }
            override fun playlists(choice: Pair<List<String>, CompletableDeferred<String>>?) { tapPlaylist.value = choice }
        }
        try {
            VoiceSession(this, ui).run(initial)
        } finally {
            if (!replaced) {
                VoiceSession.release(this)
                finish()
            }
        }
    }

    /** Outro pedido (botão do capacete no Modo viagem) começou: este para e a tela fecha. */
    private suspend fun takenOver() {
        EventLog.add("Assistente da tela interrompido por um novo pedido do botão")
        session?.cancelAndJoin()
        finish()
    }

    private fun cancel() {
        session?.cancel()
        central.speaker.stop()
        central.headset.closeMic()
        central.speaker.releaseMusic()
        EventLog.add("Assistente cancelado na tela")
        finish()
    }
}
