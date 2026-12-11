package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.archiveSelectionSummaryOf
import com.todokanai.composepracticenew.ui.model.archiveSizeInfoOf
import com.todokanai.inputpolicy.LatestLauncher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

class ArchiveInfoStateHolder(
    scope: CoroutineScope,
    private val defaultDispatcher: CoroutineDispatcher,
    private val archiveName: String,
    private val folderNames: () -> List<String>,
    private val loadedFolder: (names: List<String>) -> ArchiveFolder?,
    private val selectedKeys: () -> Set<ArchiveEntryKey>?,
) {

    private val _summary = MutableStateFlow<SelectionSummary?>(null)

    val summary: StateFlow<SelectionSummary?> = _summary.asStateFlow()

    private val loading = LatestLauncher(scope)

    fun show() {
        val keys = selectedKeys() ?: return
        val names = folderNames()
        val folder = loadedFolder(names) ?: return
        val selected = folder.entries.filter { it.key in keys }
        _summary.value = archiveSelectionSummaryOf(selected, archiveName, names)
        loading.launch {
            // 고른 폴더 아래 모든 항목을 훑으므로 큰 압축 파일에서도 화면이 끊기지 않도록 메인 스레드 밖에서 센다
            val size = withContext(defaultDispatcher) { archiveSizeInfoOf(selected) }
            _summary.update { it?.withSize(size) }
        }
    }

    fun dismiss() {
        loading.cancel()
        _summary.value = null
    }
}
