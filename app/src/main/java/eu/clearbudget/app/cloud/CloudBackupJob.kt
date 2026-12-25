package eu.clearbudget.app.cloud

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Backs up once there is a network, also when the app has long been closed. */
class CloudBackupJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        work = scope.launch {
            val result = CloudBackup.shared(this@CloudBackupJob).save()
            jobFinished(params, result == SaveResult.FAILED)
        }
        return true
    }

    /** True: Android tries again later. */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1
        private const val RETRY_MILLIS = 10 * 60_000L

        private fun scheduler(context: Context) = context.getSystemService(JobScheduler::class.java)

        fun schedule(context: Context, wanted: CloudSchedule) {
            val job = JobInfo.Builder(ID, ComponentName(context, CloudBackupJob::class.java))
                .setRequiredNetworkType(if (wanted.onlyWifi) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(wanted.waitMillis)
                .setBackoffCriteria(RETRY_MILLIS, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            scheduler(context).schedule(job)
        }

        fun cancel(context: Context) = scheduler(context).cancel(ID)
    }
}
