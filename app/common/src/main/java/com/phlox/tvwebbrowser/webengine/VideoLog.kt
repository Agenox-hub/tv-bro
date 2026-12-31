package com.phlox.tvwebbrowser.webengine

/**
 * What happened to the last videos (which player, fullscreen, errors, no picture), for Settings, About: a TV gives no
 * other way to tell why a video stopped. A few lines in memory only, without addresses.
 */
object VideoLog {
    private const val MAX_LINES = 14
    private const val MAX_LENGTH = 120
    private val lines = ArrayDeque<String>()
    private var last = ""

    /** [text] may come from a page: one short line of it is kept */
    @Synchronized
    fun add(text: String, time: String = "%tT".format(System.currentTimeMillis())) {
        val line = text.filterNot { it.isISOControl() }.take(MAX_LENGTH)
        if (line == last) return
        last = line
        lines.addLast("$time  $line")
        if (lines.size > MAX_LINES) lines.removeFirst()
    }

    /** The latest last; empty if there was no video */
    @get:Synchronized
    val text: String get() = lines.joinToString("\n")

    @Synchronized
    fun clear() {
        lines.clear()
        last = ""
    }
}
