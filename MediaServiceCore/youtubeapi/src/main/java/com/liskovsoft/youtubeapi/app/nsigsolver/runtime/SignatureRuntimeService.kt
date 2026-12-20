package com.liskovsoft.youtubeapi.app.nsigsolver.runtime

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import com.eclipsesource.v8.V8
import java.io.IOException

internal object SignatureRuntimeProtocol {
    const val PREPARE = 1
    const val LOAD = 2
    const val SOLVE = 3
    const val OK = 0
    const val ERROR = -1
    const val INPUT = "input"
    const val OUTPUT = "output"
    const val MAX_BYTES = 16 * 1024 * 1024
}

/** Executes player code in an isolated Android process without application permissions or Java callbacks. */
class SignatureRuntimeService : Service() {
    private lateinit var worker: HandlerThread
    private lateinit var handler: Handler
    private lateinit var messenger: Messenger
    private var runtime: V8? = null

    override fun onCreate() {
        super.onCreate()
        worker = HandlerThread("signature-runtime").apply { start() }
        handler = Handler(worker.looper) { message -> execute(message); true }
        messenger = Messenger(handler)
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onDestroy() {
        handler.post {
            runtime?.release(false)
            runtime = null
            worker.quitSafely()
        }
        super.onDestroy()
    }

    private fun execute(message: Message) {
        val input = message.data.getParcelable<ParcelFileDescriptor>(SignatureRuntimeProtocol.INPUT)
        val output = message.data.getParcelable<ParcelFileDescriptor>(SignatureRuntimeProtocol.OUTPUT)
        var status = SignatureRuntimeProtocol.ERROR
        try {
            requireNotNull(input)
            requireNotNull(output)
            val source = ParcelFileDescriptor.AutoCloseInputStream(input).use { stream ->
                val length = input.statSize
                require(length in 1..SignatureRuntimeProtocol.MAX_BYTES.toLong())
                val bytes = ByteArray(length.toInt())
                java.io.DataInputStream(stream).readFully(bytes)
                String(bytes, Charsets.UTF_8)
            }
            val reply = when (message.what) {
                SignatureRuntimeProtocol.PREPARE -> withValue("playerSource", source, "jsc(playerSource)")
                SignatureRuntimeProtocol.LOAD -> {
                    // Only the isolated process compiles the prepared solver. No native callbacks are registered.
                    val engine = engine()
                    engine.add("preparedPlayer", source)
                    try {
                        engine.executeVoidScript("var webSolverFactory = new Function('_result', preparedPlayer);\n$SOLVE_SCRIPT")
                    } finally { engine.addUndefined("preparedPlayer") }
                    "loaded"
                }
                SignatureRuntimeProtocol.SOLVE -> withValue("challengeRequests", source,
                    "JSON.stringify(webSolveLoaded(JSON.parse(challengeRequests)))")
                else -> throw IOException("Unknown solver operation")
            }
            val bytes = reply.toByteArray(Charsets.UTF_8)
            require(bytes.size <= SignatureRuntimeProtocol.MAX_BYTES)
            ParcelFileDescriptor.AutoCloseOutputStream(output).use { it.write(bytes) }
            status = SignatureRuntimeProtocol.OK
        } catch (_: Exception) {
            // Do not propagate executable content or exception data across the process boundary.
        } finally {
            runCatching { input?.close() }
            runCatching { output?.close() }
            runCatching { message.replyTo?.send(Message.obtain(null, status)) }
        }
    }

    private fun withValue(name: String, value: String, script: String): String {
        val engine = engine()
        engine.add(name, value)
        try {
            return engine.executeStringScript(script) ?: throw IOException("Empty solver output")
        } finally { engine.addUndefined(name) }
    }

    private fun engine(): V8 {
        runtime?.let { return it }
        val created = V8.createV8Runtime()
        try {
            for (asset in listOf("polyfill.js", "meriyah-6.1.4.min.js", "astring-1.9.0.min.js", "yt.solver.core.js")) {
                val script = assets.open("nsigsolver/$asset").bufferedReader().use { it.readText() }
                created.executeVoidScript(script)
            }
            runtime = created
            return created
        } catch (e: Exception) {
            created.release(false)
            throw e
        }
    }

    companion object {
        private const val SOLVE_SCRIPT = """
            var webSolveLoaded = function (requests) {
                var solvers = Object.seal({ n: null, sig: null });
                webSolverFactory(solvers);
                var responses = requests.map(function (request) {
                    if (request.type !== 'n' && request.type !== 'sig') {
                        return { type: 'error', error: 'Unknown request type' };
                    }
                    var solver = solvers[request.type];
                    if (typeof solver !== 'function') {
                        return { type: 'error', error: 'Failed to extract solver' };
                    }
                    try {
                        var data = Object.create(null);
                        for (var i = 0; i < request.challenges.length; i++) {
                            data[request.challenges[i]] = solver(request.challenges[i]);
                        }
                        return { type: 'result', data: data };
                    } catch (error) {
                        return { type: 'error', error: 'Player solver failed' };
                    }
                });
                return { type: 'result', responses: responses };
            };
        """
    }
}
