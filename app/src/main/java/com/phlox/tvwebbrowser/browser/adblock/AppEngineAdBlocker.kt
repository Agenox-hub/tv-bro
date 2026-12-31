package com.phlox.tvwebbrowser.browser.adblock

import android.net.Uri
import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.adblock.FilterGroups
import com.phlox.tvwebbrowser.adblock.MatchResult
import com.phlox.tvwebbrowser.adblock.ResourceType
import com.phlox.tvwebbrowser.data.HostConfigRepository
import com.phlox.tvwebbrowser.model.HostConfig
import com.phlox.tvwebbrowser.webengine.EngineAdBlocker
import com.phlox.tvwebbrowser.webengine.PageHidingStyles

/**
 * What the engines ask ([com.phlox.tvwebbrowser.webengine.WebEngineFactory.adBlocker]): the engine of the
 * [service], with the filters against ads and those against trackers each unless the site of the tab turned them off
 * (its own setting, else the global one). Windows and navigations to ad sites do not follow these settings: they are
 * blocked by the popup blocking level of the site, so a site that needs its ads still opens none.
 * [hostConfigs] gives the site settings of the profile shown (asked for every request: it takes no lock).
 */
class AppEngineAdBlocker(
    private val service: AdBlockService,
    private val hostConfigs: () -> HostConfigRepository,
    private val config: Config,
) : EngineAdBlocker {

    override fun shouldBlock(url: Uri, type: String?, acceptHeader: String?, isMainFrame: Boolean, documentUrl: Uri?,
                             topUrl: Uri?): Boolean {
        val engine = service.engine ?: return false
        val groups = groupsOn(if (isMainFrame) url else topUrl ?: documentUrl)
        if (groups == 0) return false
        val host = url.host ?: return false
        val urlString = url.toString()
        val types = if (type != null) ResourceType.fromWebExtension(type) else
            ResourceType.guessFromAccept(acceptHeader, urlString, isMainFrame)
        //a page is first-party to itself
        val page = if (isMainFrame) url else pageOf(documentUrl, topUrl)
        return engine.match(urlString, host, page?.toString(), page?.host, types, groups) == MatchResult.BLOCK
    }

    override fun shouldBlockPopup(url: Uri, openerUrl: Uri?): Boolean {
        val engine = service.engine ?: return false
        if (!isWebUrl(url) || !blocksJumpsOn(openerUrl)) return false
        val opener = openerUrl?.takeIf(::isWebUrl)
        val urlString = url.toString()
        //a window taking the user to an ad site is as a page taking the tab there
        return engine.match(urlString, url.host!!, opener?.toString(), opener?.host, ResourceType.POPUP) == MatchResult.BLOCK ||
                engine.matchNavigation(urlString, url.host!!, opener?.toString(), opener?.host) == MatchResult.BLOCK
    }

    override fun shouldCancelNavigation(url: Uri, pageUrl: Uri?): Boolean {
        val engine = service.engine ?: return false
        if (!isWebUrl(url) || !blocksJumpsOn(pageUrl)) return false
        val page = pageUrl?.takeIf(::isWebUrl)
        return engine.matchNavigation(url.toString(), url.host!!, page?.toString(), page?.host) == MatchResult.BLOCK
    }

    /**
     * The page whose filters apply in a document: the document, or for a frame of about:blank, about:srcdoc,
     * data: or blob: the page of the tab that made it (its ads would else be of no site, and no third-party or
     * site filter would apply)
     */
    private fun pageOf(documentUrl: Uri?, topUrl: Uri?): Uri? =
        if (documentUrl != null && isWebUrl(documentUrl)) documentUrl else topUrl ?: documentUrl

    override fun hidingStyles(documentUrl: Uri, topUrl: Uri?): PageHidingStyles {
        val engine = service.engine ?: return PageHidingStyles.NONE
        if (!isEnabledOn(topUrl ?: documentUrl)) return PageHidingStyles.NONE
        val page = pageOf(documentUrl, topUrl)?.takeIf(::isWebUrl) ?: return PageHidingStyles.NONE
        val styles = engine.hidingStyles(page.toString(), page.host!!)
        return PageHidingStyles(styles.css, styles.generic)
    }

    override fun genericHidingStyles(documentUrl: Uri, topUrl: Uri?, classes: List<String>, ids: List<String>): String {
        val engine = service.engine ?: return ""
        if (!isEnabledOn(topUrl ?: documentUrl)) return ""
        val page = pageOf(documentUrl, topUrl)?.takeIf(::isWebUrl) ?: return ""
        return engine.genericHidingStyles(page.toString(), page.host!!, classes, ids)
    }

    private fun isWebUrl(uri: Uri): Boolean {
        val scheme = uri.scheme
        return (scheme == "http" || scheme == "https") && !uri.host.isNullOrEmpty()
    }

    override val blocksPages: Boolean get() = service.engine?.blocksPages ?: false

    /** The filters that block on the [page] ([FilterGroups]) */
    private fun groupsOn(page: Uri?): Int {
        if (isHomePage(page)) return 0
        val host = page?.host?.takeIf { it.isNotEmpty() }
        val ads = host?.let { hostConfigs().adBlockSetting(it) } ?: config.adBlockEnabled
        val trackers = host?.let { hostConfigs().trackersSetting(it) } ?: config.adBlockEnabled
        return (if (ads) FilterGroups.ADS else 0) or (if (trackers) FilterGroups.TRACKERS else 0)
    }

    /** Levels below new tabs let the windows and jumps of a site go (its way out, as in PageJumpPolicy) */
    private fun blocksJumpsOn(page: Uri?): Boolean {
        if (isHomePage(page)) return false
        val level = page?.host?.let { hostConfigs().cached(it)?.popupBlockLevel } ?: HostConfig.DEFAULT_BLOCK_POPUPS_VALUE
        return level >= HostConfig.POPUP_BLOCK_NEW_AUTO_OPENED_TABS
    }

    private fun isHomePage(page: Uri?) = page?.toString()?.startsWith(Config.HOME_PAGE_URL) == true

    /** Whether ads are blocked on the [page]: the setting of its host, else the global one; never on the home page */
    fun isEnabledOn(page: Uri?): Boolean = groupsOn(page) and FilterGroups.ADS != 0
}
