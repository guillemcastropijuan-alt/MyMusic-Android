package com.guillem.mymusic.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Peticiones a internet (solo cuando tú lo pides) */
object Net {
    data class Response(val code: Int, val body: ByteArray?)

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    suspend fun get(url: String, timeoutMs: Int = 15000, userAgent: String? = null): Response = withContext(Dispatchers.IO) {
        try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = timeoutMs
            c.readTimeout = timeoutMs
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", userAgent ?: "MyMusic/1.0 (Android; app personal)")
            val code = c.responseCode
            val body = if (code in 200..299) c.inputStream.use { it.readBytes() } else null
            c.disconnect()
            Response(code, body)
        } catch (_: Exception) {
            Response(0, null)
        }
    }

    suspend fun text(url: String): String? {
        val r = get(url)
        return if (r.code == 200) r.body?.toString(Charsets.UTF_8) else null
    }
}
