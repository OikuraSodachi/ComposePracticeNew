package com.todokanai.composepracticenew.ui.model

/**
 * 선택 목록은 다중 선택·같은 저장소 작업 상태에만, 전송 대기 목록은 전송 목적지 상태에만 있으므로 "기본 모드인데 선택이 남은" 상태나 "전송 목적지인데 이 화면의 선택이 남은" 상태를 만들 수 없다.
 */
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

    /**
     * 작업 대상을 [transfer]가 들고 있는 것은 다른 저장소의 항목, 압축 파일 안에서 고른 항목처럼 전송마다 대상의 모양이 달라 전송이 직접 갖기 때문이다.
     */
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

fun SelectionState<Nothing, Nothing>.pickerMode(): SelectMode = when (this) {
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
