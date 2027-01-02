package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.ItemClickAction
import com.todokanai.composepracticenew.ui.model.ItemClickAction.IGNORE
import com.todokanai.composepracticenew.ui.model.ItemClickAction.OPEN
import com.todokanai.composepracticenew.ui.model.ItemClickAction.TOGGLE
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.PickerSelectMode
import com.todokanai.composepracticenew.ui.model.RemoteSelectMode
import com.todokanai.composepracticenew.ui.model.SelectMode
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.model.clickActionOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ItemClickActionTest {

    private val folder = item("/storage/0/music", isDirectory = true)
    private val file = item("/storage/0/song.mp3", isDirectory = false)

    @Test
    fun `로컬 기본 모드에서는 폴더와 파일을 모두 연다`() {
        assertEquals(listOf(OPEN, OPEN), actions(SelectMode.Default))
    }

    @Test
    fun `로컬 다중 선택 중에는 폴더와 파일을 모두 토글한다`() {
        assertEquals(listOf(TOGGLE, TOGGLE), actions(SelectMode.MultiSelect))
    }

    @Test
    fun `로컬 목적지 확인 중에는 폴더만 연다`() {
        val confirmModes = listOf(
            SelectMode.LocalOperation.Copy, SelectMode.LocalOperation.Move, SelectMode.LocalOperation.Unzip,
            SelectMode.LocalOperation.UnzipHere, SelectMode.Download(emptyList()), SelectMode.ArchiveCopy(archiveSelection)
        )
        confirmModes.forEach { assertEquals("$it", listOf(OPEN, IGNORE), actions(it)) }
    }

    @Test
    fun `원격 다중 선택 중에는 폴더와 파일을 모두 토글한다`() {
        assertEquals(listOf(TOGGLE, TOGGLE), remoteActions(SelectMode.MultiSelect))
    }

    @Test
    fun `원격 기본 모드와 업로드 목적지 확인 중에는 폴더만 연다`() {
        listOf(SelectMode.Default, SelectMode.Upload(emptyList())).forEach {
            assertEquals("$it", listOf(OPEN, IGNORE), remoteActions(it))
        }
    }

    @Test
    fun `고르는 화면의 기본 모드에서는 폴더를 열고 파일을 토글한다`() {
        assertEquals(listOf(OPEN, TOGGLE), pickerActions(SelectMode.Default))
    }

    @Test
    fun `고르는 화면의 다중 선택 중에는 폴더와 파일을 모두 토글한다`() {
        assertEquals(listOf(TOGGLE, TOGGLE), pickerActions(SelectMode.MultiSelect))
    }

    private fun actions(mode: LocalSelectMode): List<ItemClickAction> = listOf(mode.clickActionOf(folder), mode.clickActionOf(file))

    private fun remoteActions(mode: RemoteSelectMode): List<ItemClickAction> = listOf(mode.clickActionOf(folder), mode.clickActionOf(file))

    private fun pickerActions(mode: PickerSelectMode): List<ItemClickAction> = listOf(mode.clickActionOf(folder), mode.clickActionOf(file))

    private fun item(path: String, isDirectory: Boolean) = FileHolderItem(
        path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), size = null, lastModified = "",
        sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.LOCAL
    )
}
