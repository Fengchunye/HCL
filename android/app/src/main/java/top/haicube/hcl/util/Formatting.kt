package top.haicube.hcl.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max

private val PLAYER_COLORS = listOf(
    Color(0xFF55FF55),
    Color(0xFFFFFF55),
    Color(0xFFFFAA00),
    Color(0xFFFF55FF),
    Color(0xFFFF7B7B),
    Color(0xFF7FE3FF),
    Color(0xFFB8FF8A),
    Color(0xFFF7B4FF),
)

private val WEEKDAYS = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")

private val clockFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
private val fullFormat = SimpleDateFormat("M/d HH:mm", Locale.getDefault())

fun playerColor(name: String): Color {
    var hash = 0L
    for (character in name) {
        hash = (hash * 31 + character.code) and 0xFFFFFFFFL
    }
    return PLAYER_COLORS[(hash % PLAYER_COLORS.size).toInt()]
}

fun formatClock(timestamp: Long): String {
    if (timestamp <= 0) return ""
    return clockFormat.format(Date(timestamp))
}

fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    if (timestamp <= 0) return ""
    val diff = max(0L, now - timestamp)
    if (diff < 8_000) return "刚刚"
    if (diff < 60_000) return "${diff / 1000} 秒前"
    if (diff < 3_600_000) return "${diff / 60_000} 分钟前"
    if (diff < 86_400_000) return "${diff / 3_600_000} 小时前"
    val date = Date(timestamp)
    val nowDate = Date(now)
    val calendar = Calendar.getInstance().apply { time = date }
    val nowCalendar = Calendar.getInstance().apply { time = nowDate }
    val sameYear = calendar.get(Calendar.YEAR) == nowCalendar.get(Calendar.YEAR)
    val month = calendar.get(Calendar.MONTH) + 1
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    val hour = String.format(Locale.getDefault(), "%02d", calendar.get(Calendar.HOUR_OF_DAY))
    val minute = String.format(Locale.getDefault(), "%02d", calendar.get(Calendar.MINUTE))
    if (!sameYear) return "${calendar.get(Calendar.YEAR)}/$month/$day $hour:$minute"
    if (diff / 86_400_000 < 7) {
        val weekday = WEEKDAYS.getOrElse(calendar.get(Calendar.DAY_OF_WEEK) - 1) { "" }
        return "$weekday $hour:$minute"
    }
    return "$month/$day $hour:$minute"
}

fun formatFullDateTime(timestamp: Long): String {
    if (timestamp <= 0) return ""
    return fullFormat.format(Date(timestamp))
}

fun decodeServerIcon(icon: String?): ImageBitmap? {
    if (icon.isNullOrBlank() || !icon.startsWith("data:image/png;base64,")) return null
    return runCatching {
        val bytes = Base64.decode(icon.substringAfter(","), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }.getOrNull()
}

fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    return runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText(label, text))
        true
    }.getOrDefault(false)
}

fun openUrl(context: Context, url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    if (!url.startsWith("http://") && !url.startsWith("https://")) return false
    return try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: Exception) {
        false
    }
}
