package de.jaahu.mail.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64

/** Lädt Bilder aus Mails (https oder data:) mit kleinem Zwischenspeicher im Arbeitsspeicher. */
object ImageFetcher {

    private const val MAX_BYTES = 8 * 1024 * 1024
    private const val CACHE_ENTRIES = 40

    private val cache = object : LinkedHashMap<String, ByteArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray>?): Boolean = size > CACHE_ENTRIES
    }

    suspend fun load(url: String): ByteArray? {
        synchronized(cache) { cache[url] }?.let { return it }
        val bytes = withContext(Dispatchers.IO) { runCatching { fetch(url) }.getOrNull() } ?: return null
        synchronized(cache) { cache[url] = bytes }
        return bytes
    }

    private fun fetch(url: String): ByteArray? {
        if (url.startsWith("data:", ignoreCase = true)) {
            val comma = url.indexOf(',')
            if (comma < 0 || !url.substring(0, comma).contains(";base64", ignoreCase = true)) return null
            return Base64.getMimeDecoder().decode(url.substring(comma + 1))
        }
        var current = url.replace("&amp;", "&")
        if (current.startsWith("//")) current = "https:$current"
        repeat(5) {
            val conn = URL(current).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (JaaHu Mail)")
            conn.setRequestProperty("Accept", "image/*")
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location") ?: return null
                conn.disconnect()
                current = URL(URL(current), next).toString()
                return@repeat
            }
            if (code !in 200..299) {
                conn.disconnect()
                return null
            }
            return conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }.also { conn.disconnect() }
        }
        return null
    }
}
