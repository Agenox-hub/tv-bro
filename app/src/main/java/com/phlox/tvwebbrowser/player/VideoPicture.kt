package com.phlox.tvwebbrowser.player

import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import com.phlox.tvwebbrowser.R

/** How the built-in player fits the picture into the screen; [code] is kept in the settings and never changes */
@OptIn(UnstableApi::class)
enum class VideoPicture(val code: Int, @StringRes val title: Int, val resizeMode: Int) {
    /** All of the picture, with black bands where its shape is another one */
    FIT(0, R.string.player_picture_fit, AspectRatioFrameLayout.RESIZE_MODE_FIT),
    /** The whole screen, the shape of the picture kept: its edges are cut */
    FILL(1, R.string.player_picture_fill, AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    /** The whole screen, the picture in the shape of the screen */
    STRETCH(2, R.string.player_picture_stretch, AspectRatioFrameLayout.RESIZE_MODE_FILL);

    companion object {
        fun of(code: Int): VideoPicture = entries.firstOrNull { it.code == code } ?: FIT
    }
}
