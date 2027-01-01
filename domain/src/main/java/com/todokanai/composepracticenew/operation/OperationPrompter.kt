package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.model.ConflictAnswer
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.model.QuestionRequest
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.OperationQuestionAsker
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

internal val MAX_QUESTION_ANSWER_WAIT: Duration = 6.hours

internal interface OperationPrompts : WriteConflictResolver, ArchivePasswordProvider

internal class OperationPrompter(
    private val operationType: FileOperationType,
    private val questions: OperationQuestionAsker,
    private val onAwaiting: (QuestionKind) -> Unit,
    private val onAnswered: () -> Unit,
) : OperationPrompts {

    private val remembered = mutableMapOf<WriteConflictKind, ConflictChoice>()

    override suspend fun resolve(conflict: WriteConflict): ConflictChoice =
        remembered[conflict.kind] ?: choiceFromUser(conflict)

    override suspend fun passwordFor(archiveName: String, prompt: ArchivePasswordPrompt): ArchivePassword =
        when (val answer = awaitAnswer(QuestionRequest.ArchivePassword(archiveName, prompt))) {
            PasswordAnswer.Cancel -> throw CancellationException("비밀번호 질문에서 작업을 취소함")
            is PasswordAnswer.Enter -> answer.password
        }

    private suspend fun choiceFromUser(conflict: WriteConflict): ConflictChoice =
        when (val answer = awaitAnswer(QuestionRequest.Conflict(conflict))) {
            ConflictAnswer.Cancel -> throw CancellationException("충돌 질문에서 작업을 취소함")
            is ConflictAnswer.Choose -> answer.choice.also { choice ->
                check(choice == ConflictChoice.SKIP || conflict.kind is WriteConflictKind.Proceedable) { "${conflict.kind} 겹침은 건너뛰기만 할 수 있습니다" }
                if (answer.applyToRest) remembered[conflict.kind] = choice
            }
        }

    private suspend fun <A : Any> awaitAnswer(request: QuestionRequest<A>): A {
        onAwaiting(request.kind)
        val answer = withTimeoutOrNull(MAX_QUESTION_ANSWER_WAIT) { questions.ask(operationType, request) } ?: throw UnansweredQuestion(request.kind, request.name)
        onAnswered()
        return answer
    }
}

internal class UnansweredQuestion(val kind: QuestionKind, val name: String) :
    CancellationException("작업 질문에 답이 없어 작업을 멈춤: $name")
