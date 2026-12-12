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
        val url = "https://api.bilibili.com/x/player/playurl?avid=$aid&cid=$cid&qn=80&otype=json&fnver=0&fnval=0&fourk=1"
        val root = JSONObject(BiliApiClient.get(url, "https://www.bilibili.com/video/$bvid/"))
        check(root.optInt("code", -1) == 0) {
            val message = root.optString("message").ifBlank { "播放地址获取失败" }
            if (root.optInt("code") == -10403 || root.optInt("code") == -403) "$message（可能需要登录或该视频有播放限制）" else message
        }
        val data = root.optJSONObject("data") ?: error("播放地址为空")
        val durl = data.optJSONArray("durl") ?: JSONArray()
        val first = durl.optJSONObject(0) ?: error("当前视频没有可用的播放流")
        first.optString("url").takeIf { it.startsWith("https://") || it.startsWith("http://") }
            ?: first.optJSONArray("backup_url")?.optString(0)?.takeIf { it.isNotBlank() }
            ?: error("播放地址格式无效")
    }
}
