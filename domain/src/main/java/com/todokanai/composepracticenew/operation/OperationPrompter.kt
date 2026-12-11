package com.todokanai.composepracticenew.operation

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

/** 작업 질문 하나에 답을 기다리는 최대 시간. 넘으면 작업을 실패로 끝낸다 — 답하지 않는 질문이 작업을 끝없이 붙잡지 않도록. */
internal val MAX_QUESTION_ANSWER_WAIT: Duration = 6.hours

/** 충돌만 묻는 작업에는 [WriteConflictResolver]만 넘긴다 — 비밀번호를 묻지 않는 작업의 계약이 비밀번호 통로에 묶이지 않도록. */
interface OperationPrompts : WriteConflictResolver, ArchivePasswordProvider

/** 작업은 항목을 차례로 처리하므로 한 번에 하나만 묻는다. */
internal class OperationPrompter(
    private val operationType: FileOperationType,
    private val questions: OperationQuestionAsker,
    private val onAwaiting: (QuestionKind) -> Unit,
    private val onAnswered: () -> Unit,
) : OperationPrompts {

    private val remembered = mutableMapOf<WriteConflictKind, ConflictChoice>()

    override suspend fun resolve(conflict: WriteConflict): ConflictChoice =
        remembered[conflict.kind] ?: choiceFromUser(conflict)

    override suspend fun passwordFor(archiveName: String, prompt: ArchivePasswordPrompt): String =
        when (val answer = awaitAnswer(QuestionRequest.ArchivePassword(archiveName, prompt))) {
            PasswordAnswer.Cancel -> throw CancellationException("비밀번호 질문에서 작업을 취소함")
            is PasswordAnswer.Enter -> answer.password
        }

    private suspend fun choiceFromUser(conflict: WriteConflict): ConflictChoice =
        when (val answer = awaitAnswer(QuestionRequest.Conflict(conflict))) {
            ConflictAnswer.Cancel -> throw CancellationException("충돌 질문에서 작업을 취소함")
            is ConflictAnswer.Choose -> answer.choice.also { choice ->
                check(choice == ConflictChoice.SKIP || conflict.kind.canProceed) { "${conflict.kind} 겹침은 건너뛰기만 할 수 있습니다" }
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

/**
 * 작업 질문에 [MAX_QUESTION_ANSWER_WAIT] 동안 답이 없어 작업을 멈춘다. 작업 구현이 취소와 같은 길로 멈추도록 CancellationException이며, [FileOperationOrchestrator]가 받아 취소가 아닌 실패로 알린다.
 */
internal class UnansweredQuestion(val kind: QuestionKind, val name: String) :
    CancellationException("작업 질문에 답이 없어 작업을 멈춤: $name")
