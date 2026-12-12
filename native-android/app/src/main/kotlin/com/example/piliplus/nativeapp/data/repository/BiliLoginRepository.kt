package com.example.piliplus.nativeapp.data.repository

import com.example.piliplus.nativeapp.data.account.BiliAccountManager
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.FormBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import android.util.Base64
import java.util.UUID
import javax.crypto.Cipher

data class BiliQrCode(val authCode: String, val url: String)
data class BiliWebKey(val hash: String, val publicKey: String)
data class BiliLoginResult(val success: Boolean, val message: String, val code: Int = 0)
enum class BiliQrStatus { WAITING, SCANNED, EXPIRED, SUCCESS }

class BiliLoginRepository {
    suspend fun createQrCode(): BiliQrCode = withContext(Dispatchers.IO) {
        // Use Bilibili's official web QR login flow. It returns a qrcode_key
        // and a URL that the regular Bilibili mobile app can scan.
        val root = JSONObject(BiliApiClient.get(
            "https://passport.bilibili.com/x/passport-login/web/qrcode/generate",
            "https://passport.bilibili.com/"
        ))
        if (root.optInt("code", -1) != 0) {
            throw IllegalStateException(root.optString("message").ifBlank { "二维码申请失败" })
        }
        val data = root.optJSONObject("data") ?: throw IllegalStateException("二维码响应缺少数据")
        BiliQrCode(
            authCode = data.optString("qrcode_key").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("服务器未返回 qrcode_key"),
            url = data.optString("url").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("服务器未返回二维码地址"),
        )
    }

    suspend fun pollQrCode(authCode: String): BiliQrStatus = withContext(Dispatchers.IO) {
        val url = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll"
            .toHttpUrl().newBuilder().addQueryParameter("qrcode_key", authCode).build()
        val root = JSONObject(BiliApiClient.get(url.toString(), "https://passport.bilibili.com/"))
        // The QR poll endpoint always returns top-level code=0 for a valid
        // response. The actual scan state is data.code (86101/86090/86038/0).
        val data = root.optJSONObject("data") ?: throw IllegalStateException("二维码轮询响应缺少 data")
        when (data.optInt("code", -1)) {
            0 -> {
                val redirect = data.optString("url").takeIf { it.isNotBlank() }
                    ?: throw IllegalStateException("扫码确认成功，但服务器没有返回登录跳转地址")
                val cookieUrl = redirect.toHttpUrl()
                val cookieNames = listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
                val header = cookieNames.mapNotNull { name ->
                    cookieUrl.queryParameter(name)?.takeIf { it.isNotBlank() }?.let { "$name=$it" }
                }.joinToString("; ")
                if (!header.contains("SESSDATA=") || !header.contains("DedeUserID=")) {
                    throw IllegalStateException("扫码已确认，但登录跳转地址未包含 SESSDATA / DedeUserID")
                }
                BiliAccountManager.importCookie(header)
                BiliQrStatus.SUCCESS
            }
            86038 -> BiliQrStatus.EXPIRED
            86090 -> BiliQrStatus.SCANNED
            86101 -> BiliQrStatus.WAITING
            else -> throw IllegalStateException(
                data.optString("message").ifBlank { "二维码登录失败：${data.optInt("code", -1)}" }
            )
        }
    }

    suspend fun fetchWebKey(): BiliWebKey = withContext(Dispatchers.IO) {
        val root = JSONObject(BiliApiClient.get("https://passport.bilibili.com/x/passport-login/web/key"))
        if (root.optInt("code", -1) != 0) throw IllegalStateException(root.optString("message"))
        val data = root.optJSONObject("data") ?: throw IllegalStateException("登录公钥数据为空")
        BiliWebKey(data.optString("hash"), data.optString("key"))
    }

    suspend fun loginByPassword(username: String, password: String): BiliLoginResult =
        withContext(Dispatchers.IO) {
            val key = fetchWebKey()
            val params = signedParams(mapOf(
                "bili_local_id" to DEVICE_ID, "build" to "2001100", "buvid" to BUVID,
                "c_locale" to "zh_CN", "channel" to "master", "device" to "phone",
                "device_id" to DEVICE_ID, "device_name" to "Android", "device_platform" to "Android",
                "disable_rcmd" to "0", "dt" to encode(rsaEncrypt(randomString(16), key.publicKey)),
                "from_pv" to "main.homepage.avatar-nologin.all.click",
                "from_url" to encode("bilibili://pegasus/promo"), "local_id" to BUVID,
                "mobi_app" to "android_hd", "password" to rsaEncrypt(key.hash + password, key.publicKey),
                "permission" to "ALL", "platform" to "android", "s_locale" to "zh_CN",
                "statistics" to STATISTICS, "username" to username
            ))
            val root = JSONObject(postForm("https://passport.bilibili.com/x/passport-login/oauth2/login", params))
            if (root.optInt("code", -1) != 0) return@withContext BiliLoginResult(false, root.optString("message").ifBlank { "密码登录失败" }, root.optInt("code", -1))
            val data = root.optJSONObject("data") ?: JSONObject()
            if (data.optInt("status") == 2) return@withContext BiliLoginResult(false, data.optString("message").ifBlank { "登录环境存在风险，需要额外验证" }, 2)
            if (!saveCookiesFromLoginData(data)) return@withContext BiliLoginResult(false, "登录接口未返回有效 Cookie")
            BiliLoginResult(true, "登录成功")
        }

    suspend fun sendSmsCode(phone: String, countryCode: Int): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val params = signedParams(mapOf(
            "build" to "2001100", "buvid" to BUVID, "c_locale" to "zh_CN", "channel" to "master",
            "cid" to countryCode.toString(), "disable_rcmd" to "0", "local_id" to BUVID,
            "login_session_id" to md5(BUVID + now.toString()), "mobi_app" to "android_hd",
            "platform" to "android", "s_locale" to "zh_CN", "statistics" to STATISTICS,
            "tel" to phone, "ts" to (now / 1000L).toString()
        ))
        val root = JSONObject(postForm("https://passport.bilibili.com/x/passport-login/sms/send", params))
        val data = root.optJSONObject("data") ?: JSONObject()
        if (root.optInt("code", -1) != 0 || data.optString("recaptcha_url").isNotEmpty()) {
            throw IllegalStateException(root.optString("message").ifBlank { "短信验证码发送失败" })
        }
        data.optString("captcha_key").takeIf { it.isNotBlank() } ?: throw IllegalStateException("服务器未返回 captcha_key")
    }

    suspend fun loginBySms(phone: String, countryCode: Int, code: String, captchaKey: String): BiliLoginResult =
        withContext(Dispatchers.IO) {
            val key = fetchWebKey()
            val params = signedParams(mapOf(
                "bili_local_id" to DEVICE_ID, "build" to "2001100", "buvid" to BUVID,
                "c_locale" to "zh_CN", "captcha_key" to captchaKey, "channel" to "master",
                "cid" to countryCode.toString(), "code" to code, "device" to "phone",
                "device_id" to DEVICE_ID, "device_name" to "Android", "device_platform" to "Android",
                "disable_rcmd" to "0", "dt" to encode(rsaEncrypt(randomString(16), key.publicKey)),
                "from_pv" to "main.my-information.my-login.0.click",
                "from_url" to encode("bilibili://user_center/mine"), "local_id" to BUVID,
                "mobi_app" to "android_hd", "platform" to "android", "s_locale" to "zh_CN",
                "statistics" to STATISTICS, "tel" to phone
            ))
            val root = JSONObject(postForm("https://passport.bilibili.com/x/passport-login/login/sms", params))
            if (root.optInt("code", -1) != 0) return@withContext BiliLoginResult(false, root.optString("message").ifBlank { "短信登录失败" }, root.optInt("code", -1))
            val data = root.optJSONObject("data") ?: JSONObject()
            if (!saveCookiesFromLoginData(data)) return@withContext BiliLoginResult(false, "登录接口未返回有效 Cookie")
            BiliLoginResult(true, "登录成功")
        }

    private fun saveCookiesFromLoginData(data: JSONObject): Boolean {
        val cookies = data.optJSONObject("cookie_info")?.optJSONArray("cookies") ?: return false
        val header = buildList {
            for (i in 0 until cookies.length()) {
                val item = cookies.optJSONObject(i) ?: continue
                val name = item.optString("name")
                val value = item.optString("value")
                if (name.isNotBlank() && value.isNotBlank()) add(name + "=" + value)
            }
        }.joinToString("; ")
        if (header.isBlank()) return false
        BiliAccountManager.importCookie(header)
        return true
    }

    private fun postForm(endpoint: String, params: Map<String, String>): String {
        val body = FormBody.Builder().apply { params.forEach { (key, value) -> add(key, value) } }.build()
        val request = Request.Builder().url(endpoint)
            .header("User-Agent", "Mozilla/5.0 BiliDroid/2.0.1 (bbcallen@gmail.com) os/android model/android_hd mobi_app/android_hd build/2001100")
            .header("app-key", "android_hd").header("Accept", "application/json")
            .post(body).build()
        okhttp3.OkHttpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("登录接口 HTTP " + response.code)
            return response.body?.string() ?: throw IllegalStateException("登录接口返回空响应")
        }
    }

    private fun rsaEncrypt(value: String, pem: String): String {
        val encoded = pem.replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "").replace("\\s".toRegex(), "")
        val publicKey = KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.decode(encoded, Base64.DEFAULT))
        )
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        return Base64.encodeToString(cipher.doFinal(value.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun randomString(length: Int): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return buildString { repeat(length) { append(chars.random()) } }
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
        val DEVICE_ID = UUID.randomUUID().toString().replace("-", "")
        val BUVID = "XY" + UUID.randomUUID().toString().replace("-", "").uppercase()
        const val STATISTICS = "{\"appId\":5,\"platform\":3,\"version\":\"2.0.1\",\"abtest\":\"\"}"
        const val APP_KEY = "dfca71928277209b"
        const val APP_SECRET = "b5475a8825547a4fc26c7d518eaaa02e"
    }
}
