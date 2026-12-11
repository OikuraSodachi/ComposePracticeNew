package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.model.ConflictAnswer as DomainConflictAnswer
import com.todokanai.composepracticenew.model.ConflictQuestion as DomainConflictQuestion

@Immutable
data class ConflictQuestion(
    override val id: Long,
    val operationType: FileOperationType,
    val name: String,
    val folderPath: String,
    val kind: WriteConflictKind,
) : OperationQuestion {
    companion object {
        fun from(question: DomainConflictQuestion) = ConflictQuestion(
            id = question.id,
            operationType = question.operationType,
            name = question.conflict.name,
            folderPath = question.conflict.folderPath,
            kind = question.conflict.kind,
        )
    }
}

sealed interface ConflictAnswer {
    fun toDomain(): DomainConflictAnswer

    /**
     * 이 겹침을 [choice]대로 처리한다.
     * @param applyToRest true면 같은 작업에서 같은 종류의 남은 겹침에도 묻지 않고 같은 처리를 쓴다
     */
    data class Choose(val choice: ConflictChoice, val applyToRest: Boolean) : ConflictAnswer {
        override fun toDomain() = DomainConflictAnswer.Choose(choice, applyToRest)
    }

    /** 작업을 취소한다. 이미 쓴 항목은 그대로 둔다. */
    data object Cancel : ConflictAnswer {
        override fun toDomain() = DomainConflictAnswer.Cancel
    }
}
