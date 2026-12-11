package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem

/**
 * 편집·삭제 대상은 항목 자체가 아닌 id로 보관하고, 표시 시점에 목록에서 다시 찾는다(구성 변경 후 복원을 위해).
 */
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

/**
 * 대상이 저장된 데이터(원격 서버 id)라 복원 뒤에도 대상이 있다(#273).
 */
@Composable
fun rememberStorageDialogState() = rememberSaveable(saver = StorageDialogState.Saver) { StorageDialogState() }
