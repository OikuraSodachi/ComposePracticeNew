package com.todokanai.composepracticenew.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class ScreenDialogViewModelTest {

    private val viewModel = ScreenDialogViewModel()

    @Test
    fun `같은 종류의 상태를 다시 얻으면 열려 있던 다이얼로그가 이어진다`() {
        val first = viewModel.stateOf(OptionDialogState::class.java, ::OptionDialogState)
        first.openNewFolder("/folder")

        val second = viewModel.stateOf(OptionDialogState::class.java, ::OptionDialogState)

        assertSame(first, second)
        assertEquals("/folder", second.newFolderTarget)
    }

    @Test
    fun `한 화면에서 얻은 다른 종류의 상태는 서로 섞이지 않는다`() {
        val option = viewModel.stateOf(OptionDialogState::class.java, ::OptionDialogState)
        val button = viewModel.stateOf(BottomButtonDialogState::class.java, ::BottomButtonDialogState)
        option.openNewFolder("/folder")
        button.openCompress("/target")

        option.dismissAll()

        assertNull(option.newFolderTarget)
        assertEquals("/target", button.compressTarget)
    }
}
