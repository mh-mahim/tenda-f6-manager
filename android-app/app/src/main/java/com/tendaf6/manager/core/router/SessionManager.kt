package com.tendaf6.manager.core.router

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * Simple persistent-in-memory CookieJar scoped per router host.
 * Ensures the app reuses a single ecos_pw session cookie instead of burning the 4-admin slot limit.
 */
class RouterCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val hostMap = store.getOrPut(url.host) { ConcurrentHashMap() }
        for (cookie in cookies) {
            if (cookie.expiresAt < System.currentTimeMillis()) {
                hostMap.remove(cookie.name)
            } else {
                hostMap[cookie.name] = cookie
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val hostMap = store[url.host] ?: return emptyList()
        val now = System.currentTimeMillis()
        hostMap.entries.removeIf { it.value.expiresAt < now }
        return hostMap.values.toList()
    }

    fun getCookieSummary(host: String): String {
        val cookies = store[host]?.values ?: return ""
        return cookies.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun clearHost(host: String) {
        store.remove(host)
    }

    fun clearAll() {
        store.clear()
    }
}

data class RouterCredentials(
    val host: String,
    val password: String,
    val requiresPassword: Boolean,
)

class SessionManager(
    val cookieJar: RouterCookieJar = RouterCookieJar(),
) {
    @Volatile
    var credentials: RouterCredentials? = null

    @Volatile
    var authBlockedReason: String? = null

    @Volatile
    var lastAuthenticatedAtMs: Long = 0L

    fun updateCredentials(creds: RouterCredentials) {
        val oldHost = credentials?.host
        if (oldHost != null && oldHost != creds.host) {
            cookieJar.clearHost(oldHost)
        }
        credentials = creds
        authBlockedReason = null
    }

    fun markAuthenticated() {
        authBlockedReason = null
        lastAuthenticatedAtMs = System.currentTimeMillis()
    }

    fun markAuthBlocked(reason: String) {
        authBlockedReason = reason
    }

    fun clearSession() {
        credentials?.host?.let { cookieJar.clearHost(it) }
        lastAuthenticatedAtMs = 0L
    }

    fun clearAll() {
        cookieJar.clearAll()
        credentials = null
        authBlockedReason = null
        lastAuthenticatedAtMs = 0L
    }
}
