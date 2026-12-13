package com.example.piliplus.nativeapp.data.remote

import com.example.piliplus.nativeapp.data.account.BiliCookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP client for Bilibili APIs.
 *
 * The original PiliPlus AccountManager attaches both the account Cookie header
 * and account identity headers to authenticated API calls. Keep that behavior
 * explicit here instead of relying only on OkHttp's implicit CookieJar bridge.
 */
object BiliApiClient {
    @Volatile private var cookieJar: BiliCookieJar? = null
    @Volatile private var client: OkHttpClient = buildClient(null)

    @Synchronized
    fun installCookieJar(jar: BiliCookieJar) {
        cookieJar = jar
        client = buildClient(jar)
    }

    private fun buildClient(jar: BiliCookieJar?): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply { if (jar != null) cookieJar(jar) }
            .build()

    fun get(
        url: String,
        referer: String = "https://www.bilibili.com/",
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val target = url.toHttpUrl()
        val activeJar = cookieJar
        val builder = Request.Builder()
            .url(target)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", referer)

        // Match PiliPlus AccountManager: signed-in API requests carry the
        // account identity headers in addition to the Cookie header.
        if (target.host.equals("api.bilibili.com", ignoreCase = true) &&
            activeJar?.hasLoginCookies() == true
        ) {
            activeJar.piliPlusAccountHeaders(activeJar.loginMid() ?: 0L)
                .forEach { (name, value) -> builder.header(name, value) }
        }

        // OkHttp's CookieJar is the single source of truth for the transmitted
        // Cookie header. This mirrors PiliPlus AccountManager.loadForRequest()
        // and prevents a manually supplied Cookie header from being replaced
        // by the later BridgeInterceptor cookie resolution.
        extraHeaders.forEach { (name, value) ->
            if (!name.equals("Cookie", ignoreCase = true)) {
                builder.header(name, value)
            }
        }
        val request = builder.get().build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val responseBody = response.body?.string().orEmpty().take(600)
                throw BiliHttpException(
                    "HTTP ${response.code} ${response.message}: ${responseBody.ifBlank { "服务器未返回错误详情" }}",
                )
            }
            return response.body?.string()
                ?: throw BiliHttpException("服务器返回空响应")
        }
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}

class BiliHttpException(message: String) : Exception(message)
