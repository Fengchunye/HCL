package top.haicube.hcl.data

import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

object HclJson {
    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")

    private fun JSONObject.strOrNull(key: String): String? {
        if (!has(key) || isNull(key)) return null
        return optString(key, "").takeIf { it.isNotEmpty() }
    }

    private fun JSONObject.intOrNull(key: String): Int? {
        if (!has(key) || isNull(key)) return null
        return optInt(key)
    }

    private fun JSONObject.longOrNull(key: String): Long? {
        if (!has(key) || isNull(key)) return null
        return optLong(key)
    }

    private fun stringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            if (!array.isNull(index)) {
                array.optString(index, "").takeIf { it.isNotEmpty() }?.let(result::add)
            }
        }
        return result
    }

    fun parseAndroidRelease(root: JSONObject): AndroidRelease? {
        val versionCode = root.intOrNull("versionCode") ?: return null
        val apkUrl = root.str("apkUrl")
        if (versionCode <= 0 || apkUrl.isEmpty()) return null
        return AndroidRelease(
            versionCode = versionCode,
            versionName = root.str("versionName").ifBlank { "1.0.$versionCode" },
            apkUrl = apkUrl,
            sha256 = root.strOrNull("sha256"),
            size = root.longOrNull("size"),
            title = root.str("title").ifBlank { "HCL" },
            notes = stringList(root.optJSONArray("notes")),
            publishedAt = root.strOrNull("publishedAt")?.let { value ->
                runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            },
            minVersionCode = root.intOrNull("minVersionCode"),
            githubApkUrl = root.strOrNull("githubApkUrl")?.takeIf { it.isNotBlank() },
        )
    }

    fun parseMinecraftVersions(root: JSONObject): List<MinecraftVersion> {
        val latest = root.optJSONObject("latest")?.str("release").orEmpty()
        val array = root.optJSONArray("versions") ?: return emptyList()
        val result = ArrayList<MinecraftVersion>(array.length())
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val id = item.str("id")
            if (id.isEmpty()) continue
            result.add(
                MinecraftVersion(
                    id = id,
                    type = item.str("type").ifBlank { "release" },
                    releaseTime = item.str("releaseTime"),
                    url = item.str("url"),
                    latest = id == latest,
                ),
            )
        }
        return result
    }

    fun parseStatus(root: JSONObject): StatusSnapshot {
        val serverArray = root.optJSONArray("servers") ?: JSONArray()
        val servers = ArrayList<ServerInfo>(serverArray.length())
        for (index in 0 until serverArray.length()) {
            val item = serverArray.optJSONObject(index) ?: continue
            val id = item.str("id")
            val name = item.str("name")
            if (id.isEmpty() && name.isEmpty()) continue

            val addresses = ArrayList<ServerAddress>()
            val addressArray = item.optJSONArray("addresses")
            if (addressArray != null) {
                for (addressIndex in 0 until addressArray.length()) {
                    val address = addressArray.optJSONObject(addressIndex) ?: continue
                    val value = address.str("address")
                    if (value.isEmpty()) continue
                    addresses.add(
                        ServerAddress(
                            label = address.str("label"),
                            address = value,
                            primary = address.optBoolean("primary", false),
                            probe = address.optBoolean("probe", true),
                        ),
                    )
                }
            }

            val playersObject = item.optJSONObject("players")
            val players = ServerPlayers(
                online = playersObject?.optInt("online", 0) ?: 0,
                max = playersObject?.optInt("max", 0) ?: 0,
                list = parsePlayerList(playersObject?.optJSONArray("list")),
            )
            val versionObject = item.optJSONObject("version")
            val version = ServerVersion(
                name = versionObject?.str("name") ?: "",
                protocol = if (versionObject != null && versionObject.has("protocol") && !versionObject.isNull("protocol")) {
                    versionObject.optInt("protocol")
                } else {
                    null
                },
            )
            servers.add(
                ServerInfo(
                    id = id.ifEmpty { name },
                    name = name.ifEmpty { id },
                    type = item.str("type"),
                    description = item.str("description"),
                    versionHint = item.str("versionHint"),
                    tags = stringList(item.optJSONArray("tags")),
                    addresses = addresses,
                    mapUrl = item.strOrNull("mapUrl"),
                    online = item.optBoolean("online", false),
                    players = players,
                    version = version,
                    motd = item.str("motd"),
                    icon = item.strOrNull("icon"),
                    latencyMs = item.intOrNull("latencyMs"),
                    provider = item.strOrNull("provider"),
                    probedAddress = item.strOrNull("probedAddress"),
                    error = item.strOrNull("error"),
                ),
            )
        }
        return StatusSnapshot(
            updatedAt = root.optLong("updatedAt", 0L),
            serverCount = root.optInt("serverCount", servers.size),
            onlineCount = root.optInt("onlineCount", servers.count { it.online }),
            totalPlayers = root.optInt("totalPlayers", servers.sumOf { if (it.online) it.players.online else 0 }),
            servers = servers,
        )
    }

    private fun parsePlayerList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = ArrayList<String>(array.length())
        for (index in 0 until array.length()) {
            val value = array.opt(index)
            val name = when (value) {
                is JSONObject -> value.optString("name", "")
                is String -> value
                else -> ""
            }
            if (name.isNotBlank()) result.add(name)
        }
        return result
    }
}
