package com.liskovsoft.youtubeapi.app.nsigsolver.runtime

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProviderError
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

/** Only typed solver operations and bounded file descriptors cross into the isolated process. */
internal class SignatureRuntimeClient(context: Context) : AutoCloseable {
    private val app = context.applicationContext
    private val replies = HandlerThread("signature-replies").apply { start() }
    private val handler = Handler(replies.looper)
    private val connected = CountDownLatch(1)
    @Volatile private var remote: Messenger? = null
    private var bound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            remote = binder?.let(::Messenger)
            connected.countDown()
        }
        override fun onServiceDisconnected(name: ComponentName?) { remote = null }
        override fun onBindingDied(name: ComponentName?) { remote = null; connected.countDown() }
        override fun onNullBinding(name: ComponentName?) { connected.countDown() }
    }

    init {
        try {
            if (Build.VERSION.SDK_INT < 29) throw JsChallengeProviderError("Isolated solver requires Android 10")
            val executor = Executor { command -> handler.post(command) }
            bound = app.bindService(Intent(app, SignatureRuntimeService::class.java),
                Context.BIND_AUTO_CREATE, executor, connection)
            if (!bound || !connected.await(10, TimeUnit.SECONDS) || remote == null) {
                throw JsChallengeProviderError("Could not start isolated player solver")
            }
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    fun prepare(source: String): String = request(SignatureRuntimeProtocol.PREPARE, source)
    fun load(prepared: String) { request(SignatureRuntimeProtocol.LOAD, prepared) }
    fun solve(requests: String): String = request(SignatureRuntimeProtocol.SOLVE, requests)

    private fun request(operation: Int, value: String): String {
        val service = remote ?: throw JsChallengeProviderError("Isolated player solver disconnected")
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size in 1..SignatureRuntimeProtocol.MAX_BYTES)
        val input = File.createTempFile("signature-input-", ".tmp", app.cacheDir)
        var output: File? = null
        try {
            val outputFile = File.createTempFile("signature-output-", ".tmp", app.cacheDir)
            output = outputFile
            input.writeBytes(bytes)
            val completed = CountDownLatch(1)
            var result = SignatureRuntimeProtocol.ERROR
            val callback = Messenger(Handler(replies.looper) { reply ->
                result = reply.what
                completed.countDown()
                true
            })
            ParcelFileDescriptor.open(outputFile, ParcelFileDescriptor.MODE_READ_ONLY).use { resultRead ->
                ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { read ->
                    ParcelFileDescriptor.open(outputFile, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE).use { write ->
                        // Open descriptors survive unlinking; no named solver files remain during IPC.
                        check(input.delete() && outputFile.delete()) { "Could not unlink solver files" }
                        val message = Message.obtain(null, operation)
                        message.replyTo = callback
                        message.data = Bundle().apply {
                            putParcelable(SignatureRuntimeProtocol.INPUT, read)
                            putParcelable(SignatureRuntimeProtocol.OUTPUT, write)
                        }
                        service.send(message)
                    }
                }
                if (!completed.await(30, TimeUnit.SECONDS) || result != SignatureRuntimeProtocol.OK) {
                    throw JsChallengeProviderError("Isolated player solver failed or timed out")
                }
                val size = resultRead.statSize
                require(size in 1..SignatureRuntimeProtocol.MAX_BYTES.toLong())
                // Use a duplicate because the surrounding use block owns resultRead.
                return ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(resultRead.fileDescriptor)).use {
                    val data = ByteArray(size.toInt())
                    java.io.DataInputStream(it).readFully(data)
                    String(data, Charsets.UTF_8)
                }
            }
        } finally {
            input.delete()
            output?.delete()
        }
    }

    override fun close() {
        remote = null
        if (bound) {
            bound = false
            runCatching { app.unbindService(connection) }
        }
        replies.quitSafely()
    }
}
