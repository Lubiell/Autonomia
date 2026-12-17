package app.centralv6.update

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import app.centralv6.BuildConfig
import app.centralv6.R
import app.centralv6.core.Device
import app.centralv6.core.EventLog
import app.centralv6.core.Settings
import app.centralv6.service.RideService
import app.centralv6.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Atualização automática: consulta as versões publicadas pelo CI, baixa a mais nova,
 * confere que é deste app e assinada com a mesma chave, avisa por notificação e instala
 * quando o usuário toca. Nunca com o Modo viagem ligado.
 */
class Updater(private val context: Context, private val settings: Settings) {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Downloading(val versionCode: Int) : State
        data class Ready(val versionCode: Int) : State
        data class Failed(val message: String) : State
    }

    private val prefs = context.getSharedPreferences("central_v6_update", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "updates")
    private val lock = Mutex()
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    val currentCode: Int = BuildConfig.VERSION_CODE

    init {
        val pending = prefs.getInt(KEY_PENDING, 0)
        if (pending > currentCode && apkFile(pending).exists()) {
            _state.value = State.Ready(pending)
        } else {
            // Já atualizou (ou o arquivo sumiu): limpa o que sobrou.
            dir.listFiles()?.forEach { it.delete() }
            prefs.edit().remove(KEY_PENDING).apply()
        }
    }

    private fun apkFile(code: Int) = File(dir, "central-v6-$code.apk")

    /**
     * Teste no emulador: o teste grava files/update-source.txt com o endereço do computador do emulador
     * (http://10.0.2.2:porta). Vale só em emulador e só com esse endereço; no celular, sempre o GitHub.
     */
    private fun source(): Pair<String, String> {
        val override = File(context.filesDir, "update-source.txt").takeIf { it.exists() }?.readText()?.trim()?.trimEnd('/')
            ?.takeIf { Device.isEmulator && UpdatePolicy.isTestSource(it) }
        return if (override != null) "$override/releases.json" to "$override/${UpdatePolicy.TAG_PREFIX}"
        else UpdatePolicy.RELEASES_URL to UpdatePolicy.DOWNLOAD_PREFIX
    }

    /** Consulta e, se houver versão nova, baixa e avisa. [force] = pedido pela tela. */
    suspend fun checkAndDownload(force: Boolean): State = withContext(Dispatchers.IO) {
        lock.withLock {
            val now = System.currentTimeMillis()
            val riding = RideService.running.value
            if (!UpdatePolicy.shouldCheck(now, prefs.getLong(KEY_LAST, 0), riding, settings.current.autoUpdate, force)) {
                if (force && riding) {
                    EventLog.add("Atualização: desligue o Modo viagem para procurar")
                    _state.value = State.Failed("Desligue o Modo viagem para procurar atualização.")
                }
                return@withContext _state.value
            }
            (_state.value as? State.Ready)?.let { ready -> if (!force) return@withContext ready }
            _state.value = State.Checking
            var offline = false
            val result = runCatching { checkNow() }.getOrElse { e ->
                offline = true
                EventLog.add("Atualização: falha ao consultar (${e.javaClass.simpleName}: ${e.message})")
                State.Failed("Sem conexão com o GitHub. Tente de novo mais tarde.")
            }
            // Sem conexão: não conta como consulta feita, para tentar de novo na próxima abertura.
            if (!offline) prefs.edit().putLong(KEY_LAST, now).apply()
            _state.value = result
            result
        }
    }

    private fun checkNow(): State {
        val (releasesUrl, downloadPrefix) = source()
        val releases = parse(get(releasesUrl).use { it.inputStream.bufferedReader().readText() })
        val release = UpdatePolicy.newest(releases, currentCode, downloadPrefix)
        if (release == null) {
            EventLog.add("Atualização: nenhuma versão nova (instalada: $currentCode)")
            return State.UpToDate
        }
        val target = apkFile(release.versionCode)
        if (!target.exists()) {
            _state.value = State.Downloading(release.versionCode)
            dir.mkdirs()
            val tmp = File(dir, "baixando.tmp")
            tmp.delete()
            get(release.apkUrl).use { conn -> conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } } }
            verify(tmp, release.versionCode)?.let { problem ->
                tmp.delete()
                EventLog.add("Atualização: versão ${release.versionCode} recusada ($problem)")
                return State.Failed("A versão baixada não passou na conferência. Nada foi instalado.")
            }
            if (!tmp.renameTo(target)) error("não consegui salvar o arquivo baixado")
        }
        // Só agora, com a versão nova conferida, apaga as baixadas antes.
        dir.listFiles()?.filter { it != target }?.forEach { it.delete() }
        prefs.edit().putInt(KEY_PENDING, release.versionCode).apply()
        EventLog.add("Atualização: versão ${release.versionCode} baixada (instalada: $currentCode)")
        notifyReady(release.versionCode)
        return State.Ready(release.versionCode)
    }

    private fun get(url: String): Http {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 60_000
        conn.instanceFollowRedirects = true // github.com -> servidor de arquivos do GitHub (https -> https)
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "CentralV6/${BuildConfig.VERSION_NAME}")
        val code = conn.responseCode
        if (code !in 200..299) { conn.disconnect(); error("HTTP $code") }
        return Http(conn)
    }

    private class Http(val conn: HttpURLConnection) : AutoCloseable {
        val inputStream get() = conn.inputStream
        override fun close() = conn.disconnect()
    }

    private fun parse(json: String): List<UpdatePolicy.RawRelease> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val assets = o.optJSONArray("assets") ?: JSONArray()
            UpdatePolicy.RawRelease(
                tag = o.optString("tag_name"),
                draft = o.optBoolean("draft"),
                prerelease = o.optBoolean("prerelease"),
                assets = (0 until assets.length()).map { j ->
                    val a = assets.getJSONObject(j)
                    UpdatePolicy.Asset(a.optString("name"), a.optString("browser_download_url"))
                },
            )
        }
    }

    /** null = ok. Confere pacote, versão e assinatura antes de oferecer a instalação. */
    private fun verify(apk: File, expectedCode: Int): String? {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val info = pm.getPackageArchiveInfo(apk.path, flags) ?: return "arquivo não é um APK válido"
        if (info.packageName != context.packageName) return "pacote diferente: ${info.packageName}"
        val code = PackageInfoCompat.getLongVersionCode(info)
        if (code != expectedCode.toLong()) return "versão $code no arquivo, esperada $expectedCode"
        val mine = certs(pm.getPackageInfo(context.packageName, flags))
        val theirs = certs(info)
        // O Android também recusa atualização com outra assinatura; conferir antes evita pedir à toa.
        if (mine.isNotEmpty() && theirs.isNotEmpty() && mine != theirs) return "assinatura diferente da do app instalado"
        if (theirs.isEmpty()) EventLog.add("Atualização: este Android não informou a assinatura do arquivo; o sistema confere na instalação")
        return null
    }

    @Suppress("DEPRECATION")
    private fun certs(info: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.let { s ->
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else info.signatures
        val sha = MessageDigest.getInstance("SHA-256")
        return sigs.orEmpty().map { sig -> sha.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) } }.toSet()
    }

    private fun notifyReady(code: Int) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Atualizações", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(context, MainActivity::class.java).setAction(ACTION_INSTALL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val pi = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Atualização da Central V6 pronta")
            .setContentText("Versão $code baixada. Toque para instalar.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            EventLog.add("Atualização: sem permissão de notificação; instale pelo botão nas configurações do app")
            return
        }
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
    }

    /** Começa a instalação (precisa da tela aberta: o Android pede a confirmação). */
    fun install(activity: Activity) {
        val code = (_state.value as? State.Ready)?.versionCode ?: prefs.getInt(KEY_PENDING, 0)
        val apk = apkFile(code)
        if (code <= currentCode || !apk.exists()) {
            EventLog.add("Atualização: nada para instalar")
            return
        }
        if (RideService.running.value) {
            EventLog.add("Atualização: desligue o Modo viagem para instalar")
            return
        }
        val pm = activity.packageManager
        if (Build.VERSION.SDK_INT >= 26 && !pm.canRequestPackageInstalls()) {
            EventLog.add("Atualização: libere \"Instalar apps desconhecidos\" para a Central V6 e toque de novo em instalar")
            activity.startActivity(Intent(AndroidSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
            return
        }
        val installer = pm.packageInstaller
        var sessionId = -1
        runCatching {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(activity.packageName)
                // Android 12+: depois da 1ª atualização feita por aqui, as próximas podem dispensar o toque.
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            sessionId = id
            installer.openSession(id).use { session ->
                session.openWrite("central-v6.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val result = PendingIntent.getBroadcast(activity, id, Intent(activity, UpdateInstallReceiver::class.java), flags)
                session.commit(result.intentSender)
            }
            EventLog.add("Atualização: instalando a versão $code")
        }.onFailure {
            // Sessão aberta e não entregue ficaria presa no instalador a cada nova tentativa.
            if (sessionId >= 0) runCatching { installer.abandonSession(sessionId) }
            EventLog.add("Atualização: falha ao instalar (${it.message})")
        }
    }

    companion object {
        const val ACTION_INSTALL = "app.centralv6.INSTALL_UPDATE"
        private const val CHANNEL = "updates"
        private const val NOTIFICATION_ID = 7
        private const val KEY_LAST = "lastCheck"
        private const val KEY_PENDING = "pendingCode"
    }
}
