package com.example.piliplus.nativeapp.data.account

import android.content.Context
import com.example.piliplus.nativeapp.data.remote.BiliApiClient
import okhttp3.CookieJar

/**
 * App-scoped account state. Importing a cookie only stores it; callers must
 * explicitly verify it against Bilibili before presenting the account as logged in.
 */
object BiliAccountManager {
    @Volatile private var initialized = false
    lateinit var cookieJar: BiliCookieJar
        private set

    @Synchronized
    fun initialize(context: Context) {
        if (initialized) return
        cookieJar = BiliCookieJar(SecureCookieStore(context.applicationContext))
        BiliApiClient.installCookieJar(cookieJar)
        initialized = true
    }

    fun importCookie(header: String) {
        check(initialized) { "账号模块尚未初始化" }
        cookieJar.importCookieHeader(header)
    }

    fun isLoggedIn(): Boolean = initialized && cookieJar.hasLoginCookies()

    fun logout() {
        if (initialized) cookieJar.clear()
    }
}
