package com.phlox.tvwebbrowser.browser

import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.TVBro
import com.phlox.tvwebbrowser.model.BrowserTab
import com.phlox.tvwebbrowser.model.HostConfig
import com.phlox.tvwebbrowser.webengine.EnginePolicies
import com.phlox.tvwebbrowser.webengine.SiteView

/**
 * Content blocking decisions for the engine of one tab (requests are checked by the global
 * [com.phlox.tvwebbrowser.webengine.WebEngineFactory.adBlocker]).
 */
class TabPolicies(
    private val tab: BrowserTab,
    private val controller: BrowserController,
) : EnginePolicies {

    /** The setting of the host of this tab's page; asked on the engine's threads */
    fun isAdBlockingEnabled(): Boolean = controller.isAdBlockEnabled(tab)

    override fun isDialogsBlockingEnabled(): Boolean {
        if (tab.url == Config.HOME_PAGE_URL) return false
        return shouldBlockNewWindow(dialog = true, userGesture = false)
    }

    override fun shouldBlockNewWindow(dialog: Boolean, userGesture: Boolean): Boolean {
        val hostConfig = controller.findHostConfig(tab)
        return PopupBlockPolicy.shouldBlockNewWindow(hostConfig?.popupBlockLevel, dialog, userGesture)
    }

    private fun popupBlockLevel(): Int =
        controller.findHostConfig(tab)?.popupBlockLevel ?: HostConfig.DEFAULT_BLOCK_POPUPS_VALUE

    override fun checksWindowAddresses(): Boolean =
        popupBlockLevel() == HostConfig.POPUP_BLOCK_NEW_AUTO_OPENED_TABS

    override fun shouldBlockWindow(url: String, openerUrl: String?, clickedLink: String?): Boolean =
        PageJumpPolicy.shouldBlockWindow(url, openerUrl, clickedLink, ::sameSite)

    override fun shouldHoldNavigation(url: String, pageUrl: String?, clickedLink: String?): Boolean =
        PageJumpPolicy.shouldHoldNavigation(popupBlockLevel(), url, pageUrl, clickedLink, ::sameSite)

    private fun sameSite(a: String, b: String): Boolean =
        a.isNotEmpty() && b.isNotEmpty() && TVBro.container.publicSuffixList.let {
            it.registrableDomain(a) == it.registrableDomain(b)
        }

    override fun siteViewOf(url: String): SiteView = controller.siteViewOf(url)
}
