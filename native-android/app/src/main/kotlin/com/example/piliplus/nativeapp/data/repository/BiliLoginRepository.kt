package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.account.BiliAccountManager
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest

data class BiliQrCode(val authCode: String, val url: String)
enum class BiliQrStatus { WAITING, SCANNED, EXPIRED, SUCCESS }

class BiliLoginRepository {
    suspend fun createQrCode(): BiliQrCode = withContext(Dispatchers.IO) {
        val params = signedParams(mapOf(
            "local_id" to "0",
            "mobi_app" to "android_hd",
            "platform" to "android",
        ))
        val root = JSONObject(requestSigned("https://passport.bilibili.com/x/passport-tv-login/qrcode/auth_code", params))
        if (root.optInt("code", -1) != 0) {
            throw IllegalStateException(root.optString("message").ifBlank { "二维码申请失败" })
        }
        val data = root.optJSONObject("data") ?: throw IllegalStateException("二维码响应缺少数据")
        BiliQrCode(
            authCode = data.optString("auth_code").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("服务器未返回二维码授权码"),
            url = data.optString("url").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("服务器未返回二维码地址"),
        )
    }

    suspend fun pollQrCode(authCode: String): BiliQrStatus = withContext(Dispatchers.IO) {
        val params = signedParams(mapOf("auth_code" to authCode, "local_id" to "0"))
        val root = JSONObject(requestSigned("https://passport.bilibili.com/x/passport-tv-login/qrcode/poll", params))
        when (root.optInt("code", -1)) {
            0 -> {
                val data = root.optJSONObject("data") ?: throw IllegalStateException("登录成功但凭证数据为空")
                val cookieInfo = data.optJSONObject("cookie_info")
                    ?: throw IllegalStateException("登录响应缺少 Cookie 信息")
                val cookies = cookieInfo.optJSONArray("cookies")
                    ?: throw IllegalStateException("登录响应没有 Cookie 列表")
                val header = buildList {
                    for (i in 0 until cookies.length()) {
                        val item = cookies.optJSONObject(i) ?: continue
                        val name = item.optString("name")
                        val value = item.optString("value")
                        if (name.isNotBlank() && value.isNotBlank()) add("$name=$value")
                    }
                }.joinToString("; ")
                if (header.isBlank()) throw IllegalStateException("登录响应 Cookie 为空")
                BiliAccountManager.importCookie(header)
                BiliQrStatus.SUCCESS
            }
            86038 -> BiliQrStatus.EXPIRED
            86090 -> BiliQrStatus.SCANNED
            86101 -> BiliQrStatus.WAITING
            else -> throw IllegalStateException(root.optString("message").ifBlank {
                "二维码登录失败：${root.optInt("code", -1)}"
            })
        }
    }

    private fun signedParams(input: Map<String, String>): Map<String, String> {
        val params = input.toMutableMap()
        params["appkey"] = APP_KEY
        params["ts"] = (System.currentTimeMillis() / 1000L).toString()
        val query = params.toSortedMap().entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        params["sign"] = md5(query + APP_SECRET)
        return params
    }

    private fun requestSigned(endpoint: String, params: Map<String, String>): String {
        val url = endpoint.toHttpUrl().newBuilder().apply {
            params.forEach { (key, value) -> addQueryParameter(key, value) }
        }.build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 BiliDroid/2.0.1 (bbcallen@gmail.com) os/android model/android_hd mobi_app/android_hd build/2001100")
            .header("Accept", "application/json")
            .post(ByteArray(0).toRequestBody())
            .build()
        okhttp3.OkHttpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("登录接口 HTTP ${response.code}")
            return response.body?.string() ?: throw IllegalStateException("登录接口返回空响应")
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val APP_KEY = "dfca71928277209b"
        const val APP_SECRET = "b5475a8825547a4fc26c7d518eaaa02e"
    }
}
