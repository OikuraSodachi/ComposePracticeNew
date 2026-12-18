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

@Singleton
class OperationQuestions @Inject constructor() : OperationQuestionAsker, OperationQuestionRepository {

    private val lock = Any()

    private var lastIssuedId = 0L

    private val entries = mutableListOf<Entry<*>>()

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
            remove(entry)
        }
    }

    private inline fun <reified Q : OperationQuestion, A> answer(id: Long, answer: A) {
        val entry = synchronized(lock) { entries.firstOrNull { it.question.id == id && it.question is Q } } ?: return
        remove(entry)
        @Suppress("UNCHECKED_CAST")
        (entry as Entry<A>).reply.complete(answer)
    }

    private fun remove(entry: Entry<*>) = synchronized(lock) {
        if (entries.remove(entry)) publish()
    }

    private fun publish() {
        _current.value = entries.firstOrNull()?.question
    }

    private class Entry<A>(val question: OperationQuestion) {
        val reply = CompletableDeferred<A>()
    }
}
