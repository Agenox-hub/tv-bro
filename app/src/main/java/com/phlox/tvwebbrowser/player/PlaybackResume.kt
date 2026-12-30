package com.phlox.tvwebbrowser.player

import com.phlox.tvwebbrowser.webengine.MediaState

/**
 * Goes on with a video where it was left off, and keeps where it is ([WatchPositions]); no views, one for each player
 * (the built-in one and the player of the page in fullscreen). [open] with the page, then give it each state of the
 * media ([onMedia] tells where to seek to, once), [close] when the video is gone. A video whose length is not known
 * (live) or that is protected is left alone, and so is one that already plays past its start: the site went on with
 * it by itself, or the user chose the place.
 */
class PlaybackResume(private val positions: () -> WatchPositions?, private val now: () -> Long) {
    private var page: String? = null
    private var media: MediaState? = null
    /** The video may still go to where it was left off: nothing is kept meanwhile, it would overwrite the place */
    private var pending = false
    private var pendingSince = 0L
    private var delay = 0L
    private var savedAt = 0L
    /** It was sent to where it was left off and is not there yet: its position would delete the place */
    private var going = false

    val isOpen: Boolean get() = page != null

    /**
     * A video of [page] opens (null: nothing is kept of it, as in the incognito mode); [resume] false: it goes on
     * from where another player left it; [delay]: milliseconds the site has to go to a place of its own first
     */
    fun open(page: String?, resume: Boolean = true, delay: Long = 0) {
        close()
        this.page = page
        this.delay = delay
        pending = resume
        going = false
        pendingSince = now()
        savedAt = now()
    }

    /** @return the position to seek to, in seconds, when the video was left off there */
    fun onMedia(media: MediaState): Double? {
        val page = page ?: return null
        val old = this.media
        this.media = media
        if (old != null && old.source != media.source) {
            //an ad, then the film: another video
            pending = true
            going = false
            pendingSince = now()
        }
        val duration = media.duration
        if (media.live || media.drm || duration == null || duration < WatchPositions.MIN_DURATION) return null
        val position = media.positionAt(now())
        if (pending) {
            if (position < WatchPositions.MIN_POSITION && now() - pendingSince < delay) return null
            pending = false
            savedAt = now()
            if (position >= WatchPositions.MIN_POSITION) return null
            return positions()?.find(page, duration)?.also { going = true }
        }
        if (position >= WatchPositions.MIN_POSITION) going = false
        if ((old?.playing == true && !media.playing) || now() - savedAt >= SAVE_INTERVAL_MS) save()
        return null
    }

    /** Keeps where the video is now */
    fun save() {
        val page = page ?: return
        val media = media ?: return
        val duration = media.duration ?: return
        if (pending || going || media.live || media.drm) return
        savedAt = now()
        positions()?.save(page, media.positionAt(now()), duration)
    }

    fun close() {
        save()
        page = null
        media = null
        pending = false
    }

    companion object {
        const val SAVE_INTERVAL_MS = 10_000L
        /** The delay for the player of a page: after the rules gave the video to the built-in player or not */
        const val PAGE_DELAY_MS = 2500L
    }
}
