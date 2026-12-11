package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.ConflictQuestion as DomainConflictQuestion
import com.todokanai.composepracticenew.model.OperationQuestion as DomainOperationQuestion
import com.todokanai.composepracticenew.model.PasswordAnswer as DomainPasswordAnswer
import com.todokanai.composepracticenew.model.PasswordQuestion as DomainPasswordQuestion

sealed interface OperationQuestion {
    val id: Long

    companion object {
        fun from(question: DomainOperationQuestion): OperationQuestion = when (question) {
            is DomainConflictQuestion -> ConflictQuestion.from(question)
            is DomainPasswordQuestion -> PasswordQuestion.from(question)
        }
    }
}

@Immutable
data class PasswordQuestion(
    override val id: Long,
    val operationType: FileOperationType,
    val archiveName: String,
    val prompt: ArchivePasswordPrompt,
) : OperationQuestion {
    companion object {
        fun from(question: DomainPasswordQuestion) = PasswordQuestion(
            id = question.id,
            operationType = question.operationType,
            archiveName = question.archiveName,
            prompt = question.prompt,
        )
    }
}

sealed interface PasswordAnswer {
    fun toDomain(): DomainPasswordAnswer

    /**
     * 입력한 비밀번호로 푼다.
     * @param password 입력한 비밀번호(비어 있지 않다)
     */
    data class Enter(val password: String) : PasswordAnswer {
        override fun toDomain() = DomainPasswordAnswer.Enter(password)

        // 비밀번호가 로그에 찍히지 않도록 내용을 숨긴다
        override fun toString(): String = "Enter(password=***)"
    }

    /** 작업을 취소한다. 이미 푼 항목은 그대로 둔다. */
    data object Cancel : PasswordAnswer {
        override fun toDomain() = DomainPasswordAnswer.Cancel
    }
}
