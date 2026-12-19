package app.centralv6.buttons

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import app.centralv6.calls.CallManager
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.ui.CentralTheme
import app.centralv6.ui.Palette
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Teste dos botões do capacete: pede cada botão (toque curto, duplo e segurar), mostra e fala o
 * que chegou ao celular e guarda a tabela. Serve para saber o que o V6 Plus manda de verdade
 * antes de dar outra função a um botão.
 */
class ButtonTestActivity : ComponentActivity() {
    private enum class Phase { INTRO, RUNNING, DONE }

    private val phase = mutableStateOf(Phase.INTRO)
    private val index = mutableIntStateOf(0)
    private val live = mutableStateListOf<Signal>()
    /** Quando chegou o 1º sinal do passo (0 = nenhum ainda): o Diagnóstico mostra o intervalo entre os sinais. */
    private var firstSignalAt = 0L
    private val results = mutableStateListOf<StepResult>()
    private val saved = mutableStateListOf<StepResult>()
    private var skip = false
    /** Ligação já vista durante o teste (começou por um botão). */
    private var callSeen = false
    private var job: Job? = null
    private var capture: ButtonCapture? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        saved.addAll(load(this))
        setContent { CentralTheme { Screen() } }
    }

    override fun onDestroy() {
        job?.cancel()
        finishCapture()
        super.onDestroy()
    }

    private fun begin() {
        // Dois toques rápidos em "Começar" lançariam dois testes ao mesmo tempo.
        if (job?.isActive == true) return
        results.clear()
        phase.value = Phase.RUNNING
        job = lifecycleScope.launch {
            val app = central
            // Ligação em curso: o teste trataria como "o botão ligou" e desligaria a ligação de verdade.
            if (app.calls.phase() != CallManager.Phase.IDLE) {
                EventLog.add("Teste dos botões: não comecei, há uma ligação em curso")
                app.speaker.speakAndWait("Termine a ligação antes de testar os botões.")
                phase.value = if (saved.isEmpty()) Phase.INTRO else Phase.DONE
                return@launch
            }
            callSeen = false
            try {
                // Funções dos botões ligadas no Modo viagem: dão licença durante o teste.
                ButtonMode.current?.pauseForTest()
                val c = ButtonCapture(this@ButtonTestActivity) { s -> got(s) }
                capture = c
                c.start()
                ButtonTestBus.onAssistant = { got(Signal.ASSISTANT) }
                app.speaker.speakAndWait("Teste dos botões. Vou pedir cada botão do capacete. Espere eu terminar de falar para apertar. Depois de cada um, eu falo o que chegou ao celular.")
                for (i in ButtonPlan.steps.indices) {
                    index.intValue = i
                    live.clear()
                    skip = false
                    EventLog.add("Teste dos botões: passo ${i + 1}/${ButtonPlan.steps.size} (${ButtonPlan.steps[i].button}, ${ButtonPlan.steps[i].gesture.label})")
                    app.speaker.speakAndWait(ButtonPlan.prompt(i))
                    // No limite o volume não muda e o botão pareceria não mandar nada.
                    if (ButtonPlan.steps[i].button.startsWith("Volume") && volumeAtLimit()) {
                        app.speaker.speakAndWait("O volume do celular está no limite. Deixe no meio para este passo contar.")
                    }
                    // O que chegou enquanto eu falava não é deste passo: aperto atrasado do passo anterior,
                    // ou o volume que muda quando o som troca entre o capacete e o celular.
                    if (live.isNotEmpty()) {
                        EventLog.add("Teste dos botões: ignorado (chegou durante a fala): ${ButtonPlan.describe(live.toList())}")
                        live.clear()
                    }
                    firstSignalAt = 0L
                    EventLog.add("Teste dos botões: esperando o aperto (passo ${i + 1}/${ButtonPlan.steps.size})")
                    waitPresses(app.calls)
                    if (skip && live.isEmpty()) {
                        app.speaker.speakAndWait("Pulei.")
                        continue
                    }
                    val got = live.toList()
                    results.add(StepResult(ButtonPlan.steps[i], got))
                    EventLog.add("Teste dos botões: ${ButtonPlan.steps[i].button}, ${ButtonPlan.steps[i].gesture.label} → ${ButtonPlan.describe(got)}")
                    app.speaker.speakAndWait(ButtonPlan.spokenResult(got))
                }
                app.speaker.speakAndWait("Teste terminado. O resultado está na tela.")
            } finally {
                finishCapture()
                if (results.isNotEmpty()) {
                    // Teste parado no meio: troca só os passos feitos agora, sem apagar o resto da tabela.
                    val merged = ButtonPlan.merge(saved.toList(), results.toList())
                    save(this@ButtonTestActivity, merged)
                    saved.clear(); saved.addAll(merged)
                    EventLog.add("Teste dos botões: resultado salvo (${results.size} passos)")
                }
                phase.value = Phase.DONE
            }
        }
    }

    /**
     * Espera até 12 s pelo primeiro aperto; depois mais 2 s, para pegar o 2º toque do toque duplo
     * e o que chega só ao soltar. Se o toque ligar para o último número, desliga na hora.
     */
    private suspend fun waitPresses(calls: CallManager) {
        val start = SystemClock.elapsedRealtime()
        var firstAt = 0L
        while (!skip) {
            val now = SystemClock.elapsedRealtime()
            // Só conta a ligação que começou durante o teste, uma vez por ligação (se não der para
            // desligar sozinho, os passos seguintes não ficam todos marcados como rediscagem).
            val inCall = calls.phase() != CallManager.Phase.IDLE
            if (inCall && !callSeen) {
                callSeen = true
                live.add(Signal.REDIAL)
                if (!calls.endCall()) EventLog.add("Teste dos botões: o botão ligou para o último número; desligue a ligação")
            }
            if (!inCall) callSeen = false
            if (live.isNotEmpty() && firstAt == 0L) firstAt = now
            if (firstAt != 0L && now - firstAt >= 2_000) return
            if (firstAt == 0L && now - start >= 12_000) return
            delay(100)
        }
    }

    /** Sinal recebido no teste; o Diagnóstico mostra quanto tempo depois do 1º do passo ele chegou. */
    private fun got(s: Signal) {
        val now = SystemClock.elapsedRealtime()
        if (firstSignalAt == 0L) firstSignalAt = now
        EventLog.add("Teste dos botões: chegou ${s.label} (+${now - firstSignalAt} ms)")
        live.add(s)
    }

    private fun volumeAtLimit(): Boolean {
        val a = getSystemService(android.media.AudioManager::class.java) ?: return false
        val v = a.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
        return v == 0 || v == a.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC)
    }

    private fun finishCapture() {
        ButtonTestBus.onAssistant = null
        capture?.stop()
        capture = null
        ButtonMode.current?.resumeAfterTest()
    }

    @Composable
    private fun Screen() {
        LazyColumn(
            Modifier.fillMaxSize().background(Palette.bg).safeDrawingPadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Teste dos botões", color = Palette.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
            when (phase.value) {
                Phase.INTRO -> item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "Com o capacete ligado e conectado, o app pede cada botão do V6 Plus (toque curto, dois toques e segurar) " +
                                "e mostra o que chegou ao celular. A música pausa durante o teste e volta no fim. " +
                                "Deixe o volume do celular no meio.",
                            color = Palette.text, fontSize = 18.sp,
                        )
                        Text(
                            "Atenção: segure só 2 segundos. Segurar um botão por mais tempo pode desligar o intercomunicador ou " +
                                "entrar no pareamento. Dois toques no telefone podem ligar para o último número: o app desliga na hora.",
                            color = Palette.bad, fontSize = 16.sp,
                        )
                        BigButton("Começar", Palette.accent, Color.Black) { begin() }
                    }
                }
                Phase.RUNNING -> item {
                    val i = index.intValue
                    val step = ButtonPlan.steps[i]
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Passo ${i + 1} de ${ButtonPlan.steps.size}", color = Palette.muted, fontSize = 16.sp)
                        Text(step.button, color = Palette.text, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                        Text(step.gesture.instruction.replaceFirstChar { it.uppercase() }, color = Palette.text, fontSize = 24.sp)
                        Text(
                            if (live.isEmpty()) "Esperando o botão…" else "Chegou: ${ButtonPlan.describe(live.toList())}",
                            color = if (live.isEmpty()) Palette.muted else Palette.ok, fontSize = 22.sp,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            BigButton("Pular", Palette.cardHigh, Palette.text, Modifier.weight(1f)) { skip = true }
                            BigButton("Parar", Palette.bad, Color.White, Modifier.weight(1f)) { central.speaker.stop(); job?.cancel() }
                        }
                    }
                }
                Phase.DONE -> item {
                    BigButton("Testar de novo", Palette.accent, Color.Black) { begin() }
                }
            }
            if (phase.value != Phase.RUNNING && saved.isNotEmpty()) {
                item { Text("O que cada botão manda ao celular", color = Palette.muted, fontSize = 16.sp) }
                items(saved) { r ->
                    Column(Modifier.fillMaxWidth().background(Palette.cardHigh, RoundedCornerShape(12.dp)).padding(12.dp)) {
                        Text("${r.step.button} · ${r.step.gesture.label}", color = Palette.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(ButtonPlan.describe(r.signals), color = if (r.signals.isEmpty()) Palette.muted else Palette.ok, fontSize = 18.sp)
                        if (r.signals.isNotEmpty()) ButtonPlan.intercomNote(r.step.button)?.let {
                            Text(it, color = Palette.muted, fontSize = 15.sp)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    @Composable
    private fun BigButton(label: String, bg: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
        Button(
            onClick = onClick,
            modifier = modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        ) { Text(label, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
    }

    companion object {
        private const val PREFS = "button_map"
        private const val KEY = "result"

        fun load(context: Context): List<StepResult> =
            ButtonPlan.decode(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))

        private fun save(context: Context, results: List<StepResult>) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY, ButtonPlan.encode(results)) }
        }
    }
}
