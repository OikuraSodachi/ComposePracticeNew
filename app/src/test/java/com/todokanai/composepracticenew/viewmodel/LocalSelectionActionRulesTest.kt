package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.GrantedProtection
import com.todokanai.composepracticenew.NoOpFailureRecorder
import com.todokanai.composepracticenew.NoOpNotifier
import com.todokanai.composepracticenew.RecordingOperationNotices
import com.todokanai.composepracticenew.RecordingProgressReporter
import com.todokanai.composepracticenew.UnexpectedQuestions
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSelectionActionRulesTest {

    private val notices = RecordingOperationNotices()
    private val rules = zipOnlySelectionActionRules(
        FileOperationOrchestrator(
            NoOpNotifier, RecordingProgressReporter(), notices, GrantedProtection, UnexpectedQuestions, NoOpFailureRecorder, CoroutineScope(Dispatchers.Unconfined)
        ),
        notices,
        GatedLocalNavigator().let { FileNavigatorUseCase(it, it) },
    )

    @Test
    fun `압축 파일은 첫 항목의 부모 폴더에 만든다`() {
        assertEquals("/s/music", multiSelect(item("/s/music/a.mp3"), item("/s/b.mp3")).compressFolder)
    }

    @Test
    fun `항목이 없거나 첫 항목의 부모를 정할 수 없으면 만들 폴더가 없다`() {
        assertNull(multiSelect().compressFolder)
        assertNull(multiSelect(item("/", isDirectory = true)).compressFolder)
    }

    @Test
    fun `압축 해제 판별은 선택 목록 전체로 한다`() {
        assertTrue(multiSelect(item("/s/a.zip")).canUnzip)
        assertFalse(multiSelect(item("/s/a.zip"), item("/s/b.txt")).canUnzip)
        assertFalse(multiSelect(item("/s/a.zip"), item("/s/dir", isDirectory = true)).canUnzip)
    }

    @Test
    fun `다중 선택이 아니면 가능한 작업이 없다`() {
        val zip = listOf(item("/s/a.zip"))

        assertEquals(LocalSelectionActions.None, rules.actionsFor(SelectionState.Default))
        assertEquals(LocalSelectionActions.None, rules.actionsFor(SelectionState.Operation(SelectMode.LocalOperation.Copy, zip)))
        assertEquals(LocalSelectionActions.None, rules.actionsFor(SelectionState.Receiving(SelectMode.Download(zip))))
    }

    private fun multiSelect(vararg items: FileHolderItem) = rules.actionsFor(SelectionState.MultiSelect(items.toList()))

    private fun item(path: String, isDirectory: Boolean = false) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), size = "", lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.REMOTE)
}
