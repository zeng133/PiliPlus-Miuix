package com.example.piliplus.nativeapp.data.remote

import com.example.piliplus.nativeapp.data.account.BiliCookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP client for Bilibili APIs.
 * OkHttp transparently negotiates and decompresses gzip responses.
 */
object BiliApiClient {
    @Volatile private var client: OkHttpClient = buildClient(null)

    @Synchronized
    fun installCookieJar(jar: BiliCookieJar) {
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
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", referer)
        extraHeaders.forEach { (name, value) -> builder.header(name, value) }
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
