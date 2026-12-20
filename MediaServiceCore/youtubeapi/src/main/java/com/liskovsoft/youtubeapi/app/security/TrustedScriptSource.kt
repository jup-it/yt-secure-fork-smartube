package com.liskovsoft.youtubeapi.app.security

import com.liskovsoft.sharedutils.okhttp.OkHttpManager
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.IOException

/** Network boundary for remotely supplied JavaScript that runs in a dedicated runtime. */
internal object TrustedScriptSource {
    const val MAX_PLAYER_BYTES = 16L * 1024 * 1024
    private val playerHosts = setOf("www.youtube.com", "youtube.com", "m.youtube.com")

    fun requirePlayerUrl(value: String): HttpUrl {
        val url = requireHttps(value, playerHosts)
        require(url.encodedPath.startsWith("/s/player/") && url.encodedPath.endsWith(".js")) {
            "Unexpected YouTube player script path"
        }
        return url
    }

    fun requireHttps(value: String, hosts: Set<String>): HttpUrl {
        val url = value.toHttpUrlOrNull() ?: throw IllegalArgumentException("Invalid script URL")
        require(url.isHttps && url.port == 443 && url.host in hosts &&
                url.encodedUsername.isEmpty() && url.encodedPassword.isEmpty() && url.fragment == null) {
            "Untrusted script origin"
        }
        return url
    }

    fun download(url: HttpUrl, maxBytes: Long): String =
        requestText(Request.Builder().url(url).build(), maxBytes)

    fun requestText(request: Request, maxBytes: Long): String {
        // Disallow redirects of executable content, including HTTPS redirects to another origin.
        val client = OkHttpManager.instance().client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Script download failed: HTTP ${response.code}")
            val body = response.body ?: throw IOException("Empty script response")
            if (body.contentLength() > maxBytes || body.source().request(maxBytes + 1)) {
                throw IOException("Script exceeds size limit")
            }
            body.string().also { if (it.isBlank()) throw IOException("Empty script response") }
        }
    }
}
