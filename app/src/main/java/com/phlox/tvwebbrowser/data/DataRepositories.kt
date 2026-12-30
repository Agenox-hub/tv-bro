package com.phlox.tvwebbrowser.data

import com.phlox.tvwebbrowser.player.WatchPositions
import com.phlox.tvwebbrowser.singleton.AppDatabase

/**
 * Repositories of one database: the app and the UI get the stored data only through them.
 */
class DataRepositories(val database: AppDatabase, watchPositions: WatchPositions? = null) {
    val hostConfigs = HostConfigRepository(database.hostsDao())
    val tabs = TabsRepository(database.tabsDao())
    val history = HistoryRepository(database.historyDao(), watchPositions)
    val favorites = FavoritesRepository(database.favoritesDao())
    val downloads = DownloadsRepository(database.downloadDao())
}
