package com.phlox.tvwebbrowser.player

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

/**
 * Where the videos of pages were left off (the main profile only, never in the incognito mode), in a preferences file
 * of its own that is left out of backups. A video is told by its page and its length: the addresses of streams change
 * with each visit. The address of the page is kept as a hash. The positions are part of the history: they are deleted
 * with it ([com.phlox.tvwebbrowser.data.HistoryRepository]).
 */
class WatchPositions(private val prefs: SharedPreferences) {
    constructor(context: Context) : this(context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE))

    private class Entry(val position: Double, val duration: Double, val at: Long)

    /** Where the video of [page] with this [duration] was left off, in seconds; null to start from the beginning */
    fun find(page: String, duration: Double): Double? =
        entry(keyOf(page))?.takeIf { isSame(it, duration) }?.position

    /** Keeps the [position]; a video at its start or its end has none to go back to */
    fun save(page: String, position: Double, duration: Double, now: Long = System.currentTimeMillis()) {
        if (duration < MIN_DURATION) return
        val key = keyOf(page)
        if (position < MIN_POSITION || position > duration - max(MIN_LEFT, duration * CREDITS)) {
            //only of this video: another one of the page keeps its position
            if (entry(key)?.let { isSame(it, duration) } == true) prefs.edit().remove(key).apply()
            return
        }
        val editor = prefs.edit().putString(key, "${position.toLong()}|$duration|$now")
        if (!prefs.contains(key) && prefs.all.size >= MAX_ENTRIES) {
            prefs.all.keys.minByOrNull { entry(it)?.at ?: 0L }?.let { editor.remove(it) }
        }
        editor.apply()
    }

    fun remove(pages: Collection<String>) {
        val editor = prefs.edit()
        pages.forEach { editor.remove(keyOf(it)) }
        editor.apply()
    }

    /** Deletes the positions kept before [time] */
    fun trim(time: Long) {
        val old = prefs.all.keys.filter { (entry(it)?.at ?: 0L) < time }
        if (old.isEmpty()) return
        val editor = prefs.edit()
        old.forEach { editor.remove(it) }
        editor.apply()
    }

    fun clear() = prefs.edit().clear().apply()

    private fun entry(key: String): Entry? {
        val parts = prefs.getString(key, null)?.split('|') ?: return null
        if (parts.size != 3) return null
        return Entry(parts[0].toDoubleOrNull() ?: return null, parts[1].toDoubleOrNull() ?: return null,
            parts[2].toLongOrNull() ?: return null)
    }

    private fun isSame(entry: Entry, duration: Double) = abs(entry.duration - duration) <= DURATION_TOLERANCE

    companion object {
        const val FILE = "watch_positions"
        /** Seconds: shorter videos (ads, clips) start from the beginning */
        const val MIN_DURATION = 300.0
        const val MIN_POSITION = 30.0
        /** The end of a video: at least these seconds, or this part of it (the credits) */
        private const val MIN_LEFT = 60.0
        private const val CREDITS = 0.03
        private const val DURATION_TOLERANCE = 2.0
        const val MAX_ENTRIES = 200

        /** The fragment tells no other page, unless the site keeps its routes there ("#/film/2") */
        private fun keyOf(page: String): String {
            val fragment = page.substringAfter('#', "")
            val address = if (fragment.startsWith("/") || fragment.startsWith("!")) page else page.substringBefore('#')
            return MessageDigest.getInstance("SHA-256").digest(address.toByteArray()).take(16)
                .joinToString("") { "%02x".format(it) }
        }
    }
}
