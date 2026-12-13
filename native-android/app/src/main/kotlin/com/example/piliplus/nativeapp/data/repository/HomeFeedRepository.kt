package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.model.PopularVideo
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * The native home feed follows the two public feeds enabled in the original
 * PiliPlus home: personalized recommendation and popular videos.
 */
class HomeFeedRepository {
    private val popularRepository = PopularVideoRepository()

    suspend fun load(recommendations: Boolean, page: Int): List<PopularVideo> {
        return if (recommendations) {
            loadRecommendations(page)
        } else {
            popularRepository.load(page = page + 1, pageSize = 20)
        }
    }

    private suspend fun loadRecommendations(freshIndex: Int): List<PopularVideo> =
        withContext(Dispatchers.IO) {
            val mixinKey = getMixinKey()
            val params = sortedMapOf<String, String>(
                "brush" to freshIndex.toString(),
                "feed_version" to "V8",
                "fresh_idx" to freshIndex.toString(),
                "fresh_type" to "4",
                "homepage_ver" to "1",
                "ps" to "20",
                "version" to "1",
                "wts" to (System.currentTimeMillis() / 1000L).toString(),
            )
            val query = params.entries.joinToString("&") { (key, value) ->
                "${encode(key)}=${encode(value.replace(Regex("[!'()*]"), ""))}"
            }
            val wRid = md5(query + mixinKey)
            val root = JSONObject(
                BiliApiClient.get(
                    "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd?$query&w_rid=$wRid",
                ),
            )
            val code = root.optInt("code", -1)
            if (code != 0) {
                throw IllegalStateException(
                    root.optString("message").ifBlank { "推荐接口错误：$code" },
                )
            }
            val data = root.optJSONObject("data")
                ?: throw IllegalStateException("推荐接口响应缺少 data 字段")
            val list = data.optJSONArray("item") ?: data.optJSONArray("items")
                ?: throw IllegalStateException(
                    "推荐接口响应缺少 item 列表，实际字段：" +
                        data.keys().asSequence().toList().joinToString(),
                )
            if (list.length() == 0) {
                throw IllegalStateException("Bilibili 推荐接口返回 0 条内容，请检查账号状态或 WBI 请求限制")
            }

            val result = buildList {
                for (index in 0 until list.length()) {
                    val item = list.optJSONObject(index) ?: continue
                    val goto = item.optString("goto")
                    if (goto != "av") continue
                    // Original PiliPlus reads the video ID from the id field.
                    val aid = item.optLong("id", item.optLong("aid"))
                    if (aid <= 0L) continue
                    val owner = item.optJSONObject("owner")
                    val stat = item.optJSONObject("stat")
                    val rawCover = item.optString("pic")
                    add(
                        PopularVideo(
                            aid = aid,
                            title = item.optString("title").ifBlank { "无标题视频" },
                            owner = owner?.optString("name").orEmpty(),
                            playCount = stat?.optLong("view") ?: 0L,
                            durationSeconds = item.optInt("duration"),
                            cover = when {
                                rawCover.startsWith("//") -> "https:$rawCover"
                                rawCover.startsWith("http://") -> rawCover.replaceFirst("http://", "https://")
                                else -> rawCover
                            },
                            bvid = item.optString("bvid"),
                        ),
                    )
                }
            }
            if (result.isEmpty()) {
                val first = list.optJSONObject(0)
                throw IllegalStateException(
                    "推荐接口返回 " + list.length() + " 条记录，但没有解析出视频；首条 goto=" +
                        first?.optString("goto") + "，id=" + first?.optString("id"),
                )
            }
            result
        }

    private fun getMixinKey(): String {
        val nav = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val code = nav.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(
                nav.optString("message").ifBlank { "获取 WBI 密钥失败：" + code },
            )
        }
        val wbi = nav.optJSONObject("data")?.optJSONObject("wbi_img")
            ?: throw IllegalStateException("无法获取推荐接口签名密钥")
        fun keyFromUrl(url: String): String =
            url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.')

        val origin = keyFromUrl(wbi.optString("img_url")) + keyFromUrl(wbi.optString("sub_url"))
        if (origin.length < 64) {
            throw IllegalStateException("WBI 密钥长度无效（" + origin.length + "）")
        }
        return MIXIN_KEY_TABLE.joinToString("") { index -> origin[index].toString() }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }

    private companion object {
        val MIXIN_KEY_TABLE = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32,
            15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19,
            29, 28, 14, 39, 12, 38, 41, 13,
        )
    }
}
