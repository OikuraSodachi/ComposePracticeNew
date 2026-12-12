package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ConflictAnswer
import com.todokanai.composepracticenew.model.ConflictQuestion
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationQuestion
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.model.PasswordQuestion
import com.todokanai.composepracticenew.model.QuestionRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** 질문을 사건이 아니라 상태로 둔다 — 보이는 화면이 없을 때 생긴 질문도 화면이 다시 보일 때 묻도록. */
@Singleton
class OperationQuestions @Inject constructor() : OperationQuestionAsker, OperationQuestionRepository {

    /** [entries]와 [lastIssuedId]를 한 단위로 바꾸는 잠금. 묻는 작업과 답하는 화면이 다른 스레드에서 부른다. */
    private val lock = Any()

    /** [lock] 안에서만 읽고 쓴다. */
    private var lastIssuedId = 0L

    /** [lock] 안에서만 읽고 쓴다. */
    private val entries = mutableListOf<Entry<*>>()

    /** [publish]만 바꾼다. */
    private val _current = MutableStateFlow<OperationQuestion?>(null)
    override val current: StateFlow<OperationQuestion?> = _current.asStateFlow()

    override suspend fun <A : Any> ask(operationType: FileOperationType, request: QuestionRequest<A>): A =
        submit { id -> questionOf(id, operationType, request) }

    override fun answerConflict(id: Long, answer: ConflictAnswer) = answer<ConflictQuestion, ConflictAnswer>(id, answer)

    override fun answerPassword(id: Long, answer: PasswordAnswer) = answer<PasswordQuestion, PasswordAnswer>(id, answer)

    private fun questionOf(id: Long, operationType: FileOperationType, request: QuestionRequest<*>): OperationQuestion = when (request) {
        is QuestionRequest.Conflict -> ConflictQuestion(id, operationType, request.conflict)
        is QuestionRequest.ArchivePassword -> PasswordQuestion(id, operationType, request.archiveName, request.prompt)
    }

    private suspend fun <A> submit(question: (Long) -> OperationQuestion): A {
        val entry = synchronized(lock) {
            Entry<A>(question(++lastIssuedId)).also { entries += it; publish() }
        }
        try {
            return entry.reply.await()
        } finally {
            // 답을 받은 질문은 answer가 이미 뺐다
            remove(entry)
        }
    }

    /** [id] 질문이 [Q] 종류일 때만 [answer]로 답한다 — 종류가 다른 답이 질문에 닿지 않도록. */
    private inline fun <reified Q : OperationQuestion, A> answer(id: Long, answer: A) {
        val entry = synchronized(lock) { entries.firstOrNull { it.question.id == id && it.question is Q } } ?: return
        // 답한 질문은 묻는 작업이 다시 이어지기 전에 빼서, 화면이 같은 질문을 다시 띄우지 않게 한다
        remove(entry)
        // Q 질문은 언제나 그 종류의 답을 기다리는 Entry로 맡겼다(questionOf — 요청의 답 타입이 질문 종류를 정한다)
        @Suppress("UNCHECKED_CAST")
        (entry as Entry<A>).reply.complete(answer)
    }

    private fun remove(entry: Entry<*>) = synchronized(lock) {
        if (entries.remove(entry)) publish()
    }

    /** [lock] 안에서 부른다. */
    private fun publish() {
        _current.value = entries.firstOrNull()?.question
    }

    private class Entry<A>(val question: OperationQuestion) {
        val reply = CompletableDeferred<A>()
    }
}
