package app.centralv6.calls

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import app.centralv6.core.EventLog
import app.centralv6.core.Permissions
import app.centralv6.core.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Chamadas pelo Telecom do Android. O app não substitui o discador:
 * atende/encerra pelas APIs públicas e liga abrindo o discador padrão já discando.
 */
class CallManager(private val context: Context, private val settings: Settings) {
    enum class Phase { IDLE, RINGING, IN_CALL }
    data class Status(val phase: Phase = Phase.IDLE, val number: String? = null, val name: String? = null)

    private val telecom = context.getSystemService(TelecomManager::class.java)
    private val _status = MutableStateFlow(Status())
    val status: StateFlow<Status> = _status

    /** Android 8.0+ deixa um app comum atender; antes, só o botão do capacete (HFP). */
    val canAnswer get() = Build.VERSION.SDK_INT >= 26
    /** Android 9.0+ deixa um app comum encerrar/recusar; antes, só o botão do capacete. */
    val canEndCall get() = Build.VERSION.SDK_INT >= 28

    /** Recusada por comando nosso: não anunciar como "chamada perdida". */
    /** Quando o usuário recusou pelo app (0 = nunca). Expira: ver [CallEndPolicy.rejectedRecently]. */
    @Volatile var rejectedAtMs = 0L

    fun setStatus(s: Status) { _status.value = s }

    /** Fase real do telefone, mesmo com o Modo viagem desligado (o CallWatcher só roda nele). */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // callState: obsoleto no Android 12, segue funcionando com READ_PHONE_STATE.
    fun phase(): Phase {
        if (!Permissions.granted(context, Manifest.permission.READ_PHONE_STATE)) return _status.value.phase
        val tm = context.getSystemService(TelephonyManager::class.java) ?: return _status.value.phase
        return when (runCatching { tm.callState }.getOrDefault(TelephonyManager.CALL_STATE_IDLE)) {
            TelephonyManager.CALL_STATE_RINGING -> Phase.RINGING
            TelephonyManager.CALL_STATE_OFFHOOK -> Phase.IN_CALL
            else -> Phase.IDLE
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // obsoleto desde o Android 10, mas sem substituto para apps que não são o discador.
    fun answer(): Boolean {
        if (!canAnswer || !Permissions.granted(context, Manifest.permission.ANSWER_PHONE_CALLS)) return false
        return runCatching { telecom.acceptRingingCall(); true }.getOrDefault(false)
    }

    /** Recusa (tocando) ou encerra (em andamento). Android 9+. */
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION") // endCall está marcado como obsoleto, mas segue sendo a única API pública para apps comuns.
    fun endCall(): Boolean {
        if (!canEndCall || !Permissions.granted(context, Manifest.permission.ANSWER_PHONE_CALLS)) return false
        // Marca antes (o fim da ligação pode chegar logo) e desfaz se a recusa não funcionou.
        val ringing = phase() == Phase.RINGING
        val before = rejectedAtMs
        if (ringing) rejectedAtMs = android.os.SystemClock.elapsedRealtime()
        val ok = runCatching { telecom.endCall() }.getOrDefault(false)
        if (ringing && !ok) rejectedAtMs = before
        return ok
    }

    /**
     * Liga já discando. De uma tela aberta, pelo discador; sem tela (assistente pelo botão no Modo viagem,
     * Android 10+ bloqueia abrir tela a partir do fundo), pelo Telecom, que abre a tela da chamada sozinho.
     */
    @SuppressLint("MissingPermission") // conferida logo abaixo
    fun call(activity: Context, number: String): Boolean {
        if (!Permissions.granted(context, Manifest.permission.CALL_PHONE)) return false
        if (activity !is Activity && Build.VERSION.SDK_INT >= 29) {
            return runCatching { telecom.placeCall(Uri.fromParts("tel", number, null), Bundle()) }
                .onFailure { EventLog.add("Falha ao ligar sem tela: ${it.message}") }.isSuccess
        }
        val i = Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { activity.startActivity(i) }
            .onFailure { EventLog.add("Falha ao ligar: ${it.message}") }.isSuccess
    }

    fun lastDialedNumber(): String? {
        if (!Permissions.granted(context, Manifest.permission.READ_CALL_LOG)) return null
        return runCatching { CallLog.Calls.getLastOutgoingCall(context) }.getOrNull()?.ifBlank { null }
    }

    /** Agenda inteira (nome + número). Lida a cada comando: agenda pequena, custo baixo. */
    fun loadContacts(): List<Contact> {
        if (!Permissions.granted(context, Manifest.permission.READ_CONTACTS)) return emptyList()
        val out = mutableListOf<Contact>()
        val proj = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        runCatching {
            context.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, proj, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val num = c.getString(1) ?: continue
                    out += Contact(name, num)
                }
            }
        }.onFailure { EventLog.add("Erro ao ler contatos: ${it.message}") }
        return out
    }

    fun match(spoken: String): MatchResult = ContactMatcher.match(spoken, settings.current.favorites, loadContacts())

    /** Nome do contato para um número (anúncio de quem liga). */
    fun nameFor(number: String?): String? {
        if (number.isNullOrBlank() || !Permissions.granted(context, Manifest.permission.READ_CONTACTS)) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }
}
