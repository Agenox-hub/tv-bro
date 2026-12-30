package com.phlox.tvwebbrowser.browser

import androidx.core.net.toUri
import com.phlox.tvwebbrowser.Config

/** A card of the home screen of the TV interface; the user sets both parts (Settings, Search and home page) */
data class HomeShortcut(val name: String, val url: String) {
    val host: String get() = url.toUri().host?.removePrefix("www.") ?: ""

    /** The name the card shows: the host when the user gave none */
    val title: String get() = name.ifBlank { host }

    /** What the card draws while the site gives no icon sharp enough */
    enum class Glyph { SPORTS, FILM, LETTER }

    val glyph: Glyph get() = when (host) {
        DEFAULTS[0].host -> Glyph.SPORTS
        DEFAULTS[1].host -> Glyph.FILM
        else -> Glyph.LETTER
    }

    companion object {
        private val HOST_AND_PATH = Regex("""[^/?#:]+(:\d+)?([/?#].*)?""")

        /** The home screen has this many cards, in this order */
        val DEFAULTS = listOf(
            HomeShortcut("Pirlo TV", "https://pirlotv.la/main.php"),
            HomeShortcut("Cuevana", "https://cuevana3m.pro/"),
        )

        fun of(config: Config, index: Int): HomeShortcut = HomeShortcut(
            config.homeShortcutName(index) ?: DEFAULTS[index].name,
            config.homeShortcutUrl(index) ?: DEFAULTS[index].url)

        fun all(config: Config): List<HomeShortcut> = DEFAULTS.indices.map { of(config, it) }

        /** The address of the text typed in the settings: https when it has no scheme; null when it is no web address */
        fun urlOf(text: String): String? {
            val typed = text.trim()
            if (typed.isEmpty() || typed.any { it.isWhitespace() }) return null
            //"javascript:…" and the like are no hosts with a port
            if (!typed.contains("://") && !HOST_AND_PATH.matches(typed)) return null
            val url = if (typed.contains("://")) typed else "https://$typed"
            val uri = url.toUri()
            if (uri.scheme?.lowercase() !in setOf("http", "https") || uri.host.isNullOrEmpty()) return null
            return url
        }
    }
}
