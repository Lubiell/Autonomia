package app.centralv6

import android.app.Application
import app.centralv6.bluetooth.HeadsetMonitor
import app.centralv6.calls.CallManager
import app.centralv6.core.Settings
import app.centralv6.media.MediaHub
import app.centralv6.speech.Speaker
import app.centralv6.update.UpdateJobService
import app.centralv6.update.Updater

/** Ponto único que cria e guarda os componentes do app (sem biblioteca de injeção). */
class CentralApp : Application() {
    lateinit var settings: Settings; private set
    lateinit var speaker: Speaker; private set
    lateinit var headset: HeadsetMonitor; private set
    lateinit var media: MediaHub; private set
    lateinit var calls: CallManager; private set
    lateinit var updater: Updater; private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        speaker = Speaker(this) { settings.current.roadMode }
        headset = HeadsetMonitor(this).also { it.start() }
        media = MediaHub(this).also { it.start() }
        calls = CallManager(this, settings)
        updater = Updater(this, settings)
        UpdateJobService.schedule(this)
    }
}

val android.content.Context.central: CentralApp get() = applicationContext as CentralApp
