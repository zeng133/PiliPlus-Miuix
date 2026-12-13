package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.model.PopularVideo
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class PopularVideoRepository {
    suspend fun load(page: Int = 1, pageSize: Int = 20): List<PopularVideo> =
        withContext(Dispatchers.IO) {
            val url = "https://api.bilibili.com/x/web-interface/popular?pn=$page&ps=$pageSize"
            val root = JSONObject(BiliApiClient.get(url))
            val code = root.optInt("code", -1)
            if (code != 0) {
                throw IllegalStateException(
                    root.optString("message").ifBlank { "Bilibili API 错误：$code" },
                )
            }

            val videos = root.optJSONObject("data")?.optJSONArray("list")
                ?: return@withContext emptyList()

            buildList {
                for (index in 0 until videos.length()) {
                    val item = videos.optJSONObject(index) ?: continue
                    val owner = item.optJSONObject("owner")
                    val stat = item.optJSONObject("stat")
                    add(
                        PopularVideo(
                            aid = item.optLong("aid"),
                            title = item.optString("title").ifBlank { "无标题视频" },
                            owner = owner?.optString("name").orEmpty(),
                            playCount = stat?.optLong("view") ?: 0L,
                            durationSeconds = item.optInt("duration"),
                            cover = item.optString("pic").let { cover ->
                                when {
                                    cover.startsWith("//") -> "https:$cover"
                                    cover.startsWith("http://") -> cover.replaceFirst("http://", "https://")
                                    else -> cover
                                }
                            },
                            bvid = item.optString("bvid"),
                        ),
                    )
                }
            }
        }
}
