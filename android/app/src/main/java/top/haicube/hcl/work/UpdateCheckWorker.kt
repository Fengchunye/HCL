package top.haicube.hcl.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import top.haicube.hcl.BuildConfig
import top.haicube.hcl.data.HclApi
import top.haicube.hcl.data.UPDATE_CHECK_LAUNCH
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
        // "每次打开" checks from the app itself (HclViewModel), so a leftover periodic job does nothing.
        if (settings.updateCheckInterval == UPDATE_CHECK_LAUNCH || settings.serverUrl.isBlank()) {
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
