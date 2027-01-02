package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.RenameOverwrite
import com.todokanai.composepracticenew.tools.NewFolderNameDefaults
import com.todokanai.composepracticenew.usecase.ConflictCheckUseCase
import com.todokanai.composepracticenew.usecase.FileNavigatorUseCase
import com.todokanai.composepracticenew.viewmodel.EntryNamingStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryNamingNewFolderTest {

    private val nav = FakeFileNavigator()

    private val validated = mutableListOf<Pair<String, NameLocation>>()

    private val holder = EntryNamingStateHolder(
        scope = CoroutineScope(Dispatchers.Unconfined),
        validateEntryName = { name, location -> validated += name to location; setOf(FileNameError.BLANK) },
        renameOverwriteOf = { RenameOverwrite.STORAGE_DEFINED },
        conflictCheckUseCase = ConflictCheckUseCase(RecordingOperationNotices(), ExactNameMatching),
        folder = FileNavigatorUseCase(nav, nav),
        folderNames = object : NewFolderNameDefaults {
            override val defaultNewFolderName = "새 폴더"
        },
    )

    @Test
    fun `새 폴더 대상은 현재 폴더를 따른다`() {
        assertNull(holder.newFolderTarget.value)

        nav.moveTo("/storage/0/music")

        assertEquals("/storage/0/music", holder.newFolderTarget.value)
    }

    @Test
    fun `새 폴더 이름 검증은 대상 폴더를 이름이 놓일 위치로 넘기고 규칙의 결과를 돌려준다`() {
        nav.moveTo("/storage/0/other")

        val errors = holder.validateNewFolderName(target = "/storage/0/music", name = "photos")

        assertEquals(listOf("photos" to NameLocation.NewIn("/storage/0/music")), validated)
        assertEquals(setOf(FileNameError.BLANK), errors)
    }
}
