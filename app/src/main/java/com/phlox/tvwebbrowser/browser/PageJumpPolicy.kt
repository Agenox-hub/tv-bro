package com.phlox.tvwebbrowser.browser

import androidx.core.net.toUri
import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.model.HostConfig

/**
 * Which windows and navigations of a page take the user where they did not ask to go. Ads open them from any
 * click on the page, so a user gesture proves nothing: what counts is the site they go to and, for the
 * navigations of the tab, whether the user clicked a link to it. Performs no actions itself.
 */
object PageJumpPolicy {
    /** Sites whose sign-in pages other sites send the tab to by script */
    private val SIGN_IN_HOSTS = setOf("accounts.google.com", "appleid.apple.com", "login.microsoftonline.com",
        "login.live.com")

    /**
     * Whether a new window the page [openerUrl] opens at [url] is blocked: only one of the same site opens, and
     * not one of the same page (ads open the page again in a new tab and take the old one to the ad)
     */
    fun shouldBlockWindow(url: String, openerUrl: String?, clickedLink: String?, sameSite: (String, String) -> Boolean): Boolean {
        if (!isWeb(url)) return !isLinkTo(url, clickedLink, sameSite)
        if (openerUrl == null || !isWeb(openerUrl)) return false
        if (url.substringBefore('#') == openerUrl.substringBefore('#')) return true
        return !sameSite(hostOf(url), hostOf(openerUrl))
    }

    /**
     * Whether a navigation of the tab to [url] that the page [pageUrl] started is held
     * @param level the popup blocking of the page's host (HostConfig.POPUP_BLOCK_*), null for the default
     * @param clickedLink the address of the link the user has just clicked, null if none
     */
    fun shouldHoldNavigation(level: Int?, url: String, pageUrl: String?, clickedLink: String?,
                             sameSite: (String, String) -> Boolean): Boolean {
        if ((level ?: HostConfig.DEFAULT_BLOCK_POPUPS_VALUE) < HostConfig.POPUP_BLOCK_NEW_AUTO_OPENED_TABS) return false
        if (pageUrl == null || !isWeb(pageUrl) || pageUrl.startsWith(Config.HOME_PAGE_URL)) return false
        //also the buttons of the error pages, which show at the address that failed
        if (url.startsWith(Config.HOME_PAGE_URL)) return false
        if (isWeb(url)) {
            val host = hostOf(url)
            if (host in SIGN_IN_HOSTS || sameSite(host, hostOf(pageUrl))) return false
        } else if (isInPage(url)) {
            return false
        }
        return !isLinkTo(url, clickedLink, sameSite)
    }

    /** What the user is told of [url]: its host, or the scheme of the address of an app */
    fun nameOf(url: String): String = if (isWeb(url)) hostOf(url).removePrefix("www.") else url.substringBefore(':') + ":"

    /** The link leads to the site of [url] or, for the address of an app, to an address of that kind */
    private fun isLinkTo(url: String, link: String?, sameSite: (String, String) -> Boolean): Boolean {
        if (link == null) return false
        if (isWeb(url)) return isWeb(link) && sameSite(hostOf(url), hostOf(link))
        return url.substringBefore(':').equals(link.substringBefore(':'), ignoreCase = true)
    }

    private fun isWeb(url: String) = url.startsWith("http:", ignoreCase = true) || url.startsWith("https:", ignoreCase = true)

    private fun isInPage(url: String): Boolean =
        listOf("javascript:", "data:", "about:", "blob:").any { url.startsWith(it, ignoreCase = true) }

    private fun hostOf(url: String): String = url.toUri().host?.lowercase() ?: ""
}
