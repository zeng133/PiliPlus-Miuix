package com.example.piliplus.nativeapp.data.account

import okhttp3.Cookie
import java.util.UUID
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject

private const val PILIPLUS_AURORA_KEY = "ad1va46a7lza"

/**
 * Persistent Bilibili cookie jar. Cookie values are encrypted at rest by Keystore.
 */
class BiliCookieJar(private val store: SecureCookieStore) : CookieJar {
    private val lock = Any()
    private val cookieUrl = "https://www.bilibili.com/".toHttpUrl()
    private val cookies = LinkedHashMap<String, Cookie>()

    init {
        restore()
        ensureBuvid3()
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
        removeExpiredCookies()
        persist()
        matchingCookies(url)
    }

    /**
     * Accepts PiliPlus cookie JSON (name -> value), a LoginAccount JSON
     * containing a "cookies" object, or the traditional HTTP Cookie header.
     */
    fun importCookieHeader(input: String) {
        val trimmed = input.trim()
        val jsonCookies = parsePiliPlusCookieJson(trimmed)
        val values = jsonCookies ?: trimmed
            .removePrefix("Cookie:")
            .split(';')
            .mapNotNull { part ->
                val separator = part.indexOf('=')
                if (separator <= 0) return@mapNotNull null
                val name = part.substring(0, separator).trim()
                val value = part.substring(separator + 1).trim()
                if (name.isBlank() || value.isBlank()) null else name to value
            }.toMap()

        val parsed = values.mapNotNull { (name, value) ->
            if (name.isBlank() || value.isBlank()) return@mapNotNull null
            runCatching {
                Cookie.Builder()
                    .name(name)
                    .value(value)
                    .domain("bilibili.com")
                    .path("/")
                    .apply { if (name == "SESSDATA" || name == "bili_jct") secure() }
                    .build()
            }.getOrNull()
        }
        require(parsed.any { it.name == "SESSDATA" } &&
            parsed.any { it.name == "DedeUserID" }) {
            "未找到有效的 SESSDATA 和 DedeUserID，请检查 PiliPlus Cookie 数据"
        }
        synchronized(lock) {
            parsed.forEach { cookies[key(it)] = it }
            persist()
        }
    }

    private fun parsePiliPlusCookieJson(input: String): Map<String, String>? {
        if (!input.startsWith("{")) return null
        return runCatching {
            val root = JSONObject(input)
            val cookieArray = root.optJSONArray("cookies")
                ?: root.optJSONObject("cookie_info")?.optJSONArray("cookies")
            if (cookieArray != null) {
                return@runCatching buildMap {
                    for (index in 0 until cookieArray.length()) {
                        val item = cookieArray.optJSONObject(index) ?: continue
                        val name = item.optString("name")
                        val value = item.optString("value")
                        if (name.isNotBlank() && value.isNotBlank()) put(name, value)
                    }
                }.takeIf { it.isNotEmpty() }
            }
            val cookieObject = when {
                root.optJSONObject("cookies") != null -> root.getJSONObject("cookies")
                root.keys().asSequence().any { key ->
                    root.optJSONObject(key)?.optJSONObject("cookies") != null
                } -> {
                    val accountKey = root.keys().asSequence().first { key ->
                        root.optJSONObject(key)?.optJSONObject("cookies") != null
                    }
                    root.getJSONObject(accountKey).getJSONObject("cookies")
                }
                else -> root
            }
            buildMap {
                val keys = cookieObject.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = cookieObject.opt(key)
                    if (value is String && value.isNotBlank()) put(key, value)
                }
            }.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    /**
     * Keep persisted account cookies separate from cookies eligible for a URL.
     * Original PiliPlus stores cookies inside a per-account domainCookies map.
     */
    fun storedCookieNames(): Set<String> = synchronized(lock) {
        removeExpiredCookies()
        cookies.values.map { it.name }.toSet()
    }

    fun hasLoginCookies(): Boolean = synchronized(lock) {
        cookies.values.any { it.name == "SESSDATA" && it.value.isNotBlank() } &&
            cookies.values.any { it.name == "DedeUserID" && it.value.isNotBlank() }
    }

    fun csrf(): String? = synchronized(lock) {
        cookies.values.firstOrNull { it.name == "bili_jct" }?.value
    }

    fun loginMid(): Long? = synchronized(lock) {
        cookies.values.firstOrNull { it.name == "DedeUserID" }?.value?.toLongOrNull()
    }

    /** The same account headers injected by PiliPlus's Dio AccountManager. */
    fun piliPlusAccountHeaders(mid: Long): Map<String, String> {
        val accountMid = synchronized(lock) {
            cookies.values.firstOrNull { it.name == "DedeUserID" }?.value
        }.orEmpty().ifBlank { mid.toString() }
        val auroraEid = accountMid.toByteArray(Charsets.US_ASCII).mapIndexed { index, byte ->
            (byte.toInt() xor PILIPLUS_AURORA_KEY[index % PILIPLUS_AURORA_KEY.length].code).toByte()
        }.toByteArray().let { bytes ->
            android.util.Base64.encodeToString(
                bytes,
                android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING,
            )
        }
        return mapOf(
            "env" to "prod",
            "app-key" to "android64",
            "x-bili-aurora-zone" to "sh001",
            "x-bili-mid" to accountMid,
            "x-bili-aurora-eid" to auroraEid,
            "User-Agent" to "Dart/3.6 (dart:io)",
        )
    }

    /** The exact Cookie header that can be sent to this URL. */
    fun cookieHeaderFor(url: HttpUrl): String = synchronized(lock) {
        removeExpiredCookies()
        matchingCookies(url).joinToString("; ") { it.name + "=" + it.value }
    }

    /** Names only; never expose cookie values in diagnostics or UI. */
    fun cookieNamesForBilibili(): Set<String> = synchronized(lock) {
        removeExpiredCookies()
        matchingCookies("https://api.bilibili.com/".toHttpUrl())
            .map { it.name }
            .toSet()
    }

    private fun removeExpiredCookies() {
        val iterator = cookies.iterator()
        while (iterator.hasNext()) {
            if (iterator.next().value.expiresAt <= System.currentTimeMillis()) iterator.remove()
        }
    }

    /**
     * Apply the same RFC domain, path, secure and expiry checks for both
     * diagnostics and the explicit Cookie header sent by BiliApiClient.
     */
    private fun matchingCookies(url: HttpUrl): List<Cookie> =
        cookies.values.filter { cookie ->
            val domain = cookie.domain
            val hostMatches = if (cookie.hostOnly) {
                url.host.equals(domain, ignoreCase = true)
            } else {
                url.host.equals(domain, ignoreCase = true) ||
                    url.host.endsWith("." + domain, ignoreCase = true)
            }
            val cookiePath = cookie.path
            val requestPath = url.encodedPath
            val pathMatches = requestPath == cookiePath ||
                (requestPath.startsWith(cookiePath) &&
                    (cookiePath.endsWith("/") || requestPath.getOrNull(cookiePath.length) == '/'))
            hostMatches && pathMatches && (!cookie.secure || url.isHttps) &&
                cookie.expiresAt > System.currentTimeMillis()
        }

    fun clear() = synchronized(lock) {
        cookies.clear()
        store.clear()
    }

    /** PiliPlus adds buvid3 to every logged-in account cookie jar. */
    private fun ensureBuvid3() = synchronized(lock) {
        if (cookies.values.none { it.name == "buvid3" }) {
            val suffix = (0 until 100000).random().toString().padStart(5, '0')
            val value = UUID.randomUUID().toString().replace("-", "").uppercase() + suffix + "infoc"
            val cookie = Cookie.Builder()
                .name("buvid3")
                .value(value)
                .domain("bilibili.com")
                .path("/")
                .build()
            cookies[key(cookie)] = cookie
            persist()
        }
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
