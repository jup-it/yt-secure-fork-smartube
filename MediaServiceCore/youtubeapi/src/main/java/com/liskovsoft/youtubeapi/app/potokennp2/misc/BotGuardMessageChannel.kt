package com.liskovsoft.youtubeapi.app.potokennp2.misc

import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import android.webkit.WebView
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicBoolean

/** A typed message channel to the local BotGuard page. No Java object is injected into JavaScript. */
internal class BotGuardMessageChannel(
    private val view: WebView,
    private val onStart: () -> Unit,
    private val onInitError: (String) -> Unit,
    private val onResponse: (String) -> Unit,
    private val onReady: (Long) -> Unit,
    private val onTokenError: (String, String) -> Unit,
    private val onToken: (String, String) -> Unit
) : AutoCloseable {
    private enum class State { INITIAL, WAITING_RESPONSE, WAITING_READY, READY }
    private var state = State.INITIAL
    private val opened = AtomicBoolean()
    private val closed = AtomicBoolean()
    private val worker = HandlerThread("botguard-messages").apply { start() }
    private val handler = Handler(worker.looper)
    private val pending = mutableMapOf<String, Int>()
    private var port: WebMessagePort? = null

    fun connect() {
        if (Build.VERSION.SDK_INT < 23) { onInitError("BotGuard requires Android 6 or later"); return }
        if (closed.get() || !opened.compareAndSet(false, true)) return
        val ports = view.createWebMessageChannel()
        port = ports[0]
        ports[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
            override fun onMessage(port: WebMessagePort, message: WebMessage) {
                if (closed.get()) return
                val data = message.data ?: return
                if (data.length > 4 * 1024 * 1024) return
                try { dispatch(JSONArray(data)) } catch (_: Exception) { onInitError("Invalid BotGuard message") }
            }
        }, handler)
        view.postWebMessage(WebMessage("yt-secure-botguard-port", arrayOf(ports[1])), Uri.parse("https://www.youtube.com"))
    }

    fun expectToken(identifier: String) {
        require(identifier.length in 1..4096)
        synchronized(pending) { pending[identifier] = (pending[identifier] ?: 0) + 1 }
    }

    private fun consumeToken(identifier: String): Boolean = synchronized(pending) {
        val count = pending[identifier] ?: return@synchronized false
        if (count == 1) pending.remove(identifier) else pending[identifier] = count - 1
        true
    }

    private fun dispatch(message: JSONArray) {
        when (message.optString(0)) {
            "start" -> if (state == State.INITIAL && message.length() == 1) {
                state = State.WAITING_RESPONSE
                onStart()
            }
            "response" -> if (state == State.WAITING_RESPONSE && message.length() == 2) {
                val data = message.opt(1) as? String ?: return
                if (data.isBlank() || data.length > 4 * 1024 * 1024) return
                state = State.WAITING_READY
                onResponse(data)
            }
            "ready" -> if (state == State.WAITING_READY && message.length() == 2) {
                val seconds = (message.opt(1) as? Number)?.toLong() ?: return
                if (seconds !in 0..604800) return
                state = State.READY
                onReady(seconds)
            }
            "initError" -> if (state != State.INITIAL && message.length() == 2) {
                onInitError((message.opt(1) as? String)?.take(4096) ?: return)
            }
            "token", "tokenError" -> if (state == State.READY && message.length() == 3) {
                val identifier = message.opt(1) as? String ?: return
                val data = message.opt(2) as? String ?: return
                if (identifier.length > 4096 || data.length > 65536 || !consumeToken(identifier)) return
                if (message.optString(0) == "token") onToken(identifier, data)
                else onTokenError(identifier, data.take(4096))
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runOnMainThread {
            if (Build.VERSION.SDK_INT >= 23) runCatching { port?.close() }
            port = null
        }
        synchronized(pending) { pending.clear() }
        worker.quitSafely()
    }
}
