package com.phlox.tvwebbrowser.activity.main.view

import android.graphics.Bitmap
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.FocusFinder
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.test.platform.app.InstrumentationRegistry
import com.phlox.tvwebbrowser.R
import com.phlox.tvwebbrowser.browser.HomeShortcut
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The home screen as the remote sees it, on a 1080p TV (960dp wide) */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi-notouch")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TvHomeViewTest {
    private lateinit var home: TvHomeView
    private val opened = ArrayList<String>()
    private val card1 get() = home.findViewById<View>(R.id.card1)
    private val card2 get() = home.findViewById<View>(R.id.card2)
    private val settings get() = home.findViewById<View>(R.id.ibHomeSettings)

    @Before
    fun setUp() {
        //a remote, not a finger
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        val controller = Robolectric.buildActivity(AppCompatActivity::class.java)
        controller.get().setTheme(R.style.AppTheme)
        controller.setup()
        home = TvHomeView(ContextThemeWrapper(controller.get(), R.style.ThemeOverlay_TVBro_Video))
        controller.get().setContentView(home)
        home.callback = object : TvHomeView.Callback {
            override fun open(shortcut: HomeShortcut) { opened += shortcut.url }
            override fun openSettings() { opened += "settings" }
        }
        home.setShortcuts(HomeShortcut.DEFAULTS)
        shadowOf(Looper.getMainLooper()).idle()
        home.focusLast()
    }

    private fun next(from: View, direction: Int): View? = FocusFinder.getInstance().findNextFocus(home, from, direction)

    @Test
    fun theRemoteReachesTheCardsAndTheSettings() {
        assertTrue(card1.isFocused)
        assertSame(card2, next(card1, View.FOCUS_RIGHT))
        assertSame(card1, next(card2, View.FOCUS_LEFT))
        assertSame(settings, next(card1, View.FOCUS_UP))
        assertSame(settings, next(card2, View.FOCUS_UP))
        assertSame(card2, next(settings, View.FOCUS_DOWN))
    }

    @Test
    fun okOpensTheSiteAndHoldingItTheSettings() {
        card1.performClick()
        card2.performClick()
        card2.performLongClick()
        settings.performClick()
        assertEquals(HomeShortcut.DEFAULTS.map { it.url } + listOf("settings", "settings"), opened)
    }

    @Test
    fun theFocusComesBackToTheLastCard() {
        card2.requestFocus()
        shadowOf(Looper.getMainLooper()).idle()
        card2.clearFocus()
        home.focusLast()
        assertTrue(card2.isFocused)
    }

    @Test
    fun onlySharpIconsReplaceTheDrawnOnes() {
        val icon = home.findViewById<View>(R.id.card1).findViewById<android.widget.ImageView>(R.id.ivIcon)
        val drawn = icon.drawable
        home.setIcon(0, HomeShortcut.DEFAULTS[0], Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888))
        assertSame(drawn, icon.drawable)
        home.setIcon(0, HomeShortcut.DEFAULTS[0], Bitmap.createBitmap(180, 180, Bitmap.Config.ARGB_8888))
        assertTrue(drawn !== icon.drawable)
    }
}
