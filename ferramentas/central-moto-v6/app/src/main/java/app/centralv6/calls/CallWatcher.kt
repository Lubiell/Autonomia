package app.centralv6.calls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import app.centralv6.central
import app.centralv6.core.EventLog
import app.centralv6.core.Text

/**
 * Observa o estado do telefone durante o Modo viagem:
 * anuncia quem liga, avisa chamada perdida e retoma a música ao desligar.
 */
class CallWatcher(private val context: Context) {
    private val app = context.central
    private val handler = Handler(Looper.getMainLooper())
    private var lastState = TelephonyManager.EXTRA_STATE_IDLE
    private var answered = false
    private var musicWasPlaying = false
    private var announcedFor: String? = null
    private var currentNumber: String? = null

    private val receiver = object : BroadcastReceiver() {
        @Suppress("DEPRECATION") // EXTRA_INCOMING_NUMBER: obsoleto, mas é o único jeito sem virar app de telefone padrão.
        override fun onReceive(c: Context, intent: Intent) {
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            // O Android manda este aviso duas vezes: uma sem número e outra com (se houver READ_CALL_LOG).
            val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            onState(state, number)
        }
    }

    fun start() {
        ContextCompat.registerReceiver(context, receiver, IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED), ContextCompat.RECEIVER_EXPORTED)
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
        handler.removeCallbacksAndMessages(null)
    }

    private fun onState(state: String, number: String?) {
        val s = app.settings.current
        when (state) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                if (lastState != TelephonyManager.EXTRA_STATE_RINGING) {
                    EventLog.add("Chamada recebida (HFP/telefone tocando)")
                    answered = false
                    announcedFor = null
                    musicWasPlaying = app.media.playedRecently()
                }
                if (number != null) currentNumber = number
                val name = app.calls.nameFor(currentNumber)
                app.calls.setStatus(CallManager.Status(CallManager.Phase.RINGING, currentNumber, name))
                // Espera um pouco pelo segundo aviso, que traz o número.
                if (s.announceCaller && announcedFor == null) {
                    handler.removeCallbacksAndMessages(ANNOUNCE)
                    handler.postAtTime({ announce() }, ANNOUNCE, android.os.SystemClock.uptimeMillis() + 700)
                }
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (lastState == TelephonyManager.EXTRA_STATE_RINGING) answered = true
                if (lastState == TelephonyManager.EXTRA_STATE_IDLE) musicWasPlaying = app.media.playedRecently() // ligação feita por você
                handler.removeCallbacksAndMessages(ANNOUNCE)
                app.calls.setStatus(app.calls.status.value.copy(phase = CallManager.Phase.IN_CALL))
                EventLog.add("Ligação em andamento")
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                handler.removeCallbacksAndMessages(ANNOUNCE)
                val prev = lastState
                val who = app.calls.status.value.let { it.name ?: it.number?.let(Text::spellPhoneNumber) }
                app.calls.setStatus(CallManager.Status())
                val rejected = CallEndPolicy.rejectedRecently(android.os.SystemClock.elapsedRealtime(), app.calls.rejectedAtMs)
                val decision = CallEndPolicy.onIdle(prev.toPrev(), answered, rejected, s.resumeMusicAfterCall, musicWasPlaying)
                if (decision.missedCall) {
                    EventLog.add("Chamada perdida")
                    app.speaker.speak(if (who != null) "Chamada perdida de $who" else "Chamada perdida")
                }
                if (prev != TelephonyManager.EXTRA_STATE_IDLE) {
                    EventLog.add("Ligação encerrada")
                    if (decision.resumeMusic) {
                        // O V6 às vezes já retoma sozinho; só manda play se continuar parada.
                        handler.postDelayed({ if (!app.media.isPlaying) { app.media.play(); EventLog.add("Música retomada após a ligação") } }, 2_000)
                    }
                }
                currentNumber = null
                musicWasPlaying = false
                app.calls.rejectedAtMs = 0L
            }
        }
        lastState = state
    }

    private fun announce() {
        val st = app.calls.status.value
        if (st.phase != CallManager.Phase.RINGING) return
        val text = when {
            st.name != null -> "Ligação de ${st.name}"
            st.number != null -> "Ligação do número ${Text.spellPhoneNumber(st.number)}"
            else -> "Ligação recebida"
        }
        announcedFor = st.number ?: "?"
        app.speaker.speak(text)
    }

    private fun String.toPrev() = when (this) {
        TelephonyManager.EXTRA_STATE_RINGING -> CallEndPolicy.Prev.RINGING
        TelephonyManager.EXTRA_STATE_OFFHOOK -> CallEndPolicy.Prev.OFFHOOK
        else -> CallEndPolicy.Prev.IDLE
    }

    private companion object { val ANNOUNCE = Any() }
}
