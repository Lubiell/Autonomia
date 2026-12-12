package app.centralv6.media

import android.service.notification.NotificationListenerService
import app.centralv6.central

/**
 * Existe só para o Android liberar a leitura das sessões de mídia (qual música toca em
 * qual app). Nesta versão não lê o conteúdo das notificações.
 */
class MediaAccessService : NotificationListenerService() {
    override fun onListenerConnected() {
        central.media.start()
    }
}
