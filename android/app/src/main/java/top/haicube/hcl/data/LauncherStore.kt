package top.haicube.hcl.data

import android.content.Context
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class LauncherStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAccount(): OfflineAccount? {
        val name = prefs.getString(KEY_ACCOUNT_NAME, "").orEmpty()
        if (name.isBlank()) return null
        val uuid = prefs.getString(KEY_ACCOUNT_UUID, "")
            ?.takeIf { it.isNotBlank() }
            ?: offlineUuid(name)
        return OfflineAccount(name = name, uuid = uuid)
    }

    fun saveOfflineAccount(name: String): OfflineAccount {
        val normalized = normalizeOfflineName(name)
        val account = OfflineAccount(name = normalized, uuid = offlineUuid(normalized))
        prefs.edit()
            .putString(KEY_ACCOUNT_NAME, account.name)
            .putString(KEY_ACCOUNT_UUID, account.uuid)
            .apply()
        return account
    }

    fun loadInstances(): List<GameInstance> {
        val raw = prefs.getString(KEY_INSTANCES, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val result = ArrayList<GameInstance>(array.length())
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val name = item.optString("name")
                val version = item.optString("minecraftVersion")
                if (id.isBlank() || name.isBlank() || version.isBlank()) continue
                result.add(
                    GameInstance(
                        id = id,
                        name = name,
                        minecraftVersion = version,
                        versionType = item.optString("versionType", "release").ifBlank { "release" },
                        loader = item.optString("loader", "Vanilla").ifBlank { "Vanilla" },
                        loaderVersion = item.optString("loaderVersion", ""),
                        createdAt = item.optLong("createdAt", System.currentTimeMillis()),
                        gameInstalled = item.optBoolean("gameInstalled", false),
                    ),
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    fun saveInstances(instances: List<GameInstance>) {
        val array = JSONArray()
        instances.forEach { instance ->
            array.put(
                JSONObject()
                    .put("id", instance.id)
                    .put("name", instance.name)
                    .put("minecraftVersion", instance.minecraftVersion)
                    .put("versionType", instance.versionType)
                    .put("loader", instance.loader)
                    .put("loaderVersion", instance.loaderVersion)
                    .put("createdAt", instance.createdAt)
                    .put("gameInstalled", instance.gameInstalled),
            )
        }
        prefs.edit().putString(KEY_INSTANCES, array.toString()).apply()
    }

    fun loadSelectedInstanceId(): String? {
        return prefs.getString(KEY_SELECTED_INSTANCE, null)?.takeIf { it.isNotBlank() }
    }

    fun saveSelectedInstanceId(id: String?) {
        prefs.edit().apply {
            if (id == null) remove(KEY_SELECTED_INSTANCE) else putString(KEY_SELECTED_INSTANCE, id)
        }.apply()
    }

    companion object {
        private const val PREFS_NAME = "hcl_launcher"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_UUID = "account_uuid"
        private const val KEY_INSTANCES = "instances"
        private const val KEY_SELECTED_INSTANCE = "selected_instance"

        private val ILLEGAL_NAME_CHARS = Regex("[\\u0000-\\u001f\\u007f<>/\\\\:]")

        fun normalizeOfflineName(raw: String): String {
            return raw.replace(ILLEGAL_NAME_CHARS, "").trim().take(16)
        }

        fun isValidOfflineName(raw: String): Boolean {
            val normalized = normalizeOfflineName(raw)
            return normalized.isNotEmpty() && normalized.length <= 16
        }

        fun offlineUuid(name: String): String {
            return UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8)).toString()
        }
    }
}
