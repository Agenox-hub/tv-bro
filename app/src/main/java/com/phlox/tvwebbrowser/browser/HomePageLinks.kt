package com.phlox.tvwebbrowser.browser

import android.util.Log
import com.phlox.tvwebbrowser.Config
import com.phlox.tvwebbrowser.model.FavoriteItem
import com.phlox.tvwebbrowser.model.HomePageLink
import com.phlox.tvwebbrowser.data.FavoritesRepository
import com.phlox.tvwebbrowser.data.HistoryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Links shown on the built-in home page: bookmarks, latest or most visited history items.
 * The bookmarks are the ones right in the folder of [Config.homePageBookmarksFolder] (the Home page folder by
 * default, and when the chosen one is gone), in its order: a link's order is its place on the page, and the
 * page leaves out those it has no room for.
 */
class HomePageLinks(
    private val config: Config,
    private val history: HistoryRepository,
    private val favorites: FavoritesRepository
) {
    companion object {
        private const val TAG = "HomePageLinks"

        private val OLD_SUGGESTIONS = setOf("https://www.wikipedia.org", "https://www.reddit.com",
            "https://mytuner-radio.com/", "https://www.instagram.com", "https://www.imdb.com/", "https://www.ebay.com/",
            "https://itch.io/games/input-gamepad/platform-web", "https://www.bbc.com/news")
    }

    private val _links = MutableStateFlow<List<HomePageLink>>(emptyList())
    /** Can be read from any thread (home page scripts ask for it on a background thread) */
    val links: StateFlow<List<HomePageLink>> = _links.asStateFlow()

    suspend fun load() {
        Log.d(TAG, "load")
        if (config.homePageMode != Config.HomePageMode.HOME_PAGE) return
        when (config.homePageLinksMode) {
            Config.HomePageLinksMode.MOST_VISITED -> {
                _links.value = history.mostVisited()
                    .map { HomePageLink.fromHistoryItem(it) }
            }
            Config.HomePageLinksMode.LATEST_HISTORY -> {
                _links.value = history.lastPages(8)
                    .map { HomePageLink.fromHistoryItem(it) }
            }
            Config.HomePageLinksMode.BOOKMARKS -> {
                deleteOldSuggestions()
                val folder = favorites.existingFolder(config.homePageBookmarksFolder)
                val bookmarks = favorites.homePageLinkBookmarks(folder)
                _links.value = bookmarks.mapIndexed { i, item -> HomePageLink.fromBookmarkItem(item, i) }
            }
        }
    }

    /** The links that follow the removed one move up a place */
    suspend fun remove(link: HomePageLink) {
        _links.update { it - link }
        link.favoriteId?.let {
            favorites.delete(it)
        }
        load()
    }

    /**
     * Saves the bookmark edited (or created, if its id is 0: it goes after the others of the folder the page
     * shows) by the user and updates the links.
     */
    suspend fun onBookmarkEdited(item: FavoriteItem) {
        if (item.id == 0L) {
            favorites.add(item, favorites.existingFolder(config.homePageBookmarksFolder), last = true)
        } else {
            favorites.save(item)
        }
        load()
    }

    /** Older versions filled the home page with sites of their choice: they go, once, and those of the user stay */
    private suspend fun deleteOldSuggestions() {
        if (!config.initialBookmarksSuggestionsLoaded) return
        for (item in favorites.homePageBookmarks()) {
            if (item.url in OLD_SUGGESTIONS) favorites.delete(item)
        }
        config.initialBookmarksSuggestionsLoaded = false
    }
}
