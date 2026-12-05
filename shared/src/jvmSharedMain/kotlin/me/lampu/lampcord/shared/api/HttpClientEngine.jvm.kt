package me.lampu.lampcord.shared.api

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import me.lampu.lampcord.shared.settings.Settings
import java.net.InetSocketAddress
import java.net.Proxy

actual fun httpClientEngine(): HttpClientEngine = OkHttp.create {
    val proxyUrl = Settings.shared.httpProxyUrl.ifBlank {
        System.getenv("HTTPS_PROXY")
            ?: System.getenv("https_proxy")
            ?: System.getenv("ALL_PROXY")
            ?: System.getenv("all_proxy")
            ?: System.getenv("HTTP_PROXY")
            ?: System.getenv("http_proxy")
            ?: System.getProperty("https.proxyHost")?.let { host ->
                val port = System.getProperty("https.proxyPort") ?: "8080"
                "http://$host:$port"
            }
            ?: ""
    }
    if (proxyUrl.isNotBlank()) {
        try {
            val formattedUrl = if (!proxyUrl.startsWith("http://") && !proxyUrl.startsWith("https://")) {
                "http://$proxyUrl"
            } else proxyUrl
            val url = io.ktor.http.Url(formattedUrl)
            config {
                proxy(Proxy(Proxy.Type.HTTP, InetSocketAddress(url.host, url.port)))
            }
        } catch (_: Exception) {}
    }
}
