package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.ui.model.AttributesInfo
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SelectionSummary
import com.todokanai.composepracticenew.ui.model.SizeInfo
import com.todokanai.composepracticenew.usecase.FileInfoUseCase
import com.todokanai.inputpolicy.LatestLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class FileInfoViewModel @Inject constructor(
    private val fileInfoUseCase: FileInfoUseCase
) : ViewModel() {

    private val _summary = MutableStateFlow<SelectionSummary?>(null)
    val summary: StateFlow<SelectionSummary?> = _summary.asStateFlow()

    private val loading = LatestLauncher(viewModelScope)

    fun show(items: List<FileHolderItem>) {
        _summary.value = SelectionSummary.loading(items, locationOf = { fileInfoUseCase.locationOf(it.toDomain()) })
        loading.launch {
            coroutineScope {
                launch { loadSize(items) }
                items.singleOrNull()?.let { launch { loadAttributes(it) } }
            }
        }
    }

    fun dismiss() {
        loading.cancel()
        _summary.value = null
    }

    private suspend fun loadSize(items: List<FileHolderItem>) {
        val size = SizeInfo.from(fileInfoUseCase.measureSize(items.map { it.toDomain() }))
        _summary.update { it?.withSize(size) }
    }

    private suspend fun loadAttributes(item: FileHolderItem) {
        val result = fileInfoUseCase.readAttributes(item.toDomain())
        _summary.update { summary -> withSingle(summary) { it.copy(attributes = AttributesInfo.from(result, item.name)) } }
        if (isDirectory(result)) loadChildCount(item)
    }

    private suspend fun loadChildCount(directory: FileHolderItem) {
        _summary.update { summary -> withSingle(summary) { it.copy(childCount = ChildCountInfo.Loading) } }
        val count = ChildCountInfo.from(fileInfoUseCase.countChildren(directory.toDomain()))
        _summary.update { summary -> withSingle(summary) { it.copy(childCount = count) } }
    }

    private fun isDirectory(result: IoResult<ItemAttributes>): Boolean = result is IoResult.Success && result.value.isDirectory

    private fun withSingle(summary: SelectionSummary?, change: (SelectionSummary.Single) -> SelectionSummary.Single): SelectionSummary? =
        if (summary is SelectionSummary.Single) change(summary) else summary
}
