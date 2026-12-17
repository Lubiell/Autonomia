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
 * Funções dos botões: escolhe o que cada sinal do capacete faz (tocar/pausar, próxima...).
 * Vale no Modo viagem, também com a tela desligada. O teste dos botões mostra qual botão manda cada sinal.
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
    }

    @Composable
    private fun Screen() {
        val app = central
        val v by app.settings.values.collectAsState()
        val riding by RideService.running.collectAsState()
        val results = tested.value
        // Os sinais que o teste viu aparecem primeiro.
        val slots = ButtonSlot.entries.sortedBy { if (ButtonFunctions.seenBy(results, it).isNotEmpty()) 0 else 1 }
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
            items(slots) { slot ->
                SlotRow(slot, v.buttonActions[slot] ?: ButtonAction.DEFAULT, ButtonFunctions.seenBy(results, slot), results.isNotEmpty()) { a ->
                    app.settings.update { it.copy(buttonActions = (it.buttonActions + (slot to a)).filterValues { x -> x != ButtonAction.DEFAULT }) }
                    EventLog.add("Funções dos botões: ${slot.label} → ${ButtonFunctions.actionLabel(slot, a)}")
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    @Composable
    private fun SlotRow(slot: ButtonSlot, action: ButtonAction, seenBy: List<Step>, tested: Boolean, onPick: (ButtonAction) -> Unit) {
        var open by remember { mutableStateOf(false) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Palette.card).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(slot.label, color = Palette.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text(
                when {
                    seenBy.isNotEmpty() -> "Chega por: " + seenBy.joinToString("; ") { "${it.button} (${it.gesture.label})" }
                    tested -> "Nenhum botão mandou isto no teste."
                    else -> "Faça o teste para saber qual botão manda isto."
                },
                color = if (seenBy.isNotEmpty()) Palette.ok else Palette.muted, fontSize = 15.sp,
            )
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
