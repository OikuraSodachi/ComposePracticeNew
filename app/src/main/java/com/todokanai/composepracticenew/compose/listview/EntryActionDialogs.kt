package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 대상은 coordinator의 선택 목록이라 플래그만 보관한다.
 */
class EntryActionDialogs(private val beginOpening: () -> Unit) {
    var renameDialog by mutableStateOf(false); private set
    var deleteDialog by mutableStateOf(false); private set

    fun openRename()    { beginOpening(); renameDialog = true }
    fun dismissRename() { renameDialog = false }

    fun openDelete()    { beginOpening(); deleteDialog = true }
    fun dismissDelete() { deleteDialog = false }

    fun dismissAll() {
        renameDialog = false
        deleteDialog = false
    }
}
