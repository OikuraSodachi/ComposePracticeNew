package com.todokanai.composepracticenew.navigation

import android.net.Uri
import com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel

object NavDestinations {
    const val STORAGE = "storage"
    const val FILE_BROWSER_GRAPH = "fileBrowserGraph"
    const val FILE_LIST = "fileList"
    const val REMOTE_FILE_LIST = "remoteFileList"
    const val SETTINGS = "settings"
    const val ARCHIVE_VIEW = "archiveView/{${ArchiveViewViewModel.ARG_ARCHIVE_PATH}}"

    fun archiveView(archivePath: String): String = "archiveView/${Uri.encode(archivePath)}"
}

enum class NavScreen(val route: String) {
    STORAGE(NavDestinations.STORAGE),
    FILE_LIST(NavDestinations.FILE_LIST),
    REMOTE_FILE_LIST(NavDestinations.REMOTE_FILE_LIST),
    ARCHIVE_VIEW(NavDestinations.ARCHIVE_VIEW),
    SETTINGS(NavDestinations.SETTINGS);

    companion object {
        fun of(route: String?): NavScreen? = entries.firstOrNull { it.route == route }
    }
}
