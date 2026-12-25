package eu.kanade.tachiyomi.ui.webview

import android.app.assist.AssistContent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import dev.zacsweers.metro.Inject
import eu.kanade.presentation.webview.SiteCheckBar
import eu.kanade.presentation.webview.SiteCheckStage
import eu.kanade.presentation.webview.WebViewScreenContent
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.library.SiteCheck
import eu.kanade.tachiyomi.data.library.SiteChecks
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.util.system.WebViewUtil
import eu.kanade.tachiyomi.util.system.openInBrowser
import eu.kanade.tachiyomi.util.system.toShareIntent
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.view.setComposeContent
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import logcat.LogPriority
import mihon.app.di.appGraph
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.screens.LoadingScreen

class WebViewActivity : BaseActivity() {

    @Inject private lateinit var sourceManager: SourceManager

    @Inject private lateinit var network: NetworkHelper

    @Inject private lateinit var siteChecks: SiteChecks

    private var assistUrl: String? = null

    init {
        registerSecureActivity(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_OPEN,
                R.anim.shared_axis_x_push_enter,
                R.anim.shared_axis_x_push_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_push_enter, R.anim.shared_axis_x_push_exit)
        }
        super.onCreate(savedInstanceState)
        appGraph.inject(this)

        if (!WebViewUtil.supportsWebView(this)) {
            toast(MR.strings.information_webview_required, Toast.LENGTH_LONG)
            finish()
            return
        }

        val url = intent.extras?.getString(URL_KEY) ?: return
        assistUrl = url

        setComposeContent {
            // Null until the source it belongs to has been resolved
            val headers by produceState<Map<String, String>?>(initialValue = null) {
                val source = sourceManager.get(intent.extras!!.getLong(SOURCE_KEY)) as? HttpSource
                value = try {
                    source?.headers?.toMultimap()?.mapValues { it.value.getOrNull(0) ?: "" }.orEmpty()
                } catch (e: Exception) {
                    logcat(LogPriority.ERROR, e) { "Failed to build headers" }
                    emptyMap()
                }
            }

            if (headers == null) {
                LoadingScreen()
                return@setComposeContent
            }

            val check = remember {
                intent.getLongExtra(SOURCE_KEY, -1L)
                    .takeIf { intent.getBooleanExtra(CHECK_KEY, false) }
                    ?.let(siteChecks::get)
            }
            var stage by remember { mutableStateOf(SiteCheckStage.Looking) }
            // Whether somebody pressed the button, as opposed to a page that has finished loading
            val attempts = remember { Channel<Boolean>(Channel.CONFLATED) }
            if (check != null) {
                LaunchedEffect(Unit) {
                    goThrough(check, attempts) { stage = it }
                    toast(pluralStringResource(MR.plurals.site_check_through, check.comics.size, check.comics.size))
                    siteChecks.announce(check)
                    LibraryUpdateJob.goOn(this@WebViewActivity, check.sourceId)
                    finish()
                }
            }

            WebViewScreenContent(
                onNavigateUp = { finish() },
                initialTitle = intent.extras?.getString(TITLE_KEY),
                url = url,
                headers = headers.orEmpty(),
                defaultUserAgentProvider = network::defaultUserAgentProvider,
                onUrlChange = { assistUrl = it },
                onShare = this::shareWebpage,
                onOpenInBrowser = this::openInBrowser,
                onClearCookies = this::clearCookies,
                onPageShown = { attempts.trySend(false) },
                bottomBar = {
                    if (check != null) {
                        SiteCheckBar(
                            sourceName = check.sourceName,
                            stage = stage,
                            onGoOn = { attempts.trySend(true) },
                        )
                    }
                },
            )
        }
    }

    /**
     * Returns when the site lets the app in. The app only looks: whatever there is to do on the page is up to the site
     * and whoever is in front of it.
     */
    private suspend fun goThrough(
        check: SiteCheck,
        attempts: ReceiveChannel<Boolean>,
        onStage: (SiteCheckStage) -> Unit,
    ) {
        var cookies: String? = null
        var looks = 0
        for (isAskedFor in attempts) {
            val current = check.url.toHttpUrlOrNull()?.let(network.cookieJar::get).orEmpty().joinToString()
            if (!isAskedFor) {
                // Being let in comes with a cookie, so without a new one nothing has changed
                if (current == cookies || looks >= MOST_LOOKS) continue
                looks++
            }
            cookies = current
            onStage(SiteCheckStage.Trying)
            if (siteChecks.isThrough(check.sourceId)) return
            onStage(if (isAskedFor) SiteCheckStage.NotYet else SiteCheckStage.Looking)
        }
    }

    override fun onProvideAssistContent(outContent: AssistContent) {
        super.onProvideAssistContent(outContent)
        assistUrl?.let { outContent.webUri = it.toUri() }
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.shared_axis_x_pop_enter,
                R.anim.shared_axis_x_pop_exit,
            )
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.shared_axis_x_pop_enter, R.anim.shared_axis_x_pop_exit)
        }
    }

    private fun shareWebpage(url: String) {
        try {
            startActivity(url.toUri().toShareIntent(this, type = "text/plain"))
        } catch (e: Exception) {
            toast(e.message)
        }
    }

    private fun openInBrowser(url: String) {
        openInBrowser(url, forceDefaultBrowser = true)
    }

    private fun clearCookies(url: String) {
        val cleared = network.cookieJar.remove(url.toHttpUrl())
        logcat { "Cleared $cleared cookies for: $url" }
    }

    companion object {
        private const val URL_KEY = "url_key"
        private const val SOURCE_KEY = "source_key"
        private const val TITLE_KEY = "title_key"
        private const val CHECK_KEY = "check_key"
        private const val MOST_LOOKS = 6

        /** Opens the page of a source that has a check to go through, and goes on with what was waiting for it. */
        fun newSiteCheckIntent(context: Context, check: SiteCheck): Intent {
            return newIntent(context, check.url, check.sourceId, check.sourceName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(CHECK_KEY, true)
        }

        fun newIntent(context: Context, url: String, sourceId: Long? = null, title: String? = null): Intent {
            return Intent(context, WebViewActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(URL_KEY, url)
                putExtra(SOURCE_KEY, sourceId)
                putExtra(TITLE_KEY, title)
            }
        }
    }
}
