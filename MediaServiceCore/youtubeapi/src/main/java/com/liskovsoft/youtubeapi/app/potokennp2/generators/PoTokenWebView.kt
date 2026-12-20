package com.liskovsoft.youtubeapi.app.potokennp2.generators

import android.content.Context
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.annotation.MainThread
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.liskovsoft.googlecommon.common.helpers.ConnectionErrors
import com.liskovsoft.sharedutils.mylogger.Log
import com.liskovsoft.youtubeapi.app.potokennp2.misc.quoteJson
import com.liskovsoft.youtubeapi.app.potokennp2.misc.requestBotGuardText
import com.liskovsoft.youtubeapi.app.potokennp2.misc.BotGuardMessageChannel
import com.liskovsoft.youtubeapi.app.potokennp2.misc.loadBotGuardInterpreter
import com.liskovsoft.youtubeapi.app.potokennp2.misc.restrictBotGuardAccess
import java.util.concurrent.atomic.AtomicBoolean
import com.liskovsoft.youtubeapi.app.potokennp2.core.BadWebViewException
import com.liskovsoft.youtubeapi.app.potokennp2.core.PoTokenException
import com.liskovsoft.youtubeapi.app.potokennp2.core.PoTokenGenerator
import com.liskovsoft.youtubeapi.app.potokennp2.core.RendererGoneException
import com.liskovsoft.youtubeapi.app.potokennp2.core.buildExceptionForJsError
import com.liskovsoft.youtubeapi.app.potokennp2.misc.destroyBotGuard
import com.liskovsoft.youtubeapi.app.potokennp2.misc.evaluateJavascriptLegacy
import com.liskovsoft.youtubeapi.app.potokennp2.misc.hasThermalServiceBug
import com.liskovsoft.youtubeapi.app.potokennp2.misc.hasUsbServiceBug
import com.liskovsoft.youtubeapi.app.potokennp2.misc.onRendererGone
import com.liskovsoft.youtubeapi.app.potokennp2.misc.parseChallengeData
import com.liskovsoft.youtubeapi.app.potokennp2.misc.parseIntegrityTokenData
import com.liskovsoft.youtubeapi.app.potokennp2.misc.potLibPrefix
import com.liskovsoft.youtubeapi.app.potokennp2.misc.runOnMainThread
import com.liskovsoft.youtubeapi.app.potokennp2.misc.stringToU8
import com.liskovsoft.youtubeapi.app.potokennp2.misc.u8ToBase64
import io.reactivex.SingleEmitter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Original generator taken from NewPipe project. It is outdated and probably not working at all.
 */
internal class PoTokenWebView private constructor(
    context: Context,
    private var onInitDone: () -> Unit
) : PoTokenGenerator {
    private val webView = WebView(context)
    private val messageChannel = BotGuardMessageChannel(webView, ::downloadAndRunBotguard,
        ::onJsInitializationError, ::onRunBotguardResult, ::onJsInitializationDone,
        ::onObtainPoTokenError, ::onObtainPoTokenResult)
    private val poTokenEmitters = mutableListOf<Pair<String, (String) -> Unit>>()
    @Volatile
    private var initError: Throwable? = null
    override var expirationMs: Long = -1
        private set
    /**
     * Its renderer died: the WebView can only be destroyed (see destroyBotGuard). Of the main thread, like close.
     */
    private var isRendererGone = false
    /**
     * Closed by an error, then by its owner: once
     */
    private var isClosed = false

    private val challengeStarted = AtomicBoolean()
    private val challengeResponseAccepted = AtomicBoolean()

    //region Initialization
    init {
        webView.restrictBotGuardAccess(messageChannel::connect)
        val webViewSettings = webView.settings
        //noinspection SetJavaScriptEnabled we want to use JavaScript!
        webViewSettings.javaScriptEnabled = true
        // MOD: fix AbstractMethodError (Android 8/9)
        setSafeBrowsingEnabled(webViewSettings, true)

        webViewSettings.userAgentString = USER_AGENT
        webViewSettings.blockNetworkLoads = true // the WebView does not need internet access

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.message().contains("Uncaught")) {
                    // There should not be any uncaught errors while executing the code, because
                    // everything that can fail is guarded by try-catch. Therefore, this likely
                    // indicates that there was a syntax error in the code, i.e. the WebView only
                    // supports a really old version of JS.

                    val fmt = "\"${m.message()}\", source: ${m.sourceId()} (${m.lineNumber()})"
                    Log.e(TAG, "This WebView implementation is broken: $fmt")

                    // Next line cause crashes
                    onInitializationErrorCloseAndCancel(BadWebViewException(fmt))
                }
                return super.onConsoleMessage(m)
            }
        }

        // Its renderer dying would take the app down with it (see onRendererGone)
        webView.onRendererGone(messageChannel::connect) { didCrash ->
            isRendererGone = true
            Log.e(TAG, "The WebView's renderer is gone, crashed: %s", didCrash)

            // What failed before stays the error: the renderer may have died of it
            if (initError == null) onInitializationErrorCloseAndCancel(RendererGoneException(didCrash)) else close()
        }
    }

    private fun setSafeBrowsingEnabled(settings: WebSettings, enabled: Boolean) {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            try {
                WebSettingsCompat.setSafeBrowsingEnabled(settings, enabled)
            } catch (e: AbstractMethodError) { // Sometimes happens on Android 8/9
                e.printStackTrace()
                //getAdapter(settings).setSafeBrowsingEnabled(enabled); // try alt approach from WebSettingsCompat
            }
        }
    }

    /**
     * Must be called right after instantiating [PoTokenWebView] to perform the actual
     * initialization. This will asynchronously go through all the steps needed to load BotGuard,
     * run it, and obtain an `integrityToken`.
     */
    private fun loadHtmlAndObtainBotguard(context: Context) {
        Log.d(TAG, "loadHtmlAndObtainBotguard() called")

        val html = context.assets.open("${potLibPrefix}po_token2.html").bufferedReader()
            .use { it.readText() }

        webView.loadDataWithBaseURL(
            "https://www.youtube.com",
            html,
            "text/html",
            "utf-8",
            null,
        )
    }

    /**
     * Called during initialization by the JavaScript snippet appended to the HTML page content in
     * [loadHtmlAndObtainBotguard] after the WebView content has been loaded.
     */
    fun downloadAndRunBotguard() {
        if (!challengeStarted.compareAndSet(false, true)) return
        keepInitError { downloadAndRunBotguardInt() }
    }

    private fun downloadAndRunBotguardInt() {
        Log.d(TAG, "downloadAndRunBotguard() called")

        val responseBody = makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/Create",
            "[ ${quoteJson(REQUEST_KEY)} ]",
        ) ?: return

        val parsedChallengeData = parseChallengeData(responseBody)

        runOnMainThread {
            webView.loadBotGuardInterpreter(parsedChallengeData) {
                webView.evaluateJavascriptLegacy(
                """try {
                    data = JSON.parse(${quoteJson(parsedChallengeData)})
                    runBotGuard(data).then(function (result) {
                        this.webPoSignalOutput = result.webPoSignalOutput
                        $JS_INTERFACE.onRunBotguardResult(result.botguardResponse)
                    }, function (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    })
                } catch (error) {
                    $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                }""",
                null
                )
            }
        }
    }

    /**
     * Called during initialization by the JavaScript snippets from either
     * [downloadAndRunBotguard] or [onRunBotguardResult].
     */
    fun onJsInitializationError(error: String) {
        val msg = "onJsInitializationError: $error"
        Log.e(TAG, msg)
        onInitializationErrorCloseAndCancel(buildExceptionForJsError(msg))
    }

    /**
     * Called during initialization by the JavaScript snippet from [downloadAndRunBotguard] after
     * obtaining the BotGuard execution output [botguardResponse].
     */
    fun onRunBotguardResult(botguardResponse: String) {
        if (!challengeStarted.get() || !challengeResponseAccepted.compareAndSet(false, true)) return
        if (botguardResponse.isBlank() || botguardResponse.length > 4 * 1024 * 1024) {
            onInitializationErrorCloseAndCancel(PoTokenException("Invalid BotGuard response"))
            return
        }
        keepInitError { onRunBotguardResultInt(botguardResponse) }
    }

    private fun onRunBotguardResultInt(botguardResponse: String) {
        Log.d(TAG, "botguardResponse: $botguardResponse")

        val responseBody = makeBotguardServiceRequest(
            "https://www.youtube.com/api/jnn/v1/GenerateIT",
            "[ ${quoteJson(REQUEST_KEY)}, ${quoteJson(botguardResponse)} ]",
        ) ?: return

        Log.d(TAG, "GenerateIT response: $responseBody")
        val (integrityToken, expirationTimeInSeconds) = parseIntegrityTokenData(responseBody)

        // MOD: backport Instant.now().plusSeconds
        // leave 10 minutes of margin just to be sure
        expirationMs = System.currentTimeMillis() + ((expirationTimeInSeconds - 600) * 1_000)

        runOnMainThread {
            webView.evaluateJavascriptLegacy(
                """try {
                        getMinter = webPoSignalOutput[0]
                        mintCallback = getMinter($integrityToken)
                        if (typeof mintCallback === 'undefined')
                            $JS_INTERFACE.onJsInitializationError("mintCallback is not defined")
                        $JS_INTERFACE.onJsInitializationDone($expirationTimeInSeconds)
                        webPoSignalOutput = null
                        getMinter = null
                    } catch (error) {
                        $JS_INTERFACE.onJsInitializationError(error + "\n" + error.stack)
                    }""",
                null
            )
        }
    }

    fun onJsInitializationDone(expirationTimeInSeconds: Long) {
        Log.d(TAG, "initialization finished, expiration=${expirationTimeInSeconds}s")
        onInitDone()
    }
    //endregion

    //region Obtaining poTokens
    override fun generatePoToken(identifier: String): String {
        Log.d(TAG, "generatePoToken() called with identifier $identifier")

        // Closed by an error since it was made (e.g. its renderer was killed between two videos): no token would come, its owner
        // makes another generator
        initError?.let { throw it }

        val latch = CountDownLatch(1)
        lateinit var pot: String

        addPoTokenEmitter(identifier) {
            pot = it
            latch.countDown()
        }

        messageChannel.expectToken(identifier)
        val u8Identifier = stringToU8(identifier)

        runOnMainThread {
            webView.evaluateJavascriptLegacy(
                """try {
                        poTokenU8 = obtainPoToken($u8Identifier)
                        poTokenU8String = ""
                        for (i = 0; i < poTokenU8.length; i++) {
                            if (i != 0) poTokenU8String += ","
                            poTokenU8String += poTokenU8[i]
                        }
                        $JS_INTERFACE.onObtainPoTokenResult(${quoteJson(identifier)}, poTokenU8String)
                        poTokenU8 = null
                        poTokenU8String = null
                    } catch (error) {
                        $JS_INTERFACE.onObtainPoTokenError(${quoteJson(identifier)}, error + "\n" + error.stack)
                    }""",
                null
            )
        }

        latch.await()

        initError?.let { throw it }

        return pot
    }

    /**
     * Called by the JavaScript snippet from [generatePoToken] when an error occurs in calling the
     * JavaScript `obtainPoToken()` function.
     */
    fun onObtainPoTokenError(identifier: String, error: String) {
        val msg = "onObtainPoTokenError: identifier=$identifier error=$error"
        Log.e(TAG, msg)
        onInitializationErrorCloseAndCancel(buildExceptionForJsError(msg))
    }

    /**
     * Called by the JavaScript snippet from [generatePoToken] with the original identifier and the
     * result of the JavaScript `obtainPoToken()` function.
     */
    fun onObtainPoTokenResult(identifier: String, poTokenU8: String) {
        if (identifier.length > 4096 || poTokenU8.length > 65536) return
        Log.d(TAG, "Generated poToken (before decoding): identifier=$identifier poTokenU8=$poTokenU8")
        val poToken = u8ToBase64(poTokenU8)

        Log.d(TAG, "Generated poToken: identifier=$identifier poToken=$poToken")
        popPoTokenEmitter(identifier)?.invoke(poToken)
    }

    //endregion

    //region Handling multiple emitters
    /**
     * Adds the ([identifier], [emitter]) pair to the [poTokenEmitters] list. This makes it so that
     * multiple poToken requests can be generated invparallel, and the results will be notified to
     * the right emitters.
     */
    private fun addPoTokenEmitter(identifier: String, emitter: (String) -> Unit) {
        synchronized(poTokenEmitters) {
            poTokenEmitters.add(Pair(identifier, emitter))
        }
    }

    /**
     * Extracts and removes from the [poTokenEmitters] list a [SingleEmitter] based on its
     * [identifier]. The emitter is supposed to be used immediately after to either signal a success
     * or an error.
     */
    private fun popPoTokenEmitter(identifier: String): ((String) -> Unit)? {
        return synchronized(poTokenEmitters) {
            poTokenEmitters.indexOfFirst { it.first == identifier }.takeIf { it >= 0 }?.let {
                poTokenEmitters.removeAt(it).second
            }
        }
    }

    /**
     * Clears [poTokenEmitters] and returns its previous contents. The emitters are supposed to be
     * used immediately after to either signal a success or an error.
     */
    private fun popAllPoTokenEmitters(): List<Pair<String, (String) -> Unit>> {
        return synchronized(poTokenEmitters) {
            val result = poTokenEmitters.toList()
            poTokenEmitters.clear()
            result
        }
    }
    //endregion

    //region Utils
    /**
     * Makes a POST request to [url] with the given [data] by setting the correct headers. Calls
     * [onInitializationErrorCloseAndCancel] in case of any network errors and also if the response
     * does not have HTTP code 200, therefore this is supposed to be used only during
     * initialization. Calls [handleResponseBody] with the response body if the response is
     * successful. The request is performed in the background and a disposable is added to
     * [disposables].
     */
    private fun makeBotguardServiceRequest(
        url: String,
        data: String
    ): String? {
        return try {
            requestBotGuardText(
                url,
                mapOf(
                    // replace the downloader user agent
                    "User-Agent" to USER_AGENT,
                    "Accept" to "application/json",
                    "Content-Type" to "application/json+protobuf",
                    "x-goog-api-key" to GOOGLE_API_KEY,
                    "x-user-agent" to "grpc-web-javascript/0.1",
                ),
                data
            )
        } catch (e: Exception) {
            onInitializationErrorCloseAndCancel(e)
            null
        }
    }

    /**
     * What a method the page's script calls threw is the init error. Thrown back into the WebView, it was only "Error invoking
     * downloadAndRunBotguard: Java exception was raised during method invocation" (FARAJV5R #60), whatever failed: e.g. a request
     * that couldn't connect, which OkHttpManager throws with its IOException as the cause. An error told before (e.g. a response
     * code) is kept: what failed after it followed from it.
     */
    private inline fun keepInitError(block: () -> Unit) {
        try {
            block()
        } catch (e: Throwable) {
            Log.e(TAG, "Initialization failed: $e")

            if (initError == null) {
                // A request that couldn't connect is the network's, not the WebView's: the variant isn't switched for it, and the
                // fix of the video knows it. Anything else is told as before, with what failed as its cause.
                onInitializationErrorCloseAndCancel(if (ConnectionErrors.isConnectionError(e)) e
                    else BadWebViewException("${e::class.simpleName}: ${e.message}", e))
            }
        }
    }

    /**
     * Handles any error happening during initialization, releasing resources and sending the error
     * to [generatorEmitter].
     */
    private fun onInitializationErrorCloseAndCancel(error: Throwable) {
        initError = error
        // The tokens being made wake now and throw the error (see generatePoToken), not when their wait runs out: e.g. a renderer
        // that died while one was made
        popAllPoTokenEmitters().forEach { (_, emitter) -> emitter("") }
        runOnMainThread {
            close()
            // throw error
            onInitDone()
        }
    }

    /**
     * Releases all [webView] and [disposables] resources.
     */
    @MainThread
    override fun close() {
        messageChannel.close()
        if (isClosed) {
            return
        }

        isClosed = true
        webView.destroyBotGuard(isRendererGone)
    }
    //endregion

    companion object : PoTokenGenerator.Factory {
        private val TAG = PoTokenWebView::class.simpleName
        // Public API key used by BotGuard, which has been got by looking at BotGuard requests
        private const val GOOGLE_API_KEY = "" + com.liskovsoft.youtubeapi.BuildConfig.YT_API_KEY_1 + "" // NOSONAR
        private const val REQUEST_KEY = "" + com.liskovsoft.youtubeapi.BuildConfig.YT_API_KEY_4 + ""
        // PoToken's length depends on UA
        private const val USER_AGENT = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36(KHTML, like Gecko)"
        //private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
        //    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.3"
        private const val JS_INTERFACE = "PoTokenWebView"

        override fun newPoTokenGenerator(context: Context): PoTokenGenerator {
            if (hasThermalServiceBug(context)) {
                throw BadWebViewException("ThermalService isn't available")
            }

            if (hasUsbServiceBug(context)) {
                throw BadWebViewException("Usb service isn't available")
            }

            val latch = CountDownLatch(1)

            lateinit var potWv: PoTokenWebView
            var initError: Throwable? = null

            runOnMainThread {
                potWv = try {
                    PoTokenWebView(context) { latch.countDown() }
                } catch (e: Throwable) {
                    initError = BadWebViewException("${e::class.simpleName}: ${e.message}")
                    latch.countDown()
                    return@runOnMainThread
                }
                potWv.loadHtmlAndObtainBotguard(context)
            }

            latch.await(20, TimeUnit.SECONDS)

            initError?.let { throw it }
            potWv.initError?.let { throw it }

            return potWv
        }
    }
}
