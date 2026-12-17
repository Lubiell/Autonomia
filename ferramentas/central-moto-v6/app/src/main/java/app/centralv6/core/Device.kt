package app.centralv6.core

import android.app.KeyguardManager
import android.content.Context
import android.os.Build

/** Dados do aparelho que mudam o que o app pode expor. */
object Device {
    /**
     * Emulador do Android (o do Android Studio e o do CI): hardware virtual "ranchu" (ou "goldfish",
     * nos antigos). Celular de verdade nunca tem esses nomes. Só aqui o app escreve no log do sistema
     * e aceita o servidor de teste de atualização: o APK testado no CI é o mesmo que vai para o celular.
     */
    val isEmulator: Boolean = Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish"
}

/** Tela bloqueada (com ou sem senha). */
fun Context.isLocked(): Boolean = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
