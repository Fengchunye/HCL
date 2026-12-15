package top.haicube.hcl.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import top.haicube.hcl.data.UPDATE_CHECK_LAUNCH
import top.haicube.hcl.data.UPDATE_CHECK_MONTHLY
import top.haicube.hcl.data.UPDATE_CHECK_WEEKLY

object UpdateScheduler {
    private const val WORK_NAME = "hcl_update_check"
    private const val PREFS = "hcl_update_scheduler"
    private const val KEY_INTERVAL = "applied_interval"

    /** Days between background checks for an interval id, or null when checks happen at app launch. */
    private fun periodDays(interval: String): Long? = when (interval) {
        UPDATE_CHECK_LAUNCH -> null
        UPDATE_CHECK_WEEKLY -> 7L
        UPDATE_CHECK_MONTHLY -> 30L
        else -> 1L
    }

    /** Applies the user's automatic update-check frequency: periodic work, or none for "每次打开". */
    fun apply(context: Context, interval: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val days = periodDays(interval)
        if (days == null) {
            cancel(context)
            prefs.edit().putString(KEY_INTERVAL, interval).apply()
            return
        }
        UpdateNotification.ensureChannel(context)
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(days, TimeUnit.DAYS)
            .build()
        // Changing the frequency (or upgrading from the old 6-hour job) must replace the
        // stored period; the same frequency on a later app launch keeps the existing schedule.
        val policy = if (prefs.getString(KEY_INTERVAL, null) == interval) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE
        }
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK_NAME,
            policy,
            request,
        )
        prefs.edit().putString(KEY_INTERVAL, interval).apply()
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
