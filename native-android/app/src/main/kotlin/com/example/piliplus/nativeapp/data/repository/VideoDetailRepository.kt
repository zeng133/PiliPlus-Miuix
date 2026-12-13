package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

data class VideoPart(
    val cid: Long,
    val page: Int,
    val title: String,
    val durationSeconds: Int,
)

data class VideoDetail(
    val aid: Long,
    val bvid: String,
    val cid: Long,
    val title: String,
    val description: String,
    val cover: String,
    val owner: String,
    val ownerFace: String,
    val views: Long,
    val likes: Long,
    val coins: Long,
    val favorites: Long,
    val durationSeconds: Int,
    val parts: List<VideoPart>,
)

class VideoDetailRepository {
    suspend fun load(aid: Long = 0L, bvid: String = ""): VideoDetail = withContext(Dispatchers.IO) {
        require(aid > 0L || bvid.isNotBlank()) { "缺少视频编号" }
        val id = if (bvid.isNotBlank()) "bvid=$bvid" else "aid=$aid"
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/view?$id"))
        check(root.optInt("code", -1) == 0) { root.optString("message").ifBlank { "视频信息加载失败" } }
        val data = root.optJSONObject("data") ?: error("视频信息为空")
        val owner = data.optJSONObject("owner") ?: JSONObject()
        val stat = data.optJSONObject("stat") ?: JSONObject()
        val pages = data.optJSONArray("pages") ?: JSONArray()
        val parts = buildList {
            for (i in 0 until pages.length()) {
                val p = pages.optJSONObject(i) ?: continue
                add(VideoPart(p.optLong("cid"), p.optInt("page", i + 1), p.optString("part"), p.optInt("duration")))
            }
        }
        val firstCid = data.optLong("cid").takeIf { it > 0L } ?: parts.firstOrNull()?.cid ?: 0L
        VideoDetail(
            aid = data.optLong("aid"),
            bvid = data.optString("bvid"),
            cid = firstCid,
            title = data.optString("title"),
            description = data.optString("desc"),
            cover = data.optString("pic"),
            owner = owner.optString("name"),
            ownerFace = owner.optString("face"),
            views = stat.optLong("view"),
            likes = stat.optLong("like"),
            coins = stat.optLong("coin"),
            favorites = stat.optLong("favorite"),
            durationSeconds = data.optInt("duration"),
            parts = parts,
        )
    }

    suspend fun loadPlayUrl(aid: Long, cid: Long, bvid: String): String = withContext(Dispatchers.IO) {
        val mixinKey = loadWbiMixinKey()
        val referer = "https://www.bilibili.com/video/$bvid/"
        val baseParams = linkedMapOf(
            "avid" to aid.toString(),
            "cid" to cid.toString(),
            "qn" to "80",
            "fnver" to "0",
            "fnval" to "0",
            "fourk" to "1",
            "otype" to "json",
        )
        var lastMessage = "当前视频没有可用的 MP4 播放流"
        for (quality in listOf("80", "64", "32", "16")) {
            val params = baseParams.toMutableMap().apply { this["qn"] = quality }
            val wts = System.currentTimeMillis() / 1000L
            params["wts"] = wts.toString()
            val query = params.toSortedMap().entries.joinToString("&") { (key, value) ->
                "${encodeWbi(key)}=${encodeWbi(value.replace(Regex("[!'()*]"), ""))}"
            }
            val wRid = md5(query + mixinKey)
            val url = "https://api.bilibili.com/x/player/wbi/playurl?$query&w_rid=$wRid"
            val root = JSONObject(BiliApiClient.get(url, referer))
            val code = root.optInt("code", -1)
            if (code != 0) {
                lastMessage = root.optString("message").ifBlank { "播放地址请求失败（$code）" }
                if (code == -10403 || code == -403 || code == -352) {
                    lastMessage += "（B站风控或播放权限限制）"
                }
                continue
            }
            val data = root.optJSONObject("data") ?: continue
            val durl = data.optJSONArray("durl") ?: JSONArray()
            for (i in 0 until durl.length()) {
                val stream = durl.optJSONObject(i) ?: continue
                val direct = stream.optString("url")
                if (direct.startsWith("https://") || direct.startsWith("http://")) return@withContext direct
                val backups = stream.optJSONArray("backup_url") ?: stream.optJSONArray("backupUrl") ?: JSONArray()
                for (j in 0 until backups.length()) {
                    val backup = backups.optString(j)
                    if (backup.startsWith("https://") || backup.startsWith("http://")) return@withContext backup
                }
            }
            val dash = data.optJSONObject("dash")
            if (dash != null && (dash.optJSONArray("video")?.length() ?: 0) > 0) {
                lastMessage = "B站仅返回 DASH 分离音视频流，当前播放器尚未完成 DASH 合流，已避免播放无声视频"
            }
        }
        error(lastMessage)
    }

    private suspend fun loadWbiMixinKey(): String {
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val data = root.optJSONObject("data") ?: error("无法获取 B 站 WBI 密钥")
        val wbi = data.optJSONObject("wbi_img") ?: error("B 站未返回 WBI 密钥")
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
        return table.take(32).map { raw[it] }.joinToString("")
    }

    private fun encodeWbi(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
