package top.haicube.hcm.data

import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

object HcmJson {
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
            title = root.str("title").ifBlank { "HaiCubeMobile" },
            notes = stringList(root.optJSONArray("notes")),
            publishedAt = root.strOrNull("publishedAt")?.let { value ->
                runCatching { Instant.parse(value).toEpochMilli() }.getOrNull()
            },
            minVersionCode = root.intOrNull("minVersionCode"),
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
}
