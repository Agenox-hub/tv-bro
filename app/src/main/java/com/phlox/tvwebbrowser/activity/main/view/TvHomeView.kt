package com.phlox.tvwebbrowser.activity.main.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.core.view.isVisible
import com.phlox.tvwebbrowser.R
import com.phlox.tvwebbrowser.browser.HomeShortcut
import com.phlox.tvwebbrowser.databinding.ViewTvHomeBinding
import com.phlox.tvwebbrowser.databinding.ViewTvHomeCardBinding

/**
 * The home screen of the TV interface, over the built-in home page: two big cards that open their sites and a
 * small Settings button. The focused card grows a little and gets the turquoise outline.
 */
class TvHomeView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    interface Callback {
        fun open(shortcut: HomeShortcut)
        fun openSettings()
    }

    var callback: Callback? = null
    private val vb = ViewTvHomeBinding.inflate(LayoutInflater.from(context), this)
    private val cards = listOf(vb.card1, vb.card2)
    private var shortcuts: List<HomeShortcut> = emptyList()
    /** The card (or the Settings button) that had the focus last gets it back */
    private var lastFocused: View = vb.card1.root

    init {
        //the text of a card growing out of its place is not cut
        clipChildren = false
        vb.ivLogo.setImageBitmap(logo())
        for ((i, card) in cards.withIndex()) {
            card.root.setOnClickListener { shortcuts.getOrNull(i)?.let { callback?.open(it) } }
            //holding OK leads to where the card is set
            card.root.setOnLongClickListener {
                if (vb.ibHomeSettings.isVisible) callback?.openSettings()
                vb.ibHomeSettings.isVisible
            }
            card.root.setOnFocusChangeListener { view, focused ->
                rememberFocus(view, focused)
                grow(view, focused)
            }
        }
        vb.ibHomeSettings.setOnClickListener { callback?.openSettings() }
        vb.ibHomeSettings.setOnFocusChangeListener(::rememberFocus)
    }

    /** The view losing it, as the system gives the focus to the first card when another view drops it */
    private fun rememberFocus(view: View, focused: Boolean) {
        if (!focused) lastFocused = view
    }

    fun setSettingsAvailable(available: Boolean) {
        vb.ibHomeSettings.isVisible = available
    }

    fun setShortcuts(shortcuts: List<HomeShortcut>) {
        if (shortcuts == this.shortcuts) return
        this.shortcuts = shortcuts
        for ((card, shortcut) in cards.zip(shortcuts)) bind(card, shortcut)
    }

    private fun bind(card: ViewTvHomeCardBinding, shortcut: HomeShortcut) {
        card.tvName.text = shortcut.title
        card.tvHost.text = shortcut.host
        card.root.contentDescription = shortcut.title
        val glyph = when (shortcut.glyph) {
            HomeShortcut.Glyph.SPORTS -> R.drawable.ic_home_sports
            HomeShortcut.Glyph.FILM -> R.drawable.ic_home_film
            HomeShortcut.Glyph.LETTER -> 0
        }
        card.ivIcon.setImageResource(glyph)
        card.ivIcon.isVisible = glyph != 0
        card.tvLetter.isVisible = glyph == 0
        card.tvLetter.text = shortcut.title.take(1).uppercase()
    }

    /** The icon the site of the card [index] gives, in place of the drawn one when it is sharp enough */
    fun setIcon(index: Int, shortcut: HomeShortcut, icon: Bitmap) {
        if (shortcuts.getOrNull(index) != shortcut || icon.width < MIN_ICON_SIZE) return
        val card = cards[index]
        card.ivIcon.setImageBitmap(icon)
        card.ivIcon.isVisible = true
        card.tvLetter.isVisible = false
    }

    fun focusLast() {
        if (!lastFocused.isShown || !lastFocused.requestFocus()) vb.card1.root.requestFocus()
    }

    private fun grow(view: View, focused: Boolean) {
        val scale = if (focused) FOCUSED_SCALE else 1f
        view.animate().scaleX(scale).scaleY(scale).setDuration(GROW_MS).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun logo(): Bitmap? = context.assets.open("pages/home/logo.webp").use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })
    }

    companion object {
        private const val FOCUSED_SCALE = 1.06f
        private const val GROW_MS = 150L
        /** Icons of the tabs of browsers (16 to 32 px) would be blurred on a TV */
        private const val MIN_ICON_SIZE = 64
    }
}
