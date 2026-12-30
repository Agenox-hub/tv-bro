package com.phlox.tvwebbrowser.webengine.webview

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * The window a page opens, before anything of it shows: WebView gives no address with the request of a new
 * window, so the page gets this view, never shown and loading nothing, which tells the first address the window
 * goes to. The page takes the window for opened, so scripts of ads do not go on to take the tab instead.
 * @param onAddress called once on the main thread with the address, null when none came in [TIMEOUT_MS]; the
 * probe is destroyed then
 */
internal class WebViewWindowProbe(context: Context, profile: String?, private val onAddress: (String?) -> Unit) {
    private val handler = Handler(Looper.getMainLooper())
    private var done = false
    val view: WebView = WebViewProfiles.bareView(context, profile)
    private val timeout = Runnable { finish(null) }

    init {
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (request.isForMainFrame) found(request.url)
                return true
            }

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                if (request.isForMainFrame) found(request.url)
                return WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), "".byteInputStream())
            }

            //shared with the page: unhandled here, its death would end the app
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                handler.post { destroy() }
                return true
            }
        }
        handler.postDelayed(timeout, TIMEOUT_MS)
    }

    /** Any thread. Posted: the view can not be destroyed in its own callback */
    private fun found(url: Uri) {
        if (url.scheme == null || url.scheme == "about") return
        handler.post { finish(url.toString()) }
    }

    private fun finish(url: String?) {
        if (done) return
        destroy()
        onAddress(url)
    }

    fun destroy() {
        if (done) return
        done = true
        handler.removeCallbacks(timeout)
        view.destroy()
    }

    companion object {
        private const val TIMEOUT_MS = 10_000L
    }
}
