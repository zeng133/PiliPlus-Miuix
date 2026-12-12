package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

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
        require(aid > 0L && cid > 0L) { "视频 aid / cid 无效" }
        val referer = "https://www.bilibili.com/video/$bvid/"
        var lastMessage = "播放地址获取失败"
        // Use the current WBI endpoint rather than the retired unsigned playurl API.
        // fnval=0 deliberately requests the progressive MP4 stream, which Media3 can
        // play directly without having to mux Bilibili's separate DASH audio/video tracks.
        for (quality in listOf(80, 64, 32, 16)) {
            val params = linkedMapOf(
                "avid" to aid.toString(),
                "cid" to cid.toString(),
                "qn" to quality.toString(),
                "fnver" to "0",
                "fnval" to "0",
                "fourk" to "1",
                "otype" to "json",
            )
            val signed = signWbi(params)
            val url = okhttp3.HttpUrl.Builder().scheme("https").host("api.bilibili.com")
                .addPathSegments("x/player/wbi/playurl")
                .apply { signed.forEach { (key, value) -> addQueryParameter(key, value) } }
                .build()
            val root = JSONObject(BiliApiClient.get(url.toString(), referer))
            val code = root.optInt("code", -1)
            if (code != 0) {
                lastMessage = root.optString("message").ifBlank { "播放地址获取失败（$code）" }
                continue
            }
            val data = root.optJSONObject("data") ?: continue
            val durl = data.optJSONArray("durl") ?: JSONArray()
            for (i in 0 until durl.length()) {
                val item = durl.optJSONObject(i) ?: continue
                val primary = item.optString("url")
                if (primary.startsWith("https://") || primary.startsWith("http://")) return@withContext primary
                val backups = item.optJSONArray("backup_url") ?: JSONArray()
                for (j in 0 until backups.length()) {
                    val backup = backups.optString(j)
                    if (backup.startsWith("https://") || backup.startsWith("http://")) return@withContext backup
                }
            }
            lastMessage = "服务器没有返回可直接播放的 MP4 流（可能仅提供 DASH 或需要登录）"
        }
        throw IllegalStateException("$lastMessage；请确认账号登录状态及视频播放权限")
    }

    private fun signWbi(input: Map<String, String>): Map<String, String> {
        val nav = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val wbi = nav.optJSONObject("data")?.optJSONObject("wbi_img")
            ?: throw IllegalStateException("无法获取 B 站 WBI 签名密钥")
        fun key(url: String) = url.substringAfterLast('/').substringBeforeLast('.')
        val original = key(wbi.optString("img_url")) + key(wbi.optString("sub_url"))
        val table = intArrayOf(46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13)
        check(original.length >= 64) { "B 站 WBI 密钥格式异常" }
        val mixin = table.map { original[it] }.joinToString("").take(32)
        val params = input.toMutableMap()
        params["wts"] = (System.currentTimeMillis() / 1000L).toString()
        val query = params.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${encodeWbi(key)}=${encodeWbi(value.replace(Regex("[!'()*]"), ""))}"
        }
        params["w_rid"] = java.security.MessageDigest.getInstance("MD5")
            .digest((query + mixin).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return params
    }

    private fun encodeWbi(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
