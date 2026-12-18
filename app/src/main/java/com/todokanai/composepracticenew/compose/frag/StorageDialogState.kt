package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem

class StorageDialogState(
    showAddDialog: Boolean = false,
    editingId: Long? = null,
    deletingId: Long? = null
) {
    var showAddDialog by mutableStateOf(showAddDialog); private set
    var editingId     by mutableStateOf(editingId); private set
    var deletingId    by mutableStateOf(deletingId); private set

    fun openAdd()    { showAddDialog = true }
    fun dismissAdd() { showAddDialog = false }

    fun openEdit(item: RemoteStorageItem) { editingId = item.id }
    fun dismissEdit() { editingId = null }

    fun openDelete(item: RemoteStorageItem) { deletingId = item.id }
    fun dismissDelete() { deletingId = null }

    companion object {
        val Saver: Saver<StorageDialogState, Any> = listSaver(
            save = { listOf(it.showAddDialog, it.editingId, it.deletingId) },
            restore = {
                StorageDialogState(
                    showAddDialog = it[0] as Boolean,
                    editingId = it[1] as Long?,
                    deletingId = it[2] as Long?
                )
            }
        )
    }
}

@Composable
fun rememberStorageDialogState() = rememberSaveable(saver = StorageDialogState.Saver) { StorageDialogState() }
