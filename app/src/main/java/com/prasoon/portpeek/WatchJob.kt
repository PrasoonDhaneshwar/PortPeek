package com.prasoon.portpeek

import android.annotation.SuppressLint
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import kotlin.concurrent.thread

/**
 * Runs whenever wireless debugging is switched on or off, because that changes the port, and when
 * Developer options is, because that changes whether the widget says "Set up".
 *
 * A content trigger fires only once, and scheduling a job again under its own id stops the run in
 * progress. So two ids take turns: each run first schedules the other, and no change is missed.
 */
@SuppressLint("SpecifyJobSchedulerIdRange") // This app has no other jobs
class WatchJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        schedule(this, if (params.jobId == 1) 2 else 1)
        thread {
            try {
                // Generous, because a phone that has just started up is slow
                PortState.refresh(applicationContext, timeoutMs = 30_000)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    // The other id is already watching, so this run doesn't need to be retried
    override fun onStopJob(params: JobParameters) = false

    companion object {
        /** Starts watching, unless it already is. */
        fun start(context: Context) {
            if (scheduler(context).allPendingJobs.isEmpty()) schedule(context, 1)
        }

        fun stop(context: Context) = scheduler(context).cancelAll()

        private fun schedule(context: Context, id: Int) {
            scheduler(context).schedule(
                JobInfo.Builder(id, ComponentName(context, WatchJob::class.java))
                    .addTriggerContentUri(JobInfo.TriggerContentUri(AdbWifi.settingUri, 0))
                    .addTriggerContentUri(JobInfo.TriggerContentUri(Setup.developerOptionsUri, 0))
                    .setTriggerContentUpdateDelay(500)
                    .setTriggerContentMaxDelay(2_000)
                    .build()
            )
        }

        private fun scheduler(context: Context) =
            context.getSystemService(JobScheduler::class.java)
    }
}
