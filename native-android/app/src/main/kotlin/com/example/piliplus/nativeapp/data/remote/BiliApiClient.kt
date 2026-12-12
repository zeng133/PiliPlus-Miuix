package com.example.piliplus.nativeapp.data.remote

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP client for Bilibili APIs.
 * OkHttp transparently negotiates and decompresses gzip when Accept-Encoding
 * is not set manually. Do not add an explicit Accept-Encoding header here.
 */
object BiliApiClient {
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    fun get(url: String, referer: String = "https://www.bilibili.com/"): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", referer)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw BiliHttpException("HTTP ${response.code}")
            }
            return response.body?.string()
                ?: throw BiliHttpException("服务器返回空响应")
        }
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}

class BiliHttpException(message: String) : Exception(message)
