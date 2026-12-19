package com.liskovsoft.sharedutils.helpers

import java.net.HttpURLConnection
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object NetworkHelpers {
    @JvmStatic
    fun getHttpsURLConnection(url: URL): HttpURLConnection = verifiedConnection(url)

    @JvmStatic
    fun getDohURLConnection(url: URL): HttpURLConnection = verifiedConnection(url)

    private fun verifiedConnection(url: URL): HttpsURLConnection {
        require(url.protocol.equals("https", ignoreCase = true))
        // Keep the original hostname so Android verifies the server certificate.
        return url.openConnection() as HttpsURLConnection
    }
}
