package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.viewmodel.EntryNamingStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import com.todokanai.composepracticenew.model.FileHolderItem as DomainFileHolderItem

class EntryNamingRenameTest {

    private val nav = FakeFileNavigator()

    private val holder = EntryNamingStateHolder(
        scope = CoroutineScope(Dispatchers.Unconfined),
        validateEntryName = { _, _ -> emptySet() },
        renameOverwriteOf = { RenameOverwrite.STORAGE_DEFINED },
        conflictCheckUseCase = ConflictCheckUseCase(RecordingOperationNotices(), ExactNameMatching),
        folder = FileNavigatorUseCase(nav, nav),
        folderNames = object : NewFolderNameDefaults {
            override val defaultNewFolderName = "새 폴더"
        },
    )

    private val target = item("/s/a.txt", isDirectory = false)

    @Test
    fun `종류가 다른 같은 이름은 입력 오류로 보이고 같은 종류는 오류가 아니다`() {
        showFolder()

        assertEquals(setOf(FileNameError.EXISTS_AS_OTHER_TYPE), holder.validateRename(target, "dir"))
        assertEquals(emptySet<FileNameError>(), holder.validateRename(target, "b.txt"))
    }

    @Test
    fun `같은 종류의 같은 이름이 있으면 확인을 기다리고 없으면 덮어쓰지 않는 실행을 즉시 한다`() {
        showFolder()
        val calls = mutableListOf<OnNameTaken>()

        holder.requestRename(target, "c.txt") { calls += it }
        holder.requestRename(target, "b.txt") { calls += it }

        assertEquals(listOf(OnNameTaken.FAIL), calls)
        assertEquals("b.txt", holder.pendingRename.value?.newName)
    }

    @Test
    fun `폴더 목록을 확인하지 못했으면 이름 변경을 실행하지 않는다`() {
        val request = nav.moveTo("/s")
        nav.directoryListing.value = DirectoryListing.Loading(request)
        val calls = mutableListOf<OnNameTaken>()

        holder.requestRename(target, "c.txt") { calls += it }

        assertEquals(emptyList<OnNameTaken>(), calls)
        assertNull(holder.pendingRename.value)
    }

    private fun showFolder() {
        val request = nav.moveTo("/s")
        nav.directoryListing.value = DirectoryListing.Loaded(
            request,
            listOf(domainItem("/s/a.txt", false), domainItem("/s/b.txt", false), domainItem("/s/dir", true)),
            unreadable = emptyList(),
        )
    }

    private fun domainItem(path: String, isDirectory: Boolean) =
        DomainFileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), sizeBytes = null, lastModifiedMillis = 0L)

    private fun item(path: String, isDirectory: Boolean) =
        FileHolderItem(path = path, isDirectory = isDirectory, name = path.substringAfterLast('/'), size = null, lastModified = "", sizeBytes = null, lastModifiedMillis = 0L, storage = StorageKind.LOCAL)
}
