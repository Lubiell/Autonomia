package app.centralv6.update

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.core.content.IntentCompat
import app.centralv6.core.EventLog

/** Resultado da instalação: mostra a confirmação do Android ou registra o resultado. */
class UpdateInstallReceiver : BroadcastReceiver() {
    // O Intent vem do instalador do sistema, por um PendingIntent só deste app (receiver não exportado).
    @SuppressLint("UnsafeIntentLaunch")
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, Int.MIN_VALUE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                EventLog.add("Atualização: confirme a instalação na tela")
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> EventLog.add("Atualização instalada")
            else -> EventLog.add("Atualização não instalada: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)} ($status)")
        }
    }
}
