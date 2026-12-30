package com.phlox.tvwebbrowser.browser

import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.model.HostConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageJumpPolicyTest {
    private val page = "https://www.films.com/movie/1"
    private val sameSite = { a: String, b: String -> a.split('.').takeLast(2) == b.split('.').takeLast(2) }

    private fun blocksWindow(url: String, link: String? = null, opener: String? = page) =
        PageJumpPolicy.shouldBlockWindow(url, opener, link, sameSite)

    private fun holds(url: String, link: String? = null, from: String? = page, level: Int? = null) =
        PageJumpPolicy.shouldHoldNavigation(level, url, from, link, sameSite)

    @Test
    fun onlyWindowsOfTheSameSiteOpen() {
        assertFalse(blocksWindow("https://player.films.com/2"))
        assertTrue(blocksWindow("https://ad.net/x"))
        //an ad may be a link laid over the whole page
        assertTrue(blocksWindow("https://ad.net/x", link = "https://ad.net/x"))
        //the page again, while the tab goes to the ad
        assertTrue(blocksWindow("$page#play"))
        assertTrue(blocksWindow("intent://x#Intent;scheme=market;end"))
        assertFalse(blocksWindow("intent://x#Intent;end", link = "intent://x#Intent;end"))
    }

    @Test
    fun navigationsToOtherSitesNeedALinkTheUserClicked() {
        assertTrue(holds("https://ad.net/x"))
        assertTrue(holds("https://ad.net/x", link = "https://www.films.com/movie/2"))
        assertFalse(holds("https://ad.net/x", link = "https://www.ad.net/x?from=films"))
        assertFalse(holds("https://films.com/movie/2"))
        assertFalse(holds("https://accounts.google.com/signin"))
        assertFalse(holds("about:blank"))
        assertTrue(holds("market://details?id=x"))
    }

    @Test
    fun theHomePageAndTabsWithoutAPageGoAnywhere() {
        assertFalse(holds("https://other.net/", from = null))
        assertFalse(holds("https://other.net/", from = "about:blank"))
        assertFalse(holds("https://other.net/", from = Config.HOME_PAGE_URL))
        //the buttons of the error pages
        assertFalse(holds(Config.HOME_PAGE_URL))
    }

    @Test
    fun theUserCanLetASiteGoAnywhere() {
        assertFalse(holds("https://ad.net/x", level = HostConfig.POPUP_BLOCK_DIALOGS))
        assertFalse(holds("https://ad.net/x", level = HostConfig.POPUP_BLOCK_NONE))
        assertTrue(holds("https://ad.net/x", level = HostConfig.POPUP_BLOCK_NEW_TABS_EVEN_BY_USER_GESTURE))
    }

    @Test
    fun theUserIsToldTheHostOnly() {
        assertEquals("ad.net", PageJumpPolicy.nameOf("https://www.ad.net/x?y=1"))
        assertEquals("market:", PageJumpPolicy.nameOf("market://details?id=x"))
    }
}
