package top.haicube.hcl.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import top.haicube.hcl.BuildConfig
import top.haicube.hcl.data.HclApi
import top.haicube.hcl.data.hclDataStore
import top.haicube.hcl.data.mapSettings

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val settings = runCatching {
            mapSettings(applicationContext.hclDataStore.data.first())
        }.getOrNull() ?: return Result.success()
        if (!settings.updateNotifications || settings.serverUrl.isBlank()) {
            return Result.success()
        }
        val latest = runCatching {
            HclApi().getAndroidRelease(settings.serverUrl)
        }.getOrNull() ?: return Result.success()
        if (latest.versionCode > BuildConfig.VERSION_CODE) {
            UpdateNotification.showUpdate(applicationContext, latest)
        }
        return Result.success()
    }
}
