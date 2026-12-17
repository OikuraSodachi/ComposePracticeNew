package com.todokanai.composepracticenew.model

sealed interface OperationKind {

    data class Tracked(val type: FileOperationType) : OperationKind

    /**
     * 진행 표시·보호 없이 바로 끝나는 작업.
     * @param name 작업이 만들거나 바꾸려던 이름(새 폴더 이름, 바꿀 새 이름)
     */
    data class Instant(val operation: InstantOperation, val name: String) : OperationKind
}

enum class InstantOperation {
    RENAME,

    MAKE_FOLDER,
}
