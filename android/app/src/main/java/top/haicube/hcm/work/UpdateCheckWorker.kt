package top.haicube.hcm.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import top.haicube.hcm.BuildConfig
import top.haicube.hcm.data.HcmApi
import top.haicube.hcm.data.hcmDataStore
import top.haicube.hcm.data.mapSettings

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = runCatching {
            mapSettings(applicationContext.hcmDataStore.data.first())
        }.getOrNull() ?: return Result.success()
        if (!settings.updateNotifications || settings.serverUrl.isBlank()) {
            return Result.success()
        }
        val latest = runCatching {
            HcmApi().getAndroidRelease(settings.serverUrl)
        }.getOrNull() ?: return Result.success()
        if (latest.versionCode > BuildConfig.VERSION_CODE) {
            UpdateNotification.showUpdate(applicationContext, latest)
        }
        return Result.success()
    }
}
