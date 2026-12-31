package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.network.AndroidCookieJar
import eu.kanade.tachiyomi.util.system.isOutdated
import eu.kanade.tachiyomi.util.system.toast
import okhttp3.Cookie
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

class CloudflareInterceptor(
    private val context: Context,
    private val cookieManager: AndroidCookieJar,
    defaultUserAgentProvider: () -> String,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    private val executor = ContextCompat.getMainExecutor(context)

    private val sites = ConcurrentHashMap<String, Site>()

    /** @property refused the clearance that a check ended without replacing, and when that was. */
    private class Site {
        var refused: Pair<String?, TimeMark>? = null
    }

    override fun shouldIntercept(response: Response): Boolean {
        // Check if Cloudflare anti-bot is on
        // Checking the cf-mitigated header is the official way to detect a Cloudflare challenge:
        // https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/detect-response/
        return response.header("cf-mitigated") == "challenge" && response.header("Server") in SERVER_CHECK
    }

    override fun intercept(
        chain: Interceptor.Chain,
        request: Request,
        response: Response,
    ): Response {
        try {
            val sent = response.networkResponse?.request?.header("Cookie")?.let(clearance::find)?.groupValues?.get(1)
            response.close()

            // A page has many pictures, and one check is enough for all of them
            val site = sites.computeIfAbsent(request.url.host) { Site() }
            val wasChecked = synchronized(site) {
                val current = clearanceFor(request)
                val isNew = current != null && current.value != sent
                if (!isNew) {
                    // Somebody has to look at this one. Asking again only makes the site more suspicious
                    val refused = site.refused
                    if (refused != null && refused.first == current?.value && refused.second.elapsedNow() < REST) {
                        throw CloudflareBypassException()
                    }
                    cookieManager.remove(request.url, COOKIE_NAMES, 0)
                    try {
                        resolveWithWebView(request, clearanceFor(request))
                        site.refused = null
                    } catch (e: CloudflareBypassException) {
                        site.refuse(request)
                        throw e
                    }
                }
                !isNew
            }

            val second = chain.proceed(request)
            if (!shouldIntercept(second)) return second
            second.close()
            if (wasChecked) synchronized(site) { site.refuse(request) }
            throw CloudflareBypassException()
        }
        // Because OkHttp's enqueue only handles IOExceptions, wrap the exception so that
        // we don't crash the entire app
        catch (e: CloudflareBypassException) {
            throw IOException(context.stringResource(MR.strings.information_cloudflare_bypass_failure), e)
        } catch (e: Exception) {
            throw IOException(e)
        }
    }

    private fun clearanceFor(request: Request): Cookie? {
        return cookieManager.get(request.url).firstOrNull { it.name == "cf_clearance" }
    }

    private fun Site.refuse(request: Request) {
        refused = clearanceFor(request)?.value to TimeSource.Monotonic.markNow()
    }

    /** Returns when it's worth asking again, which is either after a check or when there wasn't one for a browser. */
    @SuppressLint("SetJavaScriptEnabled")
    private fun resolveWithWebView(originalRequest: Request, oldCookie: Cookie?) {
        // We need to lock this thread until the WebView finds the challenge solution url, because
        // OkHttp doesn't support asynchronous interceptors.
        val latch = CountDownLatch(1)

        var webview: WebView? = null

        var challengeFound = false
        var isWithoutChallenge = false
        var isWebViewOutdated = false

        fun isCloudFlareBypassed(): Boolean = clearanceFor(originalRequest).let { it != null && it != oldCookie }

        val origRequestUrl = originalRequest.url.toString()
        val headers = parseHeaders(originalRequest.headers)

        executor.execute {
            webview = createWebView(originalRequest)

            webview.addJavascriptInterface(
                object {
                    @Suppress("unused")
                    @JavascriptInterface
                    fun interactiveDetected() {
                        // The challenge cannot be solved non-interactively, abort.
                        latch.countDown()
                    }
                },
                "mihon",
            )

            webview.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (isCloudFlareBypassed()) {
                        latch.countDown()
                    }

                    if (url == origRequestUrl) {
                        if (!challengeFound) {
                            // A browser isn't asked for anything, so it may have been about that one request.
                            isWithoutChallenge = true
                            latch.countDown()
                        } else {
                            // Listen for an interactiveBegin event
                            view.evaluateJavascript(
                                """
                                    addEventListener("message", ({data}) => {
                                        if (data?.source === "cloudflare-challenge" && data?.event === "interactiveBegin") {
                                            mihon.interactiveDetected();
                                        }
                                    })
                                """.trimIndent(),
                                null,
                            )
                        }
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    errorResponse: WebResourceResponse?,
                ) {
                    if (request?.isForMainFrame == true) {
                        if (errorResponse?.responseHeaders["cf-mitigated"] == "challenge") {
                            // Found the Cloudflare challenge page.
                            challengeFound = true
                        } else {
                            // Unlock thread, the challenge wasn't found.
                            isWithoutChallenge = true
                            latch.countDown()
                        }
                    }
                }
            }

            webview.loadUrl(origRequestUrl, headers)
        }

        // The clearance is there as soon as the check is done. The page behind it can take a lot longer than that, so
        // there's no point in waiting until it has loaded.
        val start = TimeSource.Monotonic.markNow()
        while (!latch.await(LOOK_EVERY_MS, TimeUnit.MILLISECONDS)) {
            if (isCloudFlareBypassed() || start.elapsedNow() > LONGEST_CHECK) break
        }
        val isWorthAskingAgain = isCloudFlareBypassed() || isWithoutChallenge

        executor.execute {
            if (!isWorthAskingAgain) {
                isWebViewOutdated = webview?.isOutdated() == true
            }

            webview?.run {
                stopLoading()
                destroy()
            }
        }

        // Throw exception if we failed to bypass Cloudflare
        if (!isWorthAskingAgain) {
            // Prompt user to update WebView if it seems too outdated
            if (isWebViewOutdated) {
                context.toast(MR.strings.information_webview_outdated, Toast.LENGTH_LONG)
            }

            throw CloudflareBypassException()
        }
    }
}

private val SERVER_CHECK = arrayOf("cloudflare-nginx", "cloudflare")
private val COOKIE_NAMES = listOf("cf_clearance")

private val clearance = Regex("cf_clearance=([^;]*)")
private val REST = 2.minutes
private val LONGEST_CHECK = 30.seconds
private const val LOOK_EVERY_MS = 250L

/** The site wants a person to look at its check. */
class CloudflareBypassException : Exception()
