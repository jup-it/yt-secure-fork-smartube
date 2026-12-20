package com.liskovsoft.youtubeapi.app.nsigsolver.common

import com.liskovsoft.sharedutils.okhttp.OkHttpManager
import com.liskovsoft.youtubeapi.app.security.TrustedScriptSource
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.InfoExtractorError
import kotlinx.coroutines.delay
import okhttp3.Request

internal abstract class InfoExtractor {
    suspend fun downloadWebpage(url: String, tries: Int = 1, timeoutMs: Long = 1_000, errorMsg: String? = null, trustedPlayer: Boolean = false): String {
        var tryCount = 0

        while (true) {
            try {
                if (trustedPlayer) {
                    return TrustedScriptSource.download(TrustedScriptSource.requirePlayerUrl(url), TrustedScriptSource.MAX_PLAYER_BYTES)
                }
                val request = Request.Builder().url(url).build()
                val content = OkHttpManager.instance().client.newCall(request).execute().use {
                    if (!it.isSuccessful) throw InfoExtractorError(formatError(errorMsg, "Unexpected code $it"))
                    it.body?.string()
                }
                return content ?: throw InfoExtractorError(formatError(errorMsg, "Empty content received for the $url"))
            } catch (e: Exception) {
                tryCount++
                if (tryCount >= tries)
                    throw InfoExtractorError(formatError(errorMsg, "Can't load the $url"), e)
                if (timeoutMs > 0)
                    delay(timeoutMs)
            }
        }
    }
}