package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.DirectoryListing
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.SameStorageOperation
import com.todokanai.composepracticenew.ui.model.SelectionState
import com.todokanai.composepracticenew.ui.model.StorageKind
import com.todokanai.composepracticenew.ui.model.TransferMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SelectionStateHolder<Op : SameStorageOperation, T : TransferMode> : SelectionEditor {

    private val _state = MutableStateFlow<SelectionState<Op, T>>(SelectionState.Default)
    val state: StateFlow<SelectionState<Op, T>> = _state.asStateFlow()

    override fun startMultiSelect(first: FileHolderItem) { _state.value = SelectionState.MultiSelect(listOf(first)) }

    override fun add(item: FileHolderItem) = editSelection { selected -> if (selected.any { it.path == item.path }) selected else selected + item }

    override fun remove(item: FileHolderItem) = editSelection { selected -> selected.filterNot { it.path == item.path } }

    override fun replaceSelection(items: List<FileHolderItem>) = editSelection { items.distinctBy { it.path } }

    fun retainListed(listed: List<FileHolderItem>) {
        val listedByPath = listed.associateBy { it.path }
        editSelection { selected -> selected.mapNotNull { listedByPath[it.path] } }
    }

    fun endMultiSelect() {
        _state.update { current -> if (current is SelectionState.MultiSelect) SelectionState.Default else current }
    }

    fun followListing(listing: DirectoryListing, storage: StorageKind) {
        when (listing) {
            is DirectoryListing.Loaded -> retainListed(selectedIn(listing, storage))
            is DirectoryListing.Loading -> Unit
            DirectoryListing.NoPath, is DirectoryListing.Failed -> endMultiSelect()
        }
    }

    private fun selectedIn(listing: DirectoryListing.Loaded, storage: StorageKind): List<FileHolderItem> {
        val current = state.value as? SelectionState.MultiSelect ?: return emptyList()
        val selectedPaths = current.selected.mapTo(HashSet()) { it.path }
        return FileHolderItem.fromList(listing.items.filter { it.path in selectedPaths }, storage)
    }

    fun enterOperation(operation: Op) {
        _state.update { current ->
            if (current is SelectionState.MultiSelect) SelectionState.Operation(operation, current.selected) else current
        }
    }

    fun receive(transfer: T) { _state.value = SelectionState.Receiving(transfer) }

    override fun submit(): SubmittedSelection? {
        var submitted: SubmittedSelection? = null
        _state.update { current ->
            val items = submittableItems(current)
            submitted = items?.let(::Submitted)
            if (items == null) current else SelectionState.Default
        }
        return submitted
    }

    override fun submitSingle(): SubmittedItem? {
        var submitted: SubmittedItem? = null
        _state.update { current ->
            val item = submittableItems(current)?.singleOrNull()
            submitted = item?.let(::SubmittedSingle)
            if (item == null) current else SelectionState.Default
        }
        return submitted
    }

    private fun submittableItems(state: SelectionState<Op, T>): List<FileHolderItem>? = when (state) {
        is SelectionState.MultiSelect, is SelectionState.Operation -> state.selected.takeIf { it.isNotEmpty() }
        SelectionState.Default, is SelectionState.Receiving -> null
    }

    fun takeReceiving(): SelectionState.Receiving<T>? {
        var taken: SelectionState.Receiving<T>? = null
        _state.update { current ->
            taken = current as? SelectionState.Receiving
            if (taken == null) current else SelectionState.Default
        }
        return taken
    }

    fun restoreReceiving(receiving: SelectionState.Receiving<T>) {
        _state.update { current -> if (current == SelectionState.Default) receiving else current }
    }

    override fun reset() { _state.value = SelectionState.Default }

    fun discardReceiving(matches: (T) -> Boolean) {
        _state.update { current -> if (current is SelectionState.Receiving && matches(current.transfer)) SelectionState.Default else current }
    }

    private fun editSelection(edit: (List<FileHolderItem>) -> List<FileHolderItem>) {
        _state.update { current ->
            if (current is SelectionState.MultiSelect) SelectionState.MultiSelect(edit(current.selected)) else current
        }
    }

    private class Submitted(override val items: List<FileHolderItem>) : SubmittedSelection

    private class SubmittedSingle(override val item: FileHolderItem) : SubmittedItem
}

sealed interface SubmittedItem {
    val item: FileHolderItem
}

sealed interface SubmittedSelection {
    val items: List<FileHolderItem>
}
