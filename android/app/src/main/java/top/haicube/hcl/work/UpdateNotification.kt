package top.haicube.hcl.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import top.haicube.hcl.MainActivity
import top.haicube.hcl.R
import top.haicube.hcl.data.AndroidRelease

object UpdateNotification {
    const val CHANNEL_ID = "hcl_updates"
    private const val NOTIFICATION_ID = 1001
    private const val PREFS = "hcl_update_notifications"
    private const val KEY_VERSION_CODE = "last_version_code"
    private const val KEY_NOTIFIED_AT = "last_notified_at"
    private const val REPEAT_WINDOW_MS = 12L * 60 * 60 * 1000

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "版本更新",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "HCL 新版本提醒"
        }
        manager.createNotificationChannel(channel)
    }

    fun showUpdate(context: Context, release: AndroidRelease) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        // Background checks can run close together (first run after an interval change, a
        // manual re-check): do not alert again for the same release within the repeat window.
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (prefs.getInt(KEY_VERSION_CODE, 0) == release.versionCode
            && now - prefs.getLong(KEY_NOTIFIED_AT, 0L) < REPEAT_WINDOW_MS
        ) {
            return
        }
        ensureChannel(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra("open_update", true)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            release.versionCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notes = release.notes.joinToString("\n")
        val summary = release.notes.firstOrNull() ?: release.title
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("HCL 新版本 v${release.versionName}")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notes.ifBlank { summary }))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs.edit()
            .putInt(KEY_VERSION_CODE, release.versionCode)
            .putLong(KEY_NOTIFIED_AT, now)
            .apply()
    }
}
