package com.todokanai.composepracticenew.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class BottomButtonDialogState : ScreenDialogState() {
    var compressTarget by mutableStateOf<String?>(null); private set
    val entryActions = EntryActionDialogs(::beginOpening)

    fun openCompress(folder: String) { beginOpening(); compressTarget = folder }
    fun dismissCompress() { compressTarget = null }

    override fun dismissAll() {
        compressTarget = null
        entryActions.dismissAll()
    }
}
