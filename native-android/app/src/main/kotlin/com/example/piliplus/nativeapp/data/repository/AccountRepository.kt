package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.account.BiliAccountManager
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class BiliUser(
    val mid: Long,
    val name: String,
    val face: String,
    val level: Int,
    val vip: Boolean,
)

class AccountRepository {
    suspend fun verifyCurrentAccount(): BiliUser = withContext(Dispatchers.IO) {
        val root = JSONObject(BiliApiClient.get("https://api.bilibili.com/x/web-interface/nav"))
        val code = root.optInt("code", -1)
        if (code != 0) {
            throw IllegalStateException(root.optString("message").ifBlank { "账号验证失败：$code" })
        }
        val data = root.optJSONObject("data")
            ?: throw IllegalStateException("账号接口没有返回用户数据")
        if (!data.optBoolean("isLogin", false)) {
            throw IllegalStateException("Cookie 无效或已过期，请重新导入")
        }
        BiliUser(
            mid = data.optLong("mid"),
            name = data.optString("uname", "Bilibili 用户"),
            face = data.optString("face"),
            level = data.optJSONObject("level_info")?.optInt("current_level") ?: 0,
            vip = data.optInt("vipStatus") == 1,
        )
    }

    fun hasLoginCookies(): Boolean = BiliAccountManager.isLoggedIn()
    fun importCookie(cookie: String) = BiliAccountManager.importCookie(cookie)
    fun logout() = BiliAccountManager.logout()
}
