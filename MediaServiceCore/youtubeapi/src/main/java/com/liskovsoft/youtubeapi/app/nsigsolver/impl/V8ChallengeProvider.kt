package com.liskovsoft.youtubeapi.app.nsigsolver.impl

import android.os.SystemClock
import com.google.gson.Gson
import com.liskovsoft.sharedutils.mylogger.Log
import com.liskovsoft.sharedutils.rx.RxHelper
import com.liskovsoft.youtubeapi.app.AppService
import com.liskovsoft.youtubeapi.app.nsigsolver.common.CachedData
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProviderError
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeRequest
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.JsRuntimeChalBaseJCP
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.SignatureRuntimeClient
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.SolverOutput
import java.util.concurrent.atomic.AtomicBoolean

/** Keeps the isolated solver for the current player, and releases it when idle. */
internal object V8ChallengeProvider : JsRuntimeChalBaseJCP() {
    private val tag = V8ChallengeProvider::class.simpleName
    @Volatile private var runtime: SignatureRuntimeClient? = null
    private var loadedPlayerUrl: String? = null
    private val runtimeLock = Any()
    private var lastUsedMs = 0L
    private const val RELEASE_IDLE_MS = 30 * 60 * 1_000L
    private val isReleaseScheduled = AtomicBoolean()

    override fun solvePlayer(playerUrl: String, requests: List<JsChallengeRequest>): SolverOutput {
        val output = synchronized(runtimeLock) {
            try {
                val solver = loadPlayer(playerUrl)
                parseOutput(solver.solve(Gson().toJson(toJsonRequests(requests))))
            } catch (e: Exception) {
                disposeRuntime()
                ie.cache.clear(cacheSection)
                throw e as? JsChallengeProviderError ?: JsChallengeProviderError("Player solver failed", e)
            } finally {
                lastUsedMs = SystemClock.elapsedRealtime()
            }
        }
        releaseLater()
        return output
    }

    private fun loadPlayer(playerUrl: String): SignatureRuntimeClient {
        if (loadedPlayerUrl == playerUrl) runtime?.let { return it }
        disposeRuntime()
        var solver = startRuntime()
        val cacheKey = getCacheKey(playerUrl)
        val cached = ie.cache.load(cacheSection, cacheKey)?.code
        if (cached != null) {
            try {
                solver.load(cached)
                loadedPlayerUrl = playerUrl
                return solver
            } catch (_: Exception) {
                disposeRuntime()
                ie.cache.clear(cacheSection)
                solver = startRuntime()
            }
        }
        val prepared = solver.prepare(getPlayer(playerUrl))
        solver.load(prepared)
        ie.cache.store(cacheSection, cacheKey, CachedData(prepared))
        loadedPlayerUrl = playerUrl
        return solver
    }

    private fun startRuntime(): SignatureRuntimeClient =
        SignatureRuntimeClient(AppService.instance().context).also { runtime = it }

    private fun disposeRuntime() {
        loadedPlayerUrl = null
        runtime?.close()
        runtime = null
    }

    private fun releaseLater() {
        if (isReleaseScheduled.compareAndSet(false, true)) {
            RxHelper.runAsync({ RxHelper.runAsync { releaseIfIdle() } }, RELEASE_IDLE_MS)
        }
    }

    private fun releaseIfIdle() {
        try {
            synchronized(runtimeLock) {
                if (SystemClock.elapsedRealtime() - lastUsedMs >= RELEASE_IDLE_MS) disposeRuntime()
            }
        } catch (e: Exception) {
            Log.e(tag, "Could not release isolated player solver: ${e.javaClass.simpleName}")
        } finally {
            isReleaseScheduled.set(false)
        }
        if (runtime != null) releaseLater()
    }
}
