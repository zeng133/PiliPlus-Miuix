package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

enum class MineSectionKey(val title: String) {
    FAVORITES("我的收藏"),
    HISTORY("观看记录"),
    LATER("稍后再看"),
    SUBSCRIPTIONS("我的订阅"),
}

data class MinePreviewItem(
    val id: String,
    val title: String,
    val cover: String,
    val subtitle: String,
    val aid: Long = 0L,
    val bvid: String = "",
    val badge: String = "",
    val progressLabel: String = "",
    val progressFraction: Float? = null,
)

data class MineSectionData(
    val count: Int?,
    val items: List<MinePreviewItem>,
)

class MineRepository {
    suspend fun load(section: MineSectionKey, mid: Long): MineSectionData =
        withContext(Dispatchers.IO) {
            when (section) {
                MineSectionKey.FAVORITES -> loadFavorites(mid)
                MineSectionKey.HISTORY -> loadHistory()
                MineSectionKey.LATER -> loadLater()
                MineSectionKey.SUBSCRIPTIONS -> loadSubscriptions(mid)
            }
        }

    private fun loadFavorites(mid: Long): MineSectionData {
        val root = request(
            "https://api.bilibili.com/x/v3/fav/folder/created/list?pn=1&ps=20&up_mid=$mid",
        )
        val data = root.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val items = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val title = item.optString("title").ifBlank { "未命名收藏夹" }
                val mediaCount = item.optInt("media_count")
                val attr = item.optInt("attr", -1)
                val visibility = when {
                    attr < 0 -> ""
                    (attr and 1) == 0 -> "公开"
                    else -> "私有"
                }
                add(
                    MinePreviewItem(
                        id = item.optLong("id").toString(),
                        title = title,
                        cover = item.optString("cover"),
                        subtitle = buildList {
                            add("共 $mediaCount 条视频")
                            if (visibility.isNotBlank()) add(visibility)
                        }.joinToString(" · "),
                        badge = "收藏夹",
                    ),
                )
            }
        }
        return MineSectionData(data.optInt("count", items.size), items)
    }

    private fun loadHistory(): MineSectionData {
        val root = request(
            "https://api.bilibili.com/x/web-interface/history/cursor?type=all&ps=20&max=0&view_at=0",
        )
        val data = root.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val items = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val history = item.optJSONObject("history") ?: JSONObject()
                val bvid = history.optString("bvid")
                val aid = history.optLong("oid")
                val author = item.optString("author_name")
                val progress = item.optInt("progress")
                val duration = item.optInt("duration")
                val progressText = when {
                    duration <= 0 -> ""
                    progress == -1 -> "已看完"
                    else -> "${formatDuration(progress.coerceAtLeast(0))} / ${formatDuration(duration)}"
                }
                val progressFraction = when {
                    progress == -1 -> 1f
                    duration > 0 && progress > 0 -> (progress.toFloat() / duration).coerceIn(0f, 1f)
                    else -> null
                }
                add(
                    MinePreviewItem(
                        id = "${history.optString("business")}:$aid:$index",
                        title = item.optString("title").ifBlank { "历史记录" },
                        cover = item.optString("cover"),
                        subtitle = "",
                        aid = aid,
                        bvid = bvid,
                        badge = if (item.optInt("is_fav") == 1) "已收藏" else item.optString("badge"),
                        progressLabel = progressText,
                        progressFraction = progressFraction,
                    ),
                )
            }
        }
        return MineSectionData(null, items)
    }

    private fun loadLater(): MineSectionData {
        val params = linkedMapOf(
            "pn" to "1",
            "ps" to "20",
            "viewed" to "0",
            "key" to "",
            "asc" to "false",
            "need_split" to "true",
            "web_location" to "333.881",
        )
        val root = request(signWbi("https://api.bilibili.com/x/v2/history/toview/web", params))
        val data = root.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val items = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val owner = item.optJSONObject("owner") ?: JSONObject()
                val progress = item.optInt("progress")
                val duration = item.optInt("duration")
                val rights = item.optJSONObject("rights") ?: JSONObject()
                val charging = item.optJSONObject("charging_pay")?.optInt("level", 0)?.let { it > 0 } == true
                val pgcLabel = item.optString("pgc_label")
                val isPugv = item.optBoolean("is_pugv", false)
                val badge = when {
                    charging -> "充电专属"
                    rights.optInt("is_cooperation") == 1 -> "合作"
                    pgcLabel.isNotBlank() -> pgcLabel
                    isPugv -> "课堂"
                    else -> ""
                }
                val progressText = when {
                    progress != 0 && duration > 0 && progress == -1 -> "已看完"
                    progress != 0 && duration > 0 -> "${formatDuration(progress.coerceAtLeast(0))} / ${formatDuration(duration)}"
                    duration > 0 -> formatDuration(duration)
                    else -> ""
                }
                val progressFraction = when {
                    progress == -1 -> 1f
                    progress > 0 && duration > 0 -> (progress.toFloat() / duration).coerceIn(0f, 1f)
                    else -> null
                }
                add(
                    MinePreviewItem(
                        id = item.optLong("aid").takeIf { it > 0L }?.toString()
                            ?: item.optString("bvid").ifBlank { index.toString() },
                        title = item.optString("title").ifBlank { "稍后再看" },
                        cover = item.optString("pic"),
                        subtitle = "",
                        aid = item.optLong("aid"),
                        bvid = item.optString("bvid"),
                        badge = badge,
                        progressLabel = progressText,
                        progressFraction = progressFraction,
                    ),
                )
            }
        }
        return MineSectionData(data.optInt("count", items.size), items)
    }

    private fun loadSubscriptions(mid: Long): MineSectionData {
        val root = request(
            "https://api.bilibili.com/x/v3/fav/folder/collected/list?up_mid=$mid&ps=20&pn=1&platform=web",
        )
        val data = root.optJSONObject("data") ?: JSONObject()
        val list = data.optJSONArray("list") ?: JSONArray()
        val items = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val type = item.optInt("type")
                val typeLabel = when (type) {
                    11 -> "收藏夹"
                    21 -> "合集"
                    else -> "订阅"
                }
                add(
                    MinePreviewItem(
                        id = item.optLong("id").toString().ifBlank { index.toString() },
                        title = item.optString("title").ifBlank { "未命名订阅" },
                        cover = item.optString("cover"),
                        subtitle = "",
                        badge = typeLabel,
                    ),
                )
            }
        }
        return MineSectionData(data.optInt("count", items.size), items)
    }

    private fun request(url: String): JSONObject {
        val root = JSONObject(BiliApiClient.get(url))
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(
                root.optString("message").ifBlank { "Bilibili 接口错误：$code" },
            )
        }
        return root
    }

    private fun signWbi(baseUrl: String, source: Map<String, String>): String {
        val nav = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        check(nav.optInt("code", -1) == 0) { "无法获取 B 站 WBI 密钥" }
        val wbi = nav.optJSONObject("data")?.optJSONObject("wbi_img")
            ?: error("B 站未返回 WBI 密钥")

        fun keyFrom(url: String): String =
            url.substringAfterLast('/').substringBeforeLast('.').takeIf { it.length == 32 }
                ?: error("B 站 WBI 密钥格式无效")

        val raw = keyFrom(wbi.optString("img_url")) + keyFrom(wbi.optString("sub_url"))
        val table = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
        )
        val mixinKey = table.take(32).map { raw[it] }.joinToString("")
        val params = source.toMutableMap()
        params["wts"] = (System.currentTimeMillis() / 1000L).toString()
        val query = params.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${encodeWbi(key)}=${encodeWbi(value.replace(Regex("[!'()*]"), ""))}"
        }
        val digest = MessageDigest.getInstance("MD5")
            .digest((query + mixinKey).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return "$baseUrl?$query&w_rid=$digest"
    }

    private fun encodeWbi(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = safe % 3600 / 60
        val remaining = safe % 60
        return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, remaining)
        else "%d:%02d".format(minutes, remaining)
    }
}
