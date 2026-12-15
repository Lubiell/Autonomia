package app.centralv6.update

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import app.centralv6.central
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Confere atualização em segundo plano a cada 12 h, só no Wi-Fi ou outra rede sem cobrança por dados. */
class UpdateJobService : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = CoroutineScope(Dispatchers.IO).launch {
            try {
                central.updater.checkAndDownload(force = false)
            } catch (e: CancellationException) {
                throw e // onStopJob: o Android já encerrou o job
            } catch (_: Exception) {
                // falha já registrada no Diagnóstico pelo Updater
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 4201
        private const val EVERY_MS = 12 * 60 * 60 * 1000L

        fun schedule(context: Context) {
            val js = context.getSystemService(JobScheduler::class.java) ?: return
            if (js.allPendingJobs.any { it.id == JOB_ID }) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, UpdateJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPeriodic(EVERY_MS)
                .setPersisted(true) // continua depois de reiniciar o celular
                .build()
            runCatching { js.schedule(job) }
        }
    }
}
