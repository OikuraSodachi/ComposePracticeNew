package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.ConflictAnswer
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.QuestionRequest
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.operation.OperationProtection
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder

internal object GrantedProtection : OperationProtection {
    override suspend fun acquire(): IoResult<Unit> = IoResult.Done
}

internal object UnexpectedQuestions : OperationQuestionAsker {
    override suspend fun <A : Any> ask(operationType: FileOperationType, request: QuestionRequest<A>): A = when (request) {
        is QuestionRequest.Conflict -> throw AssertionError("예상하지 못한 충돌 질문: ${request.conflict}")
        is QuestionRequest.ArchivePassword -> throw AssertionError("예상하지 못한 비밀번호 질문: ${request.archiveName}")
    }
}

internal object NoOpFailureRecorder : UnexpectedFailureRecorder {
    override fun record(error: Throwable) {}
}
