package app.centralv6.core

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import app.centralv6.media.MediaAccessService

/** Lista das permissões, com o motivo em linguagem simples (mostrado na tela). */
object Permissions {
    data class Item(val permission: String, val why: String)

    val runtime: List<Item> = buildList {
        if (Build.VERSION.SDK_INT >= 31) add(Item(Manifest.permission.BLUETOOTH_CONNECT, "Ver se o intercomunicador está conectado e usar o microfone dele"))
        add(Item(Manifest.permission.RECORD_AUDIO, "Ouvir seus comandos de voz"))
        add(Item(Manifest.permission.READ_PHONE_STATE, "Saber quando o telefone toca"))
        add(Item(Manifest.permission.READ_CALL_LOG, "Saber o número de quem liga e rediscar"))
        if (Build.VERSION.SDK_INT >= 26) add(Item(Manifest.permission.ANSWER_PHONE_CALLS, "Atender e encerrar ligações por voz"))
        add(Item(Manifest.permission.CALL_PHONE, "Fazer ligações por voz"))
        add(Item(Manifest.permission.READ_CONTACTS, "Encontrar o contato pelo nome"))
        if (Build.VERSION.SDK_INT >= 33) add(Item(Manifest.permission.POST_NOTIFICATIONS, "Mostrar o aviso do Modo viagem"))
    }

    fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun missing(context: Context) = runtime.filterNot { granted(context, it.permission) }

    fun bluetoothAllowed(context: Context) =
        Build.VERSION.SDK_INT < 31 || granted(context, Manifest.permission.BLUETOOTH_CONNECT)

    /** Fora da otimização de bateria (Samsung: "Sem restrições"), para o Modo viagem não ser morto. */
    fun batteryUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

    /** Acesso a notificações: necessário para ler a música atual do Spotify/YouTube Music. */
    fun notificationAccess(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, MediaAccessService::class.java)
        return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
    }
}
