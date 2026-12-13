package com.example.piliplus.nativeapp.data.remote

import com.example.piliplus.nativeapp.data.account.BiliCookieJar
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.Continuation

/**
 * Shared HTTP client for Bilibili APIs.
 *
 * Relation pages use the cancellable suspend API so a route change or refresh
 * actually cancels the underlying OkHttp call instead of only cancelling the
 * coroutine waiting on execute().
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
            .callTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .apply { if (jar != null) cookieJar(jar) }
            .build()

    private fun buildRequest(
        url: String,
        referer: String,
        extraHeaders: Map<String, String>,
    ): Request {
        val target = url.toHttpUrl()
        val activeJar = cookieJar
        val builder = Request.Builder()
            .url(target)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Referer", referer)

        // Match PiliPlus AccountManager: signed-in API requests carry both
        // account identity headers and the CookieJar-managed Cookie header.
        if (target.host.equals("api.bilibili.com", ignoreCase = true) &&
            activeJar?.hasLoginCookies() == true
        ) {
            activeJar.piliPlusAccountHeaders(activeJar.loginMid() ?: 0L)
                .forEach { (name, value) -> builder.header(name, value) }
        }

        // OkHttp's CookieJar is the single source of truth for transmitted cookies.
        extraHeaders.forEach { (name, value) ->
            if (!name.equals("Cookie", ignoreCase = true)) {
                builder.header(name, value)
            }
        }
        return builder.get().build()
    }

    private fun readResponse(response: Response): String {
        if (!response.isSuccessful) {
            val responseBody = response.body?.string().orEmpty().take(600)
            throw BiliHttpException(
                "HTTP ${response.code} ${response.message}: ${responseBody.ifBlank { "服务器未返回错误详情" }}",
            )
        }
        return response.body?.string()
            ?: throw BiliHttpException("服务器返回空响应")
    }

    /** Blocking API retained for existing non-relation repository callers. */
    fun get(
        url: String,
        referer: String = "https://www.bilibili.com/",
        extraHeaders: Map<String, String> = emptyMap(),
    ): String {
        val request = buildRequest(url, referer, extraHeaders)
        return client.newCall(request).execute().use(::readResponse)
    }

    /**
     * Cancellable API for relation screens. Cancellation propagates to OkHttp,
     * releasing the in-flight call when the screen refreshes or leaves.
     */
    suspend fun getSuspending(
        url: String,
        referer: String = "https://www.bilibili.com/",
        extraHeaders: Map<String, String> = emptyMap(),
    ): String = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(buildRequest(url, referer, extraHeaders))
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, error: IOException) {
                continuation.resumeWith(Result.failure(error))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use {
                    continuation.resumeWith(runCatching { readResponse(it) })
                }
            }
        })
    }

    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
}

class BiliHttpException(message: String) : Exception(message)
