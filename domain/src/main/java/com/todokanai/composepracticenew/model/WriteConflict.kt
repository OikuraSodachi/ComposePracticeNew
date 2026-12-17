package com.todokanai.composepracticenew.model

/** @param folderPath 겹친 항목이 놓인 폴더의 경로(표시용) */
data class WriteConflict(
    val name: String,
    val folderPath: String,
    val kind: WriteConflictKind,
)

enum class WriteConflictKind(val canProceed: Boolean) {
    /** 파일 자리에 파일이 있다. 진행하면 덮어쓴다. */
    FILE(canProceed = true),
    /** 폴더 자리에 폴더가 있다. 진행하면 두 폴더를 합치고, 안쪽 항목은 다시 하나씩 판정한다. */
    FOLDER(canProceed = true),
    /** 파일과 폴더가 엇갈려 있다. 한쪽을 다른 쪽으로 바꿀 수 없으므로 건너뛰기만 할 수 있다. */
    TYPE_MISMATCH(canProceed = false),
}

enum class ConflictChoice {
    /** 파일은 덮어쓰고, 폴더는 합친다. [WriteConflictKind.canProceed]인 겹침에만 쓴다. */
    PROCEED,
    /** 이 항목(폴더면 그 안쪽 전체)을 쓰지 않고 다음 항목으로 넘어간다. */
    SKIP,
}

sealed interface ConflictAnswer {
    /** @param applyToRest true면 같은 작업에서 같은 종류([WriteConflictKind])의 남은 겹침에도 묻지 않고 같은 처리를 쓴다 */
    data class Choose(val choice: ConflictChoice, val applyToRest: Boolean) : ConflictAnswer

    /** 작업을 취소한다. 이미 쓴 항목은 그대로 둔다. */
    data object Cancel : ConflictAnswer
}

data class ConflictQuestion(
    override val id: Long,
    override val operationType: FileOperationType,
    val conflict: WriteConflict,
) : OperationQuestion
