package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

data class SearchHotWord(val keyword: String, val showName: String)
data class SearchVideoItem(
    val aid: Long, val bvid: String, val title: String, val author: String,
    val play: String, val duration: String, val cover: String, val description: String,
)
data class SearchSuggestion(val term: String, val display: String)
data class SearchUserItem(
    val mid: Long, val name: String, val face: String, val sign: String,
    val fans: String, val videos: String, val level: Int, val verify: String,
    val isUp: Boolean, val isLive: Boolean,
)

class SearchRepository {
    suspend fun loadTrending(limit: Int = 10): List<SearchHotWord> = withContext(Dispatchers.IO) {
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/v2/search/trending/ranking?limit=$limit"))
        check(root.optInt("code") == 0) { root.optString("message", "热搜加载失败") }
        val list = root.optJSONObject("data")?.optJSONArray("list") ?: JSONArray()
        buildList {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val word = item.optString("keyword")
                if (word.isNotBlank()) add(SearchHotWord(word, item.optString("show_name", word)))
            }
        }
    }

    suspend fun suggest(term: String): List<SearchSuggestion> = withContext(Dispatchers.IO) {
        val params = linkedMapOf<String, String>(
            "term" to term, "highlight" to "0", "spmid" to "333.1365", "web_location" to "333.1365",
        )
        val signed = signWbi(params)
        val url = HttpUrl.Builder().scheme("https").host("api.bilibili.com")
            .addPathSegments("x/web-interface/suggest")
            .apply { signed.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val root = JSONObject(BiliApiClient.get(url.toString()))
        if (root.optInt("code") != 0) return@withContext emptyList()
        val tags = root.optJSONObject("data")?.optJSONObject("result")?.optJSONArray("tag") ?: JSONArray()
        buildList {
            for (i in 0 until tags.length()) {
                val item = tags.optJSONObject(i) ?: continue
                val value = item.optString("term")
                if (value.isNotBlank()) add(SearchSuggestion(value, item.optString("name", value)))
            }
        }
    }

    suspend fun searchVideos(keyword: String, page: Int = 1): List<SearchVideoItem> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "search_type" to "video", "keyword" to keyword, "page" to page.toString(),
            "page_size" to "20", "platform" to "pc", "web_location" to "1430654",
        )
        val signed = signWbi(params)
        val url = HttpUrl.Builder().scheme("https").host("api.bilibili.com")
            .addPathSegments("x/web-interface/wbi/search/type")
            .apply { signed.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        // Build Referer with OkHttp URL encoding. Raw CJK characters are invalid in HTTP header values.
        val referer = HttpUrl.Builder().scheme("https").host("search.bilibili.com")
            .addPathSegments("video")
            .addQueryParameter("keyword", keyword)
            .build()
            .toString()
        val root = JSONObject(BiliApiClient.get(url.toString(), referer))
        check(root.optInt("code") == 0) { root.optString("message", "搜索失败") }
        val list = root.optJSONObject("data")?.optJSONArray("result") ?: JSONArray()
        buildList {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                add(SearchVideoItem(
                    aid = item.optLong("aid"), bvid = item.optString("bvid"),
                    title = item.optString("title").replace(Regex("<[^>]*>"), ""),
                    author = item.optString("author"), play = item.optString("play"),
                    duration = item.optString("duration"), cover = item.optString("pic"),
                    description = item.optString("description"),
                ))
            }
        }
    }

    suspend fun searchUsers(keyword: String, page: Int = 1): List<SearchUserItem> = withContext(Dispatchers.IO) {
        val params = linkedMapOf(
            "search_type" to "bili_user",
            "keyword" to keyword,
            "page" to page.toString(),
            "page_size" to "20",
            "platform" to "pc",
            "web_location" to "1430654",
            "order" to "",
            "order_sort" to "0",
            "user_type" to "0",
        )
        val signed = signWbi(params)
        val url = HttpUrl.Builder().scheme("https").host("api.bilibili.com")
            .addPathSegments("x/web-interface/wbi/search/type")
            .apply { signed.forEach { (k, v) -> addQueryParameter(k, v) } }.build()
        val referer = HttpUrl.Builder().scheme("https").host("search.bilibili.com")
            .addPathSegments("bili_user")
            .addQueryParameter("keyword", keyword)
            .build().toString()
        val root = JSONObject(BiliApiClient.get(url.toString(), referer))
        check(root.optInt("code") == 0) { root.optString("message", "用户搜索失败") }
        val list = root.optJSONObject("data")?.optJSONArray("result") ?: JSONArray()
        buildList {
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val verify = item.optJSONObject("official_verify")?.optString("desc").orEmpty()
                add(SearchUserItem(
                    mid = item.optLong("mid"),
                    name = item.optString("uname"),
                    face = item.optString("upic"),
                    sign = item.optString("usign"),
                    fans = item.optString("fans"),
                    videos = item.optString("videos"),
                    level = item.optInt("level"),
                    verify = verify,
                    isUp = item.optInt("is_upuser") == 1,
                    isLive = item.optInt("is_live") == 1,
                ))
            }
        }
    }

    private fun signWbi(input: Map<String, String>): Map<String, String> {
        val nav = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val wbi = nav.optJSONObject("data")?.optJSONObject("wbi_img")
            ?: throw IllegalStateException("无法获取 WBI 签名密钥")
        fun key(url: String): String = url.substringAfterLast('/').substringBeforeLast('.')
        val original = key(wbi.optString("img_url")) + key(wbi.optString("sub_url"))
        val table = intArrayOf(46,47,18,2,53,8,23,32,15,50,10,31,58,3,45,35,27,43,5,49,33,9,42,19,29,28,14,39,12,38,41,13)
        if (original.length < 64) throw IllegalStateException("WBI 密钥格式异常")
        val mixin = table.map { original[it] }.joinToString("").take(32)
        val params = input.toMutableMap()
        params["wts"] = (System.currentTimeMillis() / 1000L).toString()
        val query = params.toSortedMap().entries.joinToString("&") { (k, v) ->
            "${encode(k)}=${encode(v.replace(Regex("[!'()*]"), ""))}"
        }
        params["w_rid"] = md5(query + mixin)
        return params
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    private fun md5(value: String): String = MessageDigest.getInstance("MD5")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
