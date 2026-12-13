package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.account.BiliAccountManager
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject

data class BiliRelationUser(
    val mid: Long,
    val name: String,
    val face: String,
    val sign: String,
    val attribute: Int = 0,
)

data class BiliRelationPage(
    val items: List<BiliRelationUser>,
    val total: Int,
    val endpoint: String,
    val responseMessage: String,
    val cookieNames: Set<String>,
)

data class BiliRelationTag(
    val tagId: Int?,
    val name: String,
    val count: Int?,
)

data class BiliUser(
    val mid: Long,
    val name: String,
    val face: String,
    val level: Int,
    val vip: Boolean,
    val following: Long,
    val followers: Long,
    val dynamicCount: Long,
    val coin: Double,
    val currentExp: Long,
    val nextExp: Long,
    val vipDueDate: Long,
    val vipType: Int,
    val officialDesc: String,
)

class AccountRepository {
    companion object {
        @Volatile
        private var cachedUser: BiliUser? = null
    }

    /** Returns the last verified account immediately when the Mine page is recreated. */
    fun cachedCurrentUser(): BiliUser? = cachedUser

    suspend fun verifyCurrentAccount(): BiliUser = withContext(Dispatchers.IO) {
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(root.optString("message").ifBlank { "账号验证失败：$code" })
        }
        val data = root.optJSONObject("data")
            ?: throw IllegalStateException("账号接口没有返回用户数据")
        if (!data.optBoolean("isLogin", false)) {
            cachedUser = null
            throw IllegalStateException("Cookie 无效或已过期，请重新导入")
        }

        val mid = data.optLong("mid")
        val statRoot = JSONObject(
            BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav/stat")
        )
        val statData = statRoot.optJSONObject("data")
        if (statRoot.optInt("code", -1) != 0 || statData == null) {
            throw IllegalStateException(
                statRoot.optString("message").ifBlank { "用户统计信息获取失败" }
            )
        }

        BiliUser(
            mid = mid,
            name = data.optString("uname", "Bilibili 用户"),
            face = data.optString("face"),
            level = data.optJSONObject("level_info")?.optInt("current_level") ?: 0,
            vip = data.optInt("vipStatus") == 1,
            following = statData.optLong("following"),
            followers = statData.optLong("follower"),
            dynamicCount = statData.optLong("dynamic_count"),
            coin = data.optDouble("money", 0.0),
            currentExp = data.optJSONObject("level_info")?.optLong("current_exp") ?: 0L,
            nextExp = data.optJSONObject("level_info")?.optLong("next_exp")
                ?: data.optJSONObject("level_info")?.optLong("current_exp") ?: 0L,
            vipDueDate = data.optLong("vipDueDate"),
            vipType = data.optInt("vipType"),
            officialDesc = data.optJSONObject("officialVerify")?.optString("desc").orEmpty(),
        ).also { verifiedUser ->
            cachedUser = verifiedUser
        }
    }

    fun accountCookieMid(): Long? =
        BiliAccountManager.cookieJar.loginMid()

    suspend fun loadFollowingTags(): List<BiliRelationTag> = withContext(Dispatchers.IO) {
        val cookieJar = BiliAccountManager.cookieJar
        val loginMid = cookieJar.loginMid()
        if (!cookieJar.hasLoginCookies() || loginMid == null) {
            throw IllegalStateException(
                "本机未找到可用于 Bilibili API 的 SESSDATA / DedeUserID，请重新扫码登录",
            )
        }
        val tagsUrl = "https://api.bilibili.com/x/relation/tags".toHttpUrl()
        val cookieHeader = cookieJar.cookieHeaderFor(tagsUrl)
        if (cookieHeader.isBlank()) {
            throw IllegalStateException(
                "账号 Cookie 已保存，但没有匹配 api.bilibili.com 的 Cookie，请重新登录",
            )
        }
        val root = JSONObject(
            BiliApiClient.get(
                tagsUrl.toString(),
                referer = "https://www.bilibili.com",
                extraHeaders = cookieJar.piliPlusAccountHeaders(loginMid) +
                    mapOf("Cookie" to cookieHeader),
            ),
        )
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(
                root.optString("message").ifBlank { "关注分组加载失败（接口代码：$code）" },
            )
        }
        val list = root.optJSONArray("data") ?: org.json.JSONArray()
        buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val tagId = item.optInt("tagid").takeIf { it > 0 } ?: continue
                add(
                    BiliRelationTag(
                        tagId = tagId,
                        name = item.optString("name").ifBlank { "未命名分组" },
                        count = item.optInt("count").takeIf { item.has("count") },
                    ),
                )
            }
        }
    }

    suspend fun loadRelations(
        mid: Long,
        fans: Boolean,
        page: Int = 1,
        pageSize: Int = 20,
        orderType: String = "",
        tagId: Int? = null,
    ): BiliRelationPage = withContext(Dispatchers.IO) {
        // FollowPage uses /followings for the default tab and /relation/tag
        // for a custom group. FansPage uses its separate /relation/fans API.
        val endpoint = when {
            fans -> "fans"
            tagId != null -> "tag"
            else -> "followings"
        }
        val actualOrderType = if (fans) "attention" else orderType
        val url = if (tagId != null && !fans) {
            "https://api.bilibili.com/x/relation/tag?mid=$mid&tagid=$tagId&pn=$page&ps=$pageSize&order_type=$actualOrderType"
        } else {
            "https://api.bilibili.com/x/relation/$endpoint?vmid=$mid&pn=$page&ps=$pageSize&order=desc&order_type=$actualOrderType"
        }
        val cookieJar = BiliAccountManager.cookieJar
        val loginMid = cookieJar.loginMid()
        if (!cookieJar.hasLoginCookies() || loginMid == null) {
            throw IllegalStateException(
                "当前原生账号没有完整登录 Cookie（SESSDATA / DedeUserID）。请重新扫码登录后再加载关注/粉丝",
            )
        }
        if (loginMid != mid) {
            throw IllegalStateException(
                "当前 Cookie UID 为 " + loginMid + "，但页面 UID 为 " + mid +
                    "。请切换到对应账号后重试",
            )
        }
        val cookieNames = cookieJar.cookieNamesForBilibili()
        val cookieHeader = cookieJar.cookieHeaderFor(url.toHttpUrl())
        if (cookieHeader.isBlank()) {
            throw IllegalStateException(
                "已保存登录凭证，但请求 api.bilibili.com 时没有可发送的 Cookie，请重新登录",
            )
        }
        val accountHeaders = cookieJar.piliPlusAccountHeaders(loginMid) +
            mapOf("Cookie" to cookieHeader)
        val root = JSONObject(
            BiliApiClient.get(
                url,
                referer = "https://www.bilibili.com",
                extraHeaders = accountHeaders,
            ),
        )
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(
                root.optString("message").ifBlank { "列表加载失败（接口代码：$code）" },
            )
        }
        val dataObject = root.optJSONObject("data")
        val list = if (tagId != null && !fans) {
            root.optJSONArray("data")
                ?: throw IllegalStateException("关注分组接口没有返回数组 data")
        } else {
            dataObject?.optJSONArray("list")
                ?: throw IllegalStateException("关系接口没有返回 data.list，响应格式可能已变化")
        }
        val users = buildList {
            for (index in 0 until list.length()) {
                val item = list.optJSONObject(index) ?: continue
                val userMid = item.optLong("mid")
                if (userMid <= 0L) continue
                add(
                    BiliRelationUser(
                        mid = userMid,
                        name = item.optString("uname", "未知用户"),
                        face = item.optString("face").let { if (it.startsWith("//")) "https:$it" else it },
                        sign = item.optString("sign"),
                        attribute = item.optInt("attribute"),
                    ),
                )
            }
        }
        val total = dataObject?.optInt("total", users.size) ?: 0
        if (list.length() > 0 && users.isEmpty()) {
            throw IllegalStateException("接口返回了 ${list.length()} 条记录，但无法解析用户 UID")
        }
        if (list.length() == 0 && total > 0) {
            throw IllegalStateException("Bilibili 报告有 ${total} 个用户，但当前页列表为空；可能触发访问限制")
        }
        BiliRelationPage(
            items = users,
            total = total,
            endpoint = if (tagId != null && !fans) "/x/relation/tag?tagid=$tagId" else "/x/relation/$endpoint",
            responseMessage = root.optString("message", ""),
            cookieNames = cookieNames,
        )
    }

    fun hasLoginCookies(): Boolean = BiliAccountManager.isLoggedIn()

    fun importCookie(cookie: String) {
        BiliAccountManager.importCookie(cookie)
        cachedUser = null
    }

    fun logout() {
        BiliAccountManager.logout()
        cachedUser = null
    }
}
