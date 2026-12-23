package com.prasoon.portpeek.widget

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.prasoon.portpeek.Dependencies
import com.prasoon.portpeek.data.AndroidPhone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs whenever wireless debugging is switched on or off, because that changes the port, and when
 * Developer options is, because that changes whether the widget says "Set up".
 *
 * A content trigger fires only once, and scheduling a job again under its own id stops the run in
 * progress. So two ids take turns: each run first schedules the other, and no change is missed.
 */
@SuppressLint("SpecifyJobSchedulerIdRange") // This app has no other jobs
class WatchJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val runs = mutableMapOf<Int, Job>() // By job id, as both can be running at once

    override fun onStartJob(params: JobParameters): Boolean {
        schedule(this, if (params.jobId == 1) 2 else 1)
        runs[params.jobId] = scope.launch {
            // Generous, because a phone that has just started up is slow
            Dependencies.portRepository(this@WatchJob).refresh(timeoutMs = 30_000)
            jobFinished(params, false)
        }
        return true
    }

    // The other id is already watching, so this run doesn't need to be retried
    override fun onStopJob(params: JobParameters): Boolean {
        runs.remove(params.jobId)?.cancel()
        return false
    }

    companion object {
        /**
         * Starts watching, unless it already is.
         *
         * Android keeps jobs when the app is updated, so one from an older version may point to a class
         * that has moved, or watch fewer settings. Those are replaced.
         */
        fun start(context: Context) {
            val watching = scheduler(context).allPendingJobs.any { job ->
                job.service == component(context) &&
                    job.triggerContentUris?.map { it.uri } == AndroidPhone.WATCHED_SETTINGS
            }
            if (!watching) {
                stop(context)
                schedule(context, 1)
            }
        }

        fun stop(context: Context) = scheduler(context).cancelAll()

        private fun schedule(context: Context, id: Int) {
            scheduler(context).schedule(
                JobInfo.Builder(id, component(context))
                    .apply {
                        AndroidPhone.WATCHED_SETTINGS.forEach {
                            addTriggerContentUri(JobInfo.TriggerContentUri(it, 0))
                        }
                    }
                    .setTriggerContentUpdateDelay(500)
                    .setTriggerContentMaxDelay(2_000)
                    .build()
            )
        }

        private fun component(context: Context) = ComponentName(context, WatchJob::class.java)

        private fun scheduler(context: Context) =
            context.getSystemService(JobScheduler::class.java)
    }
}
