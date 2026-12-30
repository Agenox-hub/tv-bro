package com.phlox.tvwebbrowser.webengine.webview

import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * What the user clicked last in the page: WebView tells that a navigation had a gesture, not whether the user
 * clicked a link that leads there, and ads navigate from any click. A script in every frame tells the link of
 * each real click (`isTrusted`) through a synchronous bridge, so it is known before the click navigates.
 */
internal class WebViewClickedLink(private val webView: WebView) {
    private val documentStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
    @Volatile private var link: String? = null
    @Volatile private var clickedAt = 0L

    init {
        webView.addJavascriptInterface(Bridge(), BRIDGE)
        if (documentStart) WebViewCompat.addDocumentStartJavaScript(webView, SCRIPT, setOf("*"))
    }

    /** The address of the link clicked within [RECENT_MS], null when the last click was on something else */
    fun recent(): String? = link?.takeIf { SystemClock.elapsedRealtime() - clickedAt < RECENT_MS }

    /** The user has clicked something since the page came */
    val clicked: Boolean get() = clickedAt != 0L

    fun onPageStarted() {
        link = null
        clickedAt = 0L
        if (!documentStart) webView.evaluateJavascript(SCRIPT, null)
    }

    fun onPageFinished() {
        if (!documentStart) webView.evaluateJavascript(SCRIPT, null)
    }

    private inner class Bridge {
        @JavascriptInterface
        fun clicked(href: String?) {
            link = href?.takeIf { it.isNotEmpty() }
            clickedAt = SystemClock.elapsedRealtime()
        }
    }

    companion object {
        private const val BRIDGE = "TVBroClicks"
        private const val RECENT_MS = 5000L

        private const val SCRIPT = """(function () {
            const bridge = window.$BRIDGE;
            if (!bridge || window.tvBroClicks) return;
            Object.defineProperty(window, 'tvBroClicks', {value: true});
            const tell = bridge.clicked.bind(bridge);
            window.addEventListener('click', event => {
                if (!event.isTrusted) return;
                const link = event.composedPath().find(e => (e.tagName === 'A' || e.tagName === 'AREA') && e.href);
                tell(link ? String(link.href) : '');
            }, true);
        })();"""
    }
}
