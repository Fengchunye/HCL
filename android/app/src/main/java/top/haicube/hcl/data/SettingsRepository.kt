package top.haicube.hcl.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import net.millida.launcher.core.servers.ServerPing
import top.haicube.hcl.BuildConfig

internal val Context.hclDataStore: DataStore<Preferences> by preferencesDataStore(name = "hcl_settings")

data class AppSettings(
    val loaded: Boolean = false,
    val serverUrl: String = "",
    val theme: String = "system",
    val accent: String = "sea",
    val updateCheckInterval: String = HCL_UPDATE_CHECK_DEFAULT,
    val downloadSource: String = DOWNLOAD_SOURCE_OFFICIAL,
    val bootstrapCompleted: Boolean = false,
    val statusTwoColumns: Boolean = false,
    val pureBlack: Boolean = false,
    val animationsEnabled: Boolean = true,
    val versionIsolationDefault: Boolean = true,
    val autoDownloadUpdates: Boolean = false,
    val lastLaunchedVersionCode: Int = 0,
    val customServers: List<CustomServer> = emptyList(),
)

data class CustomServer(
    val id: String,
    val address: String,
    val name: String = "",
    val note: String = "",
) {
    val displayName: String get() = name.ifBlank { address }
}

val HCL_ACCENT_IDS = listOf("sea", "grass", "diamond", "amethyst", "lava", "sakura")
val HCL_THEME_IDS = listOf("light", "dark", "system")
const val UPDATE_CHECK_LAUNCH = "launch"
const val UPDATE_CHECK_DAILY = "daily"
const val UPDATE_CHECK_WEEKLY = "weekly"
const val UPDATE_CHECK_MONTHLY = "monthly"
const val HCL_UPDATE_CHECK_DEFAULT = UPDATE_CHECK_DAILY
val HCL_UPDATE_CHECK_INTERVALS = listOf(
    UPDATE_CHECK_LAUNCH,
    UPDATE_CHECK_DAILY,
    UPDATE_CHECK_WEEKLY,
    UPDATE_CHECK_MONTHLY,
)
const val DOWNLOAD_SOURCE_OFFICIAL = "official"
const val DOWNLOAD_SOURCE_BMCLAPI = "bmclapi"
val HCL_DOWNLOAD_SOURCE_IDS = listOf(DOWNLOAD_SOURCE_OFFICIAL, DOWNLOAD_SOURCE_BMCLAPI)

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
        val updateCheckInterval = stringPreferencesKey("update_check_interval")
        val downloadSource = stringPreferencesKey("download_source")
        val bootstrapCompleted = booleanPreferencesKey("bootstrap_completed")
        val statusTwoColumns = booleanPreferencesKey("status_two_columns")
        val pureBlack = booleanPreferencesKey("pure_black")
        val animationsEnabled = booleanPreferencesKey("animations_enabled")
        val versionIsolationDefault = booleanPreferencesKey("version_isolation_default")
        val autoDownloadUpdates = booleanPreferencesKey("auto_download_updates")
        val lastLaunchedVersionCode = intPreferencesKey("last_launched_version_code")
        val customServers = stringPreferencesKey("custom_servers")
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

    suspend fun setUpdateCheckInterval(value: String) {
        if (value !in HCL_UPDATE_CHECK_INTERVALS) return
        context.hclDataStore.edit { it[Keys.updateCheckInterval] = value }
    }

    suspend fun setDownloadSource(value: String) {
        if (value !in HCL_DOWNLOAD_SOURCE_IDS) return
        context.hclDataStore.edit { it[Keys.downloadSource] = value }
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

    suspend fun setAnimationsEnabled(value: Boolean) {
        context.hclDataStore.edit { it[Keys.animationsEnabled] = value }
    }

    suspend fun setVersionIsolationDefault(value: Boolean) {
        context.hclDataStore.edit { it[Keys.versionIsolationDefault] = value }
    }

    suspend fun setAutoDownloadUpdates(value: Boolean) {
        context.hclDataStore.edit { it[Keys.autoDownloadUpdates] = value }
    }

    suspend fun setLastLaunchedVersionCode(value: Int) {
        context.hclDataStore.edit { it[Keys.lastLaunchedVersionCode] = value }
    }

    suspend fun setCustomServers(servers: List<CustomServer>) {
        val array = JSONArray()
        servers.forEach { server ->
            array.put(
                JSONObject()
                    .put("id", server.id)
                    .put("address", server.address)
                    .put("name", server.name)
                    .put("note", server.note),
            )
        }
        context.hclDataStore.edit { it[Keys.customServers] = array.toString() }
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
        // The old "background update check" switch (update_notifications) is retired:
        // automatic checks are always on, so installs with either old value start at the
        // default interval until the user picks one.
        updateCheckInterval = prefs[keys.updateCheckInterval]?.takeIf { it in HCL_UPDATE_CHECK_INTERVALS }
            ?: HCL_UPDATE_CHECK_DEFAULT,
        downloadSource = prefs[keys.downloadSource]?.takeIf { it in HCL_DOWNLOAD_SOURCE_IDS }
            ?: DOWNLOAD_SOURCE_OFFICIAL,
        bootstrapCompleted = prefs[keys.bootstrapCompleted] ?: false,
        statusTwoColumns = prefs[keys.statusTwoColumns] ?: false,
        pureBlack = prefs[keys.pureBlack] ?: false,
        animationsEnabled = prefs[keys.animationsEnabled] ?: true,
        versionIsolationDefault = prefs[keys.versionIsolationDefault] ?: true,
        autoDownloadUpdates = prefs[keys.autoDownloadUpdates] ?: false,
        lastLaunchedVersionCode = prefs[keys.lastLaunchedVersionCode] ?: 0,
        customServers = parseCustomServers(prefs[keys.customServers]),
    )
}

internal fun parseCustomServers(raw: String?): List<CustomServer> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        val result = ArrayList<CustomServer>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.optString("id")
            val address = item.optString("address")
            if (id.isBlank() || address.isBlank()) continue
            result.add(
                CustomServer(
                    id = id,
                    address = address,
                    name = item.optString("name"),
                    note = item.optString("note"),
                ),
            )
        }
        result
    }.getOrDefault(emptyList())
}

fun validateCustomServerAddress(
    raw: String,
    existing: List<CustomServer>,
): String? {
    if (raw.isBlank()) return "请输入服务器地址"
    if (raw.any { it.isWhitespace() } || "://" in raw) {
        return "请输入 host 或 host:port 形式的地址"
    }
    val host = runCatching { ServerPing.splitHostPort(raw).first }.getOrNull().orEmpty()
    if (host.isBlank()) return "服务器地址无效"
    if (!raw.startsWith("[")) {
        val colon = raw.lastIndexOf(':')
        if (colon > 0 && raw.indexOf(':') == colon) {
            val portText = raw.substring(colon + 1)
            if (portText.isNotEmpty()) {
                val port = portText.toIntOrNull()
                if (port == null || port !in 1..65535) return "端口应在 1–65535 之间"
            }
        }
    }
    if (existing.any { it.address.equals(raw, ignoreCase = true) }) {
        return "这个服务器地址已经添加过了"
    }
    return null
}
