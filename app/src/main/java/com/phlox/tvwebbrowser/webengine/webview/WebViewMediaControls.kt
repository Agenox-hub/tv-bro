package com.phlox.tvwebbrowser.webengine.webview

import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.JavaScriptReplyProxy
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.phlox.tvwebbrowser.AppContext
import com.phlox.tvwebbrowser.webengine.HlsPlaylists
import com.phlox.tvwebbrowser.webengine.MediaFrames
import com.phlox.tvwebbrowser.webengine.MediaReports
import com.phlox.tvwebbrowser.webengine.PageVideoMatch
import com.phlox.tvwebbrowser.webengine.VideoLog
import com.phlox.tvwebbrowser.webengine.MediaSource
import com.phlox.tvwebbrowser.webengine.MediaState
import com.phlox.tvwebbrowser.webengine.PageVideo
import com.phlox.tvwebbrowser.webengine.PageVideoList
import com.phlox.tvwebbrowser.webengine.PageVideoReports
import com.phlox.tvwebbrowser.webengine.MediaCommand
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONException
import org.json.JSONObject

/**
 * The media keys of the remote. `media_controls.js` runs in every frame (players of other sites are mostly in
 * iframes, `webview_media.js` starts it) and reports the media of the frame that its commands go to, to
 * [CHANNEL]; a command goes to the frame [MediaFrames] chooses, through the reply proxy of that frame, so pages
 * can not send commands to the players of other frames. WebViews without these features get the script in the
 * main frame only, after the page loads, and report no state.
 */
internal class WebViewMediaControls(private val webView: WebView, private val cookies: CookieManager,
                                    /** The view of the page in fullscreen, null while there is none */
                                    private val fullscreenView: () -> View?,
                                    private val onStateChanged: (MediaState?) -> Unit,
                                    private val onVideosChanged: (List<PageVideo>) -> Unit,
                                    private val onMediaVideoChanged: (PageVideoMatch) -> Unit) {
    private val frames = MediaFrames<JavaScriptReplyProxy>()
    /** What the media of each frame plays, for [mediaVideo] */
    private val sources = HashMap<JavaScriptReplyProxy, MediaSource>()
    /** What each frame knows of the settings of videos the user starts */
    private val told = HashMap<JavaScriptReplyProxy, String>()
    private var mediaVideo = PageVideoMatch.NONE
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /** The playlists of streams the addresses leave unclear */
    private val playlists: HlsPlaylists = HlsPlaylists(scope, { HlsPlaylists.download(it, cookies.getCookie(it.url)) }) {
        onVideosChanged(videos.videos())
        updateMediaVideo()
    }
    /** The videos other apps can play, also reported by the script of each frame (page_videos.js) */
    private val videos: PageVideoList<JavaScriptReplyProxy> = PageVideoList(playlists = playlists::get)
    private val allFrames = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    private var state: MediaState? = null

    init {
        if (allFrames) {
            //the object is there before the script of a new document runs
            WebViewCompat.addWebMessageListener(webView, CHANNEL, setOf("*")) { _, message, _, _, replyProxy ->
                onState(message.data, replyProxy)
            }
            WebViewCompat.addDocumentStartJavaScript(webView, script(webView.context), setOf("*"))
        }
    }

    private fun onState(data: String?, frame: JavaScriptReplyProxy) {
        val json = try {
            JSONObject(data ?: return)
        } catch (e: JSONException) {
            Log.w(TAG, "Bad media state: $data")
            return
        }
        tellSettings(frame)
        if (MediaReports.isGestureRequest(json)) {
            giveGesture()
            return
        }
        if (json.has("note")) {
            VideoLog.add(json.optString("note"))
            return
        }
        if (json.has("videos")) {
            onVideosChanged(videos.onFrameVideos(frame, PageVideoReports.parse(json)))
            playlists.read(videos.unclearStreams())
            updateMediaVideo()
            return
        }
        frames.onState(frame, MediaReports.parse(json, SystemClock.elapsedRealtime()))
        val source = MediaReports.source(json)
        if (source == null) sources.remove(frame) else sources[frame] = source
        updateState()
        updateMediaVideo()
    }

    private fun tellSettings(frame: JavaScriptReplyProxy) {
        val config = AppContext.provideConfig()
        val settings = MediaCommand.auto(config.autoFullscreenVideo, config.videoSound)
        if (told[frame] == settings) return
        told[frame] = settings
        frame.postMessage(settings)
    }

    /**
     * The video the user started comes after an ad or a long load (or OK asks for its sound): Chromium lets the page
     * go fullscreen, and give a video that started without a gesture its sound, only right after a key press, so
     * it gets one that does nothing (the script keeps it from the page). Only the page shown that has the focus: not
     * under the bar, a panel or a screen.
     */
    private fun giveGesture() {
        //WebView takes the keys of a page in fullscreen in the view it gives for it
        val view = fullscreenView() ?: webView
        if (!view.isShown || !view.hasFocus() || !view.hasWindowFocus()) return
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            val now = SystemClock.uptimeMillis()
            view.dispatchKeyEvent(KeyEvent(now, now, action, KeyEvent.KEYCODE_BREAK, 0))
        }
    }

    /** The video of the page the media the keys control plays ([PageVideoMatch]) */
    private fun updateMediaVideo() {
        val frame = frames.target()
        val video = frame?.let {
            PageVideoMatch.of(sources[it], videos.videosOf(it), frames.targetMedia()?.duration, playlists::get)
        } ?: PageVideoMatch.NONE
        if (video == mediaVideo) return
        mediaVideo = video
        onMediaVideoChanged(video)
    }

    private fun updateState() {
        val target = frames.targetMedia()
        if (target == state) return
        state = target
        onStateChanged(target)
    }

    fun command(command: MediaCommand) = send(command.js)

    fun seekTo(position: Double) = send(MediaCommand.seekTo(position))

    fun seekBy(delta: Double) = send(MediaCommand.seekBy(delta))

    private fun send(command: String) {
        val frame = frames.target()
        if (frame != null) {
            frame.postMessage(command)
        } else {
            webView.evaluateJavascript("window.tvBroMediaCommand && tvBroMediaCommand('$command')", null)
        }
    }

    /** The main frame starts another page */
    fun onPageStarted() {
        frames.clear()
        sources.clear()
        told.clear()
        updateState()
        videos.clear()
        playlists.clear()
        onVideosChanged(emptyList())
        updateMediaVideo()
    }

    /** The engine drops the view: nothing is reported any more */
    fun close() = scope.cancel()

    fun onPageFinished() {
        if (!allFrames) webView.evaluateJavascript(script(webView.context), null)
    }

    companion object {
        private const val TAG = "WebViewMediaControls"
        /** The object the script finds in every frame */
        private const val CHANNEL = "tvBroMedia"
        private var script: String? = null

        /** The shared scripts first: webview_media.js starts them */
        private fun script(context: Context): String = script
            ?: listOf("page_videos.js", "media_start.js", "media_controls.js", "webview_media.js").joinToString("\n") { name ->
                context.assets.open(name).bufferedReader().use { it.readText() }
            }.also { script = it }
    }
}
