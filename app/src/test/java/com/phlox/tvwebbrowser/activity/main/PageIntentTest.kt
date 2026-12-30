package com.phlox.tvwebbrowser.activity.main

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PageIntentTest {
    @Test
    fun aPageNamesNoActivityAndGetsNoGrants() {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_CLEAR_TASK
        val intent = TabUiHost.parseIntent("intent://a.com/film.mkv#Intent;scheme=http;package=org.videolan.vlc;" +
                "component=com.other/.Private;launchFlags=0x${flags.toString(16)};SEL;component=com.other/.Private;end")!!
        assertNull(intent.component)
        assertNull(intent.selector)
        assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, intent.flags)
        assertTrue(Intent.CATEGORY_BROWSABLE in intent.categories)
        assertEquals("org.videolan.vlc", intent.`package`)
        assertEquals("http://a.com/film.mkv", intent.dataString)
    }

    @Test
    fun aBadAddressOpensNothing() = assertNull(TabUiHost.parseIntent("intent://a#Intent;launchFlags=zz;end"))
}
