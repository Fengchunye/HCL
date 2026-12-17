package top.haicube.hcl.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import kotlinx.coroutines.flow.first
import top.haicube.hcl.BuildConfig
import top.haicube.hcl.data.HclApi
import top.haicube.hcl.data.UPDATE_CHECK_LAUNCH
import top.haicube.hcl.data.hclDataStore
import top.haicube.hcl.data.mapSettings
import top.haicube.hcl.util.sha256Of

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
            if (settings.autoDownloadUpdates) {
                runCatching {
                    val api = HclApi()
                    val urls = listOfNotNull(
                        latest.githubApkUrl
                            ?.takeIf { it.isNotBlank() }
                            ?.let { api.resolveUrl(settings.serverUrl, it) },
                        api.resolveUrl(settings.serverUrl, latest.apkUrl),
                    ).distinct()
                    val directory = File(applicationContext.filesDir, "updates").also { it.mkdirs() }
                    val target = File(directory, "hcl-${latest.versionCode}.apk")
                    val expectedHash = latest.sha256
                    if (
                        target.isFile &&
                        (expectedHash == null || sha256Of(target).equals(expectedHash, true))
                    ) {
                        return@runCatching
                    }
                    target.delete()
                    for (url in urls) {
                        val downloaded = runCatching {
                            api.downloadApk(url, target) { _, _ -> }
                            expectedHash == null || sha256Of(target).equals(expectedHash, true)
                        }.getOrDefault(false)
                        if (downloaded) break
                        target.delete()
                    }
                }
            }
            UpdateNotification.showUpdate(applicationContext, latest)
        }
        return Result.success()
    }
}
