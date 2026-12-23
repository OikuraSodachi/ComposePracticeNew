package com.todokanai.composepracticenew.ui.model

sealed interface SelectionState<out Op : SameStorageOperation, out T : TransferMode> {

    val selected: List<FileHolderItem>

    data object Default : SelectionState<Nothing, Nothing> {
        override val selected: List<FileHolderItem> get() = emptyList()
    }

    data class MultiSelect(override val selected: List<FileHolderItem>) : SelectionState<Nothing, Nothing>

    data class Operation<out O : SameStorageOperation>(
        val operation: O,
        override val selected: List<FileHolderItem>
    ) : SelectionState<O, Nothing>

    data class Receiving<out R : TransferMode>(val transfer: R) : SelectionState<Nothing, R> {
        override val selected: List<FileHolderItem> get() = emptyList()
    }
}

fun SelectionState<SelectMode.LocalOperation, LocalTransferMode>.localMode(): LocalSelectMode = when (this) {
    SelectionState.Default -> SelectMode.Default
    is SelectionState.MultiSelect -> SelectMode.MultiSelect
    is SelectionState.Operation -> operation
    is SelectionState.Receiving -> transfer
}

fun SelectionState<Nothing, Nothing>.pickerMode(): PickerSelectMode = when (this) {
    SelectionState.Default -> SelectMode.Default
    is SelectionState.MultiSelect -> SelectMode.MultiSelect
    is SelectionState.Operation -> operation
    is SelectionState.Receiving -> transfer
}

fun SelectionState<Nothing, SelectMode.Upload>.remoteMode(): RemoteSelectMode = when (this) {
    SelectionState.Default -> SelectMode.Default
    is SelectionState.MultiSelect -> SelectMode.MultiSelect
    is SelectionState.Operation -> operation
    is SelectionState.Receiving -> transfer
}
