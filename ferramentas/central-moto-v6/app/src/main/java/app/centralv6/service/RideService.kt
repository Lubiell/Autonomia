package app.centralv6.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.centralv6.R
import app.centralv6.buttons.ButtonMode
import app.centralv6.calls.CallWatcher
import app.centralv6.central
import app.centralv6.core.BatteryAlertPolicy
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Modo viagem: serviço em primeiro plano (notificação fixa) que mantém o app vivo com a
 * tela desligada para anunciar chamadas, bateria fraca e queda do intercomunicador.
 * Não fica ouvindo o microfone: o assistente só abre quando você aperta o botão.
 * Com "Funções dos botões" ligado, também recebe os botões de música do capacete ([ButtonMode])
 * e pede o tipo "microfone" ao Android, para o assistente ouvir com a tela desligada.
 */
class RideService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var calls: CallWatcher? = null
    private var started = false
    private val battery = BatteryAlertPolicy()
    private var startedAt = 0L
    private var buttons: ButtonMode? = null
    /** O Android liberou o microfone com a tela desligada (tipo "microfone" aceito, ou Android < 11). */
    private var micReady = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (level < 0 || scale <= 0) return
            val pct = level * 100 / scale
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val crossed = battery.onLevel(pct, charging) ?: return
            if (central.settings.current.batteryAlerts) {
                EventLog.add("Bateria do celular em $pct%")
                central.speaker.speak("Atenção: bateria do celular em $pct por cento")
            }
            if (crossed <= 5) EventLog.add("Bateria crítica")
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startedAt = System.currentTimeMillis()
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel(CHANNEL, "Modo viagem", NotificationManager.IMPORTANCE_LOW))
        }
        if (!goForeground()) { stopSelf(); return }
        started = true

        calls = CallWatcher(this).also { it.start() }
        ContextCompat.registerReceiver(this, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        central.headset.refresh()
        central.media.start()
        central.media.onTrackChanged = { n ->
            if (central.settings.current.announceTrack && n.title != null) central.speaker.speak("Tocando ${n.title}${n.artist?.let { ", de $it" } ?: ""}")
        }

        // Aviso de conexão/queda do intercomunicador (só nas mudanças, não no estado inicial).
        scope.launch {
            var first = true
            central.headset.state.distinctUntilChangedBy { it.hfpDevice }.collect { st ->
                if (!first) {
                    if (st.hfpDevice != null) central.speaker.speak("Intercomunicador conectado")
                    else {
                        EventLog.add("Intercomunicador desconectado durante o Modo viagem")
                        // Sem o capacete, o aviso sai pelo alto-falante do celular.
                        central.speaker.speak("Atenção: intercomunicador desconectado")
                    }
                }
                first = false
            }
        }
        // Funções dos botões: liga e desliga junto com a chave da tela, sem reiniciar o Modo viagem.
        scope.launch {
            var last: Boolean? = null
            // retry: o acesso a notificações foi liberado depois (sem ele as funções não ligam).
            central.settings.values.map { it.buttonMode }.distinctUntilChanged().combine(retry) { on, _ -> on }.collect { on ->
                if (on == last) {
                    // Mesma chave: só tenta de novo se não ligou da outra vez.
                    if (on && buttons == null) buttons = ButtonMode(this@RideService, scope) { micReady }.takeIf { it.start() }
                    return@collect
                }
                // A chave mudou com o app aberto: dá para pedir (ou devolver) o tipo "microfone" agora.
                if (last != null) goForeground()
                last = on
                buttons?.stop()
                buttons = if (on) ButtonMode(this@RideService, scope) { micReady }.takeIf { it.start() } else null
            }
        }
        _running.value = true
        EventLog.add("Modo viagem ligado")
        central.speaker.speak("Modo viagem ativado")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
        if (!started) { super.onDestroy(); return }
        buttons?.stop()
        buttons = null
        calls?.stop()
        runCatching { unregisterReceiver(batteryReceiver) }
        central.media.onTrackChanged = null
        scope.cancel()
        _running.value = false
        val minutes = (System.currentTimeMillis() - startedAt) / 60_000
        EventLog.add("Modo viagem desligado — duração: $minutes min")
        central.speaker.speak("Modo viagem desligado. Duração: $minutes minutos")
        super.onDestroy()
    }

    /**
     * Primeiro plano. Com as funções dos botões ligadas pede também o tipo "microfone": no Android 11+
     * é o que deixa o assistente ouvir com a tela desligada. Só é aceito com o app aberto (ligar o Modo
     * viagem pela tela); se o Android recusar, segue sem ele.
     * Android 14+: sem a permissão de Bluetooth, o tipo "aparelho conectado" é recusado. Não trava: só não liga.
     */
    private fun goForeground(): Boolean {
        val wantMic = central.settings.current.buttonMode && Build.VERSION.SDK_INT >= 30 &&
            Permissions.granted(this, Manifest.permission.RECORD_AUDIO)
        if (wantMic) {
            val ok = runCatching {
                ServiceCompat.startForeground(
                    this, 1, notification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            }.onFailure { EventLog.add("Microfone com a tela desligada não liberado: ${it.message}") }.isSuccess
            if (ok) {
                if (!micReady) EventLog.add("Modo viagem: microfone liberado para a tela desligada")
                micReady = true
                return true
            }
        }
        micReady = Build.VERSION.SDK_INT < 30
        return runCatching {
            ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }.onFailure { EventLog.add("Modo viagem não pôde iniciar: ${it.message}") }.isSuccess
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RideService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Central V6 — Modo viagem")
            .setContentText(
                if (central.settings.current.buttonMode) "Chamadas, bateria, conexão e botões do capacete ativos"
                else "Anúncio de chamadas, bateria e conexão ativos",
            )
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Desligar", stop)
            .build()
    }

    companion object {
        private const val CHANNEL = "ride"
        private const val ACTION_STOP = "app.centralv6.STOP"
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running
        private val retry = MutableStateFlow(0)

        /** Tenta ligar de novo as funções dos botões que não ligaram (ex.: acesso a notificações liberado agora). */
        fun retryButtons() { retry.value++ }

        fun start(context: Context) = ContextCompat.startForegroundService(context, Intent(context, RideService::class.java))
        fun stop(context: Context) = context.stopService(Intent(context, RideService::class.java))
    }
}
