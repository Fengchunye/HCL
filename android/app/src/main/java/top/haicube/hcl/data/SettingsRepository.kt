package top.haicube.hcl.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import top.haicube.hcl.BuildConfig

internal val Context.hclDataStore: DataStore<Preferences> by preferencesDataStore(name = "hcl_settings")

data class AppSettings(
    val loaded: Boolean = false,
    val serverUrl: String = "",
    val theme: String = "system",
    val accent: String = "sea",
    val updateNotifications: Boolean = false,
    val bootstrapCompleted: Boolean = false,
    val statusTwoColumns: Boolean = false,
    val pureBlack: Boolean = false,
)

val HCL_ACCENT_IDS = listOf("sea", "grass", "diamond", "amethyst", "lava", "sakura")
val HCL_THEME_IDS = listOf("light", "dark", "system")

fun normalizeServerUrl(raw: String): String {
    var value = raw.trim()
    if (value.isEmpty()) return ""
    if (!value.startsWith("http://", ignoreCase = true)
        && !value.startsWith("https://", ignoreCase = true)
    ) {
        value = "http://$value"
    }
    return value.trimEnd('/')
}

fun isValidServerUrl(raw: String): Boolean {
    val value = normalizeServerUrl(raw)
    if (value.isEmpty()) return false
    return runCatching {
        val uri = URI(value)
        (uri.scheme.equals("http", true) || uri.scheme.equals("https", true))
            && !uri.host.isNullOrBlank()
    }.getOrDefault(false)
}

class SettingsRepository(private val context: Context) {
    internal object Keys {
        val serverUrl = stringPreferencesKey("server_url")
        val theme = stringPreferencesKey("theme")
        val accent = stringPreferencesKey("accent")
        val updateNotifications = booleanPreferencesKey("update_notifications")
        val bootstrapCompleted = booleanPreferencesKey("bootstrap_completed")
        val statusTwoColumns = booleanPreferencesKey("status_two_columns")
        val pureBlack = booleanPreferencesKey("pure_black")
    }

    val settings: Flow<AppSettings> = context.hclDataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(::mapSettings)

    suspend fun setServerUrl(value: String) {
        context.hclDataStore.edit { it[Keys.serverUrl] = normalizeServerUrl(value) }
    }

    suspend fun setTheme(value: String) {
        if (value !in HCL_THEME_IDS) return
        context.hclDataStore.edit { it[Keys.theme] = value }
    }

    suspend fun setAccent(value: String) {
        if (value !in HCL_ACCENT_IDS) return
        context.hclDataStore.edit { it[Keys.accent] = value }
    }

    suspend fun setUpdateNotifications(value: Boolean) {
        context.hclDataStore.edit { it[Keys.updateNotifications] = value }
    }

    suspend fun setBootstrapCompleted(value: Boolean) {
        context.hclDataStore.edit { it[Keys.bootstrapCompleted] = value }
    }

    suspend fun setStatusTwoColumns(value: Boolean) {
        context.hclDataStore.edit { it[Keys.statusTwoColumns] = value }
    }

    suspend fun setPureBlack(value: Boolean) {
        context.hclDataStore.edit { it[Keys.pureBlack] = value }
    }
}

internal fun mapSettings(prefs: Preferences): AppSettings {
    val keys = SettingsRepository.Keys
    return AppSettings(
        loaded = true,
        serverUrl = normalizeServerUrl(
            prefs[keys.serverUrl]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_SERVER_URL,
        ),
        theme = prefs[keys.theme].takeIf { it in HCL_THEME_IDS } ?: "system",
        accent = prefs[keys.accent].takeIf { it in HCL_ACCENT_IDS } ?: "sea",
        updateNotifications = prefs[keys.updateNotifications] ?: false,
        bootstrapCompleted = prefs[keys.bootstrapCompleted] ?: false,
        statusTwoColumns = prefs[keys.statusTwoColumns] ?: false,
        pureBlack = prefs[keys.pureBlack] ?: false,
    )
}
