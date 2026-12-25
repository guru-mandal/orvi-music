package com.dotwave.music.utils

import android.util.Log
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Shared HTTP/2 client with Cloudflare (1.1.1.1) + Google (8.8.8.8) DNS-over-HTTPS (DoH)
 * to bypass ISP DNS blocks on streaming/scraper domains and cut connection latency.
 */
object NetClient {

    private const val TAG = "NetClient"
    const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private data class DnsEntry(val addrs: List<InetAddress>, val expiresAtMs: Long)
    private val dnsCache = ConcurrentHashMap<String, DnsEntry>()
    private val prewarmPool: ExecutorService = Executors.newFixedThreadPool(2)

    private val dohTriggerHosts = listOf(
        "music.youtube.com", "youtube.com", "googlevideo.com",
        "jiosaavn.com", "saavncdn.com",
        "itunes.apple.com", "api.audius.co",
        "lrclib.net", "lyrics-api.boidu.dev", "sponsor.ajay.app",
        "open.spotify.com", "en.wikipedia.org"
    )

    // Bootstrap HTTP client (no custom DNS so DoH endpoints 1.1.1.1 / 8.8.8.8 never recurse)
    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(4000, TimeUnit.MILLISECONDS)
            .build()
    }

    val dns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val host = hostname.lowercase().trim()
            if (host.isBlank()) throw UnknownHostException("Empty host")

            // Direct IP literal check
            if (Regex("""^\d{1,3}(?:\.\d{1,3}){3}$""").matches(host)) {
                return listOf(InetAddress.getByName(host))
            }

            val now = System.currentTimeMillis()
            dnsCache[host]?.let { cached ->
                if (now < cached.expiresAtMs && cached.addrs.isNotEmpty()) {
                    return cached.addrs
                }
            }

            val preferDoh = dohTriggerHosts.any { host.contains(it) }
            if (preferDoh) {
                val dohAddrs = resolveViaDoh(host)
                if (dohAddrs.isNotEmpty()) {
                    dnsCache[host] = DnsEntry(dohAddrs, now + 15 * 60 * 1000L)
                    return dohAddrs
                }
            }

            val sysAddrs = runCatching { Dns.SYSTEM.lookup(host) }
                .getOrNull()
                ?.filterNot { it.isLoopbackAddress || it.isAnyLocalAddress }
                .orEmpty()
            if (sysAddrs.isNotEmpty()) {
                dnsCache[host] = DnsEntry(sysAddrs, now + 10 * 60 * 1000L)
                return sysAddrs
            }

            // System DNS failed / poisoned -> fallback to DoH
            val fallbackDoh = resolveViaDoh(host)
            if (fallbackDoh.isNotEmpty()) {
                dnsCache[host] = DnsEntry(fallbackDoh, now + 15 * 60 * 1000L)
                return fallbackDoh
            }

            throw UnknownHostException("Unable to resolve $hostname via system or DoH")
        }
    }

    private fun resolveViaDoh(hostname: String): List<InetAddress> {
        val endpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://8.8.8.8/resolve?name=$hostname&type=A",
            "https://1.0.0.1/dns-query?name=$hostname&type=A"
        )
        for (url in endpoints) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/dns-json")
                    .header("User-Agent", CHROME_UA)
                    .build()
                dohBootstrapClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val body = resp.body?.string().orEmpty()
                    if (body.isBlank()) continue
                    val ans = JSONObject(body).optJSONArray("Answer") ?: continue
                    val ips = mutableListOf<InetAddress>()
                    for (i in 0 until ans.length()) {
                        val rec = ans.optJSONObject(i) ?: continue
                        if (rec.optInt("type", 0) != 1) continue
                        val ip = rec.optString("data", "").trim()
                        if (ip.isBlank() || ip == "0.0.0.0" || ip == "127.0.0.1") continue
                        runCatching { InetAddress.getByName(ip) }.getOrNull()?.let { ips.add(it) }
                    }
                    if (ips.isNotEmpty()) return ips
                }
            } catch (e: Exception) {
                Log.d(TAG, "DoH $url failed for $hostname: ${e.message}")
            }
        }
        return emptyList()
    }

    private val sharedPool = ConnectionPool(20, 5, TimeUnit.MINUTES)

    private val audioDispatcher = okhttp3.Dispatcher().apply {
        maxRequests = 32
        maxRequestsPerHost = 12
    }

    /**
     * Dedicated low-contention HTTP client reserved for live music streaming so background
     * video, artwork, and API calls never starve audio chunks on the same CDN host.
     */
    val audioStreamClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .dispatcher(audioDispatcher)
            .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .connectionPool(sharedPool)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val noRedirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    val imageClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .connectionPool(sharedPool)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    val videoClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .connectionPool(sharedPool)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val fastHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(dns)
            .connectionPool(sharedPool)
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(4500, TimeUnit.MILLISECONDS)
            .writeTimeout(4000, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun getTextFast(urlStr: String, referer: String = "", extraHeaders: Map<String, String> = emptyMap()): String? {
        return try {
            val rb = Request.Builder()
                .url(urlStr)
                .header("User-Agent", CHROME_UA)
                .header("Accept", "application/json, text/html, */*")
                .header("Accept-Language", "en-US,en;q=0.9")
            if (referer.isNotBlank()) rb.header("Referer", referer)
            extraHeaders.forEach { (k, v) -> rb.header(k, v) }
            fastHttpClient.newCall(rb.build()).execute().use { resp ->
                if (resp.code in 200..299) resp.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun prewarmDomains() {
        val coreHosts = listOf(
            "music.youtube.com", "c.saavncdn.com", "aac.saavncdn.com",
            "itunes.apple.com", "api.audius.co", "lrclib.net",
            "lyrics-api.boidu.dev", "sponsor.ajay.app"
        )
        for (h in coreHosts) {
            prewarmPool.submit {
                runCatching { dns.lookup(h) }
            }
        }
    }

    fun resolveFinalOrigin(urlStr: String): String? {
        return try {
            val req = Request.Builder()
                .url(urlStr)
                .header("User-Agent", CHROME_UA)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val finalUrl = resp.request.url
                "${finalUrl.scheme}://${finalUrl.host}"
            }
        } catch (_: Exception) {
            null
        }
    }

    fun getText(urlStr: String, referer: String = "", extraHeaders: Map<String, String> = emptyMap()): String? {
        for (attempt in 0..1) {
            try {
                val rb = Request.Builder()
                    .url(urlStr)
                    .header("User-Agent", CHROME_UA)
                    .header("Accept", "application/json, text/html, */*")
                    .header("Accept-Language", "en-US,en;q=0.9")
                if (urlStr.contains("wefeed-h5api-bff", true)) {
                    rb.header("X-Client-Info", """{"timezone":"Asia/Calcutta"}""")
                }
                if (referer.isNotBlank()) rb.header("Referer", referer)
                extraHeaders.forEach { (k, v) -> rb.header(k, v) }

                httpClient.newCall(rb.build()).execute().use { resp ->
                    val code = resp.code
                    if (code in 200..299) {
                        return resp.body?.string()
                    }
                    if (code in 400..499) return null
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    fun getBytes(urlStr: String, headers: Map<String, String> = emptyMap()): ByteArray? {
        return try {
            val rb = Request.Builder().url(urlStr)
            headers.forEach { (k, v) -> rb.header(k, v) }
            httpClient.newCall(rb.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.bytes() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun postEmptyText(urlStr: String, referer: String = "", csrfToken: String = ""): String? {
        return try {
            val rb = Request.Builder()
                .url(urlStr)
                .post(ByteArray(0).toRequestBody(null))
                .header("User-Agent", CHROME_UA)
            if (referer.isNotBlank()) rb.header("Referer", referer)
            if (csrfToken.isNotBlank()) rb.header("X-CSRF-TOKEN", csrfToken)
            httpClient.newCall(rb.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Primes DNS, TLS handshake & first 64KB chunk so PlayerActivity starts immediately on Watch tap.
     * Skips single-connection googleusercontent CDN to avoid HTTP 429.
     */
    fun prewarmStreamHead(urlStr: String, referer: String = "") {
        val clean = urlStr.trim()
        if (!clean.startsWith("http", true)) return
        if (clean.contains("googleusercontent.com", true) || clean.contains("r2.cloudflarestorage.com", true)) return
        prewarmPool.submit {
            runCatching {
                val rb = Request.Builder()
                    .url(clean)
                    .header("User-Agent", CHROME_UA)
                    .header("Range", "bytes=0-65535")
                if (referer.startsWith("http", true) &&
                    !clean.contains("r2.cloudflarestorage.com", true) &&
                    !clean.contains("pixeldrain", true)
                ) {
                    rb.header("Referer", referer)
                }
                httpClient.newCall(rb.build()).execute().use { resp ->
                    resp.body?.byteStream()?.use { stream ->
                        val buf = ByteArray(4096)
                        stream.read(buf)
                    }
                }
            }
        }
    }
}
