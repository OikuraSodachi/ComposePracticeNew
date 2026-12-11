package com.todokanai.composepracticenew.navigation

import android.net.Uri
import com.todokanai.composepracticenew.viewmodel.ArchiveViewViewModel

object NavDestinations {
    const val STORAGE = "storage"
    const val FILE_BROWSER_GRAPH = "fileBrowserGraph"
    const val FILE_LIST = "fileList"
    const val REMOTE_FILE_LIST = "remoteFileList"
    const val ARCHIVE_VIEW = "archiveView/{${ArchiveViewViewModel.ARG_ARCHIVE_PATH}}"

    /** [archivePath] 압축 파일의 내용 보기 화면으로 가는 route를 만든다. 경로의 '/'가 route 구분으로 읽히지 않도록 인코딩한다. */
    fun archiveView(archivePath: String): String = "archiveView/${Uri.encode(archivePath)}"
}
