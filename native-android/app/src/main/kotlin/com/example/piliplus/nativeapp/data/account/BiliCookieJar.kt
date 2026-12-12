package com.example.piliplus.nativeapp.data.account

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray

/**
 * Persistent Bilibili cookie jar. Cookie values are encrypted at rest by Keystore.
 */
class BiliCookieJar(private val store: SecureCookieStore) : CookieJar {
    private val lock = Any()
    private val cookieUrl = "https://www.bilibili.com/".toHttpUrl()
    private val cookies = LinkedHashMap<String, Cookie>()

    init {
        restore()
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        synchronized(lock) {
            cookies.forEach { cookie ->
                val key = key(cookie)
                if (cookie.expiresAt <= System.currentTimeMillis()) {
                    this.cookies.remove(key)
                } else {
                    this.cookies[key] = cookie
                }
            }
            persist()
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val iterator = cookies.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.expiresAt <= now) iterator.remove()
        }
        persist()
        cookies.values.filter { it.matches(url) }
    }

    fun importCookieHeader(header: String) {
        val parsed = header.split(';')
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val name = part.substring(0, separator).trim()
                val value = part.substring(separator + 1).trim()
                if (name.isBlank() || value.isBlank()) return@mapNotNull null
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain("bilibili.com")
                    .path("/")
                    .apply { if (name == "SESSDATA" || name == "bili_jct") secure() }
                    .build()
            }
        synchronized(lock) {
            parsed.forEach { cookies[key(it)] = it }
            persist()
        }
    }

    fun hasLoginCookies(): Boolean = synchronized(lock) {
        cookies.values.any { it.name == "SESSDATA" && it.value.isNotBlank() } &&
            cookies.values.any { it.name == "DedeUserID" && it.value.isNotBlank() }
    }

    fun csrf(): String? = synchronized(lock) {
        cookies.values.firstOrNull { it.name == "bili_jct" }?.value
    }

    fun clear() = synchronized(lock) {
        cookies.clear()
        store.clear()
    }

    private fun restore() {
        val raw = store.read() ?: return
        try {
            val array = JSONArray(raw)
            for (index in 0 until array.length()) {
                val serialized = array.optString(index)
                Cookie.parse(cookieUrl, serialized)?.let { cookies[key(it)] = it }
            }
        } catch (_: Exception) {
            store.clear()
        }
    }

    private fun persist() {
        val array = JSONArray()
        cookies.values.forEach { array.put(it.toString()) }
        store.write(array.toString())
    }

    private fun key(cookie: Cookie) = "${cookie.name}|\u0000${cookie.domain}|\u0000${cookie.path}"
}
