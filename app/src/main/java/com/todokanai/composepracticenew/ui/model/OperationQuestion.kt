package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.ArchivePassword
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

    data class Enter(val password: String) : PasswordAnswer {
        override fun toDomain() = DomainPasswordAnswer.Enter(ArchivePassword(password))

        override fun toString(): String = "Enter(password=***)"
    }

    data object Cancel : PasswordAnswer {
        override fun toDomain() = DomainPasswordAnswer.Cancel
    }
}
