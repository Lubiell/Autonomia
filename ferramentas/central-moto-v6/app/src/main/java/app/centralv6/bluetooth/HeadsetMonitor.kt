package app.centralv6.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Acompanha o intercomunicador pelos perfis Bluetooth padrão:
 * HFP (chamadas e microfone) e A2DP (música). O V6 Plus não tem protocolo próprio aberto;
 * tudo o que o app enxerga passa por esses perfis.
 */
class HeadsetMonitor(private val context: Context) {
    data class State(
        val bluetoothOn: Boolean = false,
        val permission: Boolean = false,
        val hfpDevice: String? = null,
        val a2dpDevice: String? = null,
        val micOpen: Boolean = false,
    ) {
        val connected get() = hfpDevice != null || a2dpDevice != null
    }

    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var headsetProxy: BluetoothHeadset? = null
    private var a2dpProxy: BluetoothA2dp? = null
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state
    private var started = false
    private var headsetRequested = false
    private var a2dpRequested = false
    private val headsetReady = MutableStateFlow(false)

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val on = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON
                    EventLog.add(if (on) "Bluetooth ligado" else "Bluetooth desligado")
                }
                BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ->
                    EventLog.add("HFP (chamadas): ${deviceName(intent)} ${stateText(intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1))}")
                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ->
                    EventLog.add("A2DP (música): ${deviceName(intent)} ${stateText(intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1))}")
                BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED -> {
                    val s = intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                    EventLog.add(if (s == BluetoothHeadset.STATE_AUDIO_CONNECTED) "Microfone do capacete aberto (SCO)" else if (s == BluetoothHeadset.STATE_AUDIO_DISCONNECTED) "Microfone do capacete fechado" else "SCO: estado $s")
                }
            }
            refresh()
        }
    }

    fun start() {
        if (started) return
        started = true
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_AUDIO_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        connectProxies()
        refresh()
    }

    /** Chamar de novo depois que o usuário conceder BLUETOOTH_CONNECT. */
    fun connectProxies() {
        val a = adapter ?: return
        if (!Permissions.bluetoothAllowed(context)) return
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                when (profile) {
                    BluetoothProfile.HEADSET -> { headsetProxy = proxy as BluetoothHeadset; headsetReady.value = true }
                    BluetoothProfile.A2DP -> a2dpProxy = proxy as BluetoothA2dp
                }
                refresh()
            }
            override fun onServiceDisconnected(profile: Int) {
                if (profile == BluetoothProfile.HEADSET) { headsetProxy = null; headsetReady.value = false; headsetRequested = false }
                if (profile == BluetoothProfile.A2DP) { a2dpProxy = null; a2dpRequested = false }
                refresh()
            }
        }
        if (!headsetRequested) headsetRequested = a.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
        if (!a2dpRequested) a2dpRequested = a.getProfileProxy(context, listener, BluetoothProfile.A2DP)
    }

    @SuppressLint("MissingPermission") // conferido em Permissions.bluetoothAllowed
    fun refresh() {
        val allowed = Permissions.bluetoothAllowed(context)
        if (!allowed || adapter == null) {
            _state.value = State(bluetoothOn = adapter?.isEnabled == true, permission = allowed)
            return
        }
        val hfp = headsetProxy?.connectedDevices?.firstOrNull()
        val a2dp = a2dpProxy?.connectedDevices?.firstOrNull()
        _state.value = State(
            bluetoothOn = adapter.isEnabled,
            permission = true,
            hfpDevice = hfp?.let { safeName(it) },
            a2dpDevice = a2dp?.let { safeName(it) },
            micOpen = hfp != null && headsetProxy?.isAudioConnected(hfp) == true,
        )
    }

    /**
     * Abre o microfone do capacete em modo "reconhecimento de voz" do HFP.
     * Quando o pedido veio do botão do intercomunicador (AT+BVRA), o Android espera
     * esta chamada em até 5 s; sem ela, manda erro para o capacete.
     */
    @SuppressLint("MissingPermission")
    suspend fun openMic(): Boolean {
        if (!Permissions.bluetoothAllowed(context)) return false
        // Abertura a frio pelo botão do capacete: o proxy HFP chega de forma assíncrona.
        connectProxies()
        withTimeoutOrNull(2_000) { headsetReady.first { it } }
        val proxy = headsetProxy ?: return false
        val dev = proxy.connectedDevices.firstOrNull() ?: return false
        var ok = runCatching { proxy.startVoiceRecognition(dev) }.getOrDefault(false)
        if (!ok) {
            // Reconhecimento de voz anterior preso (ex.: o pedido anterior não fechou o microfone):
            // fecha e tenta uma vez de novo.
            runCatching { proxy.stopVoiceRecognition(dev) }
            delay(400)
            ok = runCatching { proxy.startVoiceRecognition(dev) }.getOrDefault(false)
            EventLog.add(if (ok) "Microfone do capacete estava preso; fechei e abri de novo" else "Android recusou abrir o microfone do capacete (startVoiceRecognition)")
        }
        val opened = withTimeoutOrNull(4_000) { state.first { it.micOpen } } != null
        if (!opened) refresh()
        return opened || state.value.micOpen
    }

    @SuppressLint("MissingPermission")
    fun closeMic() {
        if (!Permissions.bluetoothAllowed(context)) return
        val proxy = headsetProxy ?: return
        proxy.connectedDevices.firstOrNull()?.let { runCatching { proxy.stopVoiceRecognition(it) } }
    }

    @SuppressLint("MissingPermission")
    private fun safeName(d: BluetoothDevice): String =
        runCatching { d.name }.getOrNull() ?: d.address

    private fun deviceName(intent: Intent): String =
        IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            ?.let { if (Permissions.bluetoothAllowed(context)) safeName(it) else "aparelho" } ?: "aparelho"

    private fun stateText(s: Int) = when (s) {
        BluetoothProfile.STATE_CONNECTED -> "conectado"
        BluetoothProfile.STATE_CONNECTING -> "conectando"
        BluetoothProfile.STATE_DISCONNECTED -> "desconectado"
        BluetoothProfile.STATE_DISCONNECTING -> "desconectando"
        else -> "estado $s"
    }
}
