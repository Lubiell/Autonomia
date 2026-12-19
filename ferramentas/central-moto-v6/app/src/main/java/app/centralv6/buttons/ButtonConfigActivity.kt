package app.centralv6.buttons

import android.content.Intent
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.service.RideService
import app.centralv6.ui.CentralTheme
import app.centralv6.ui.Palette

/**
 * Funções dos botões: escolhe o que cada botão do capacete faz. Com o teste dos botões feito, a lista é
 * por botão e gesto (B · toque duplo...); a função vai para o sinal que esse botão manda, porque o celular
 * só recebe o sinal. Sem o teste, a lista é por sinal. Vale no Modo viagem, também com a tela desligada.
 */
class ButtonConfigActivity : ComponentActivity() {
    private val tested = mutableStateOf<List<StepResult>>(emptyList())
    private val notifAccess = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { CentralTheme { Screen() } }
    }

    override fun onResume() {
        super.onResume()
        // Volta do teste dos botões ou da tela de acesso a notificações: relê.
        tested.value = ButtonTestActivity.load(this)
        notifAccess.value = Permissions.notificationAccess(this)
        // Acesso liberado agora, com o Modo viagem já ligado: as funções ligam sem precisar desligar a chave.
        if (notifAccess.value) RideService.retryButtons()
    }

    @Composable
    private fun Screen() {
        val app = central
        val v by app.settings.values.collectAsState()
        val riding by RideService.running.collectAsState()
        val results = tested.value
        val pick: (ButtonSlot, ButtonAction) -> Unit = { slot, a ->
            app.settings.update { it.copy(buttonActions = (it.buttonActions + (slot to a)).filterValues { x -> x != ButtonAction.DEFAULT }) }
            EventLog.add("Funções dos botões: ${slot.label} → ${ButtonFunctions.actionLabel(slot, a)}")
        }
        LazyColumn(
            Modifier.fillMaxSize().background(Palette.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Text("Funções dos botões", color = Palette.accent, fontSize = 30.sp, fontWeight = FontWeight.Bold) }
            item {
                Text(
                    "No Modo viagem, a Central V6 recebe os botões de música do capacete, também com a tela desligada, e faz a função " +
                        "que você escolher. O que ficar \"Normal\" vai para o app de música, como antes.",
                    color = Palette.text, fontSize = 17.sp,
                )
            }
            item {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).background(Palette.card)
                        .toggleable(value = v.buttonMode, role = Role.Switch) { on ->
                            app.settings.update { it.copy(buttonMode = on) }
                            EventLog.add("Funções dos botões: ${if (on) "ligadas" else "desligadas"}")
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Usar as funções dos botões", color = Palette.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Spacer(Modifier.size(8.dp))
                    Switch(checked = v.buttonMode, onCheckedChange = null)
                }
            }
            if (!notifAccess.value) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Falta liberar o acesso a notificações da Central V6: sem ele não dá para repassar a música ao Spotify.",
                        color = Palette.bad, fontSize = 16.sp,
                    )
                    Big("Liberar acesso a notificações", Palette.cardHigh, Palette.text) {
                        startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
            }
            if (v.buttonMode) item {
                Text(
                    if (riding) "Modo viagem ligado: as funções já estão valendo."
                    else "Ligue o Modo viagem com o app aberto: é ele que recebe os botões com a tela desligada.",
                    color = if (riding) Palette.ok else Palette.muted, fontSize = 16.sp,
                )
            }
            item {
                Text(
                    "Experimental: se o app de música tomar os botões para ele, a Central V6 tenta pegar de volta quando a música começa. " +
                        "Volume e o \"segurar telefone\" o próprio capacete e o Android tratam; aqui só muda o que o assistente faz.",
                    color = Palette.muted, fontSize = 14.sp,
                )
            }
            item {
                Big(if (results.isEmpty()) "Fazer o teste dos botões (saber qual botão manda cada sinal)" else "Refazer o teste dos botões", Palette.cardHigh, Palette.text) {
                    startActivity(Intent(this@ButtonConfigActivity, ButtonTestActivity::class.java))
                }
            }
            if (results.isNotEmpty()) {
                item {
                    Text("Escolha a função de cada botão", color = Palette.accent, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                }
                item {
                    Text(
                        "O celular não sabe qual botão foi apertado, só o sinal que chega. Botões que mandam o mesmo sinal " +
                            "dividem a mesma função: mudar um muda o outro.",
                        color = Palette.muted, fontSize = 15.sp,
                    )
                }
                // Na ordem do painel, como no teste.
                items(results) { r ->
                    val slot = ButtonFunctions.slotForResult(r.signals)
                    val others = slot?.let { s -> ButtonFunctions.seenBy(results, s).filter { it != r.step } }.orEmpty()
                    ButtonRow(r, slot, slot?.let { v.buttonActions[it] } ?: ButtonAction.DEFAULT, others) { a -> slot?.let { pick(it, a) } }
                }
            } else {
                item {
                    Text(
                        "Sem o teste, dá para escolher só pelo sinal. Faça o teste para escolher por botão.",
                        color = Palette.muted, fontSize = 15.sp,
                    )
                }
                items(ButtonSlot.entries) { slot ->
                    SlotRow(slot, v.buttonActions[slot] ?: ButtonAction.DEFAULT) { a -> pick(slot, a) }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    /** Um botão/gesto do teste: o sinal que manda e a função escolhida (ou por que não dá). */
    @Composable
    private fun ButtonRow(r: StepResult, slot: ButtonSlot?, action: ButtonAction, sharing: List<Step>, onPick: (ButtonAction) -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.card).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("${r.step.button} · ${r.step.gesture.label}", color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (slot == null) {
                Text(ButtonFunctions.whyNotConfigurable(r.signals), color = Palette.muted, fontSize = 15.sp)
                return@Column
            }
            Text("Chega: ${ButtonPlan.describe(r.signals)}", color = Palette.ok, fontSize = 15.sp)
            ButtonPlan.intercomNote(r.step.button)?.let {
                Text("$it Se escolher uma função, ela pode rodar toda vez que o intercom conectar ou desconectar.", color = Palette.bad, fontSize = 15.sp)
            }
            if (sharing.isNotEmpty()) {
                Text(
                    "Mesmo sinal de: " + sharing.joinToString("; ") { "${it.button} · ${it.gesture.label}" } + ". A função vale para todos.",
                    color = Palette.bad, fontSize = 15.sp,
                )
            }
            ActionPicker(slot, action, onPick)
        }
    }

    /** Sem o teste: um sinal do capacete e a função escolhida. */
    @Composable
    private fun SlotRow(slot: ButtonSlot, action: ButtonAction, onPick: (ButtonAction) -> Unit) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.card).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(slot.label, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            ActionPicker(slot, action, onPick)
        }
    }

    @Composable
    private fun ActionPicker(slot: ButtonSlot, action: ButtonAction, onPick: (ButtonAction) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Box {
            Big(ButtonFunctions.actionLabel(slot, action), if (action == ButtonAction.DEFAULT) Palette.cardHigh else Palette.accent,
                if (action == ButtonAction.DEFAULT) Palette.text else Color.Black) { open = true }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                ButtonAction.entries.forEach { a ->
                    DropdownMenuItem(
                        text = { Text(ButtonFunctions.actionLabel(slot, a), fontSize = 18.sp) },
                        onClick = { open = false; onPick(a) },
                        modifier = Modifier.heightIn(min = 52.dp),
                    )
                }
            }
        }
    }

    @Composable
    private fun Big(label: String, bg: Color, fg: Color, onClick: () -> Unit) {
        Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        ) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}
