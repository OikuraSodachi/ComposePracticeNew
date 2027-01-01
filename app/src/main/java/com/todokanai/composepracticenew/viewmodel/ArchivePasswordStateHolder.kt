package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.ArchivePasswordPrompt
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.tools.PendingRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.concurrent.atomic.AtomicLong

class ArchivePasswordStateHolder(scope: CoroutineScope) {

    private val pending = MutableStateFlow<PendingPassword?>(null)

    val request: StateFlow<ArchivePasswordRequest?> =
        pending.map { it?.request }.stateIn(scope, SharingStarted.Eagerly, null)

    private val questionIds = AtomicLong()

    private val pendingClose = PendingRequest<Unit>()

    val closeRequest: StateFlow<Unit?> = pendingClose.request

    val provider = ArchivePasswordProvider { archiveName, prompt ->
        val question = PendingPassword(ArchivePasswordRequest(questionIds.incrementAndGet(), archiveName, prompt), CompletableDeferred())
        pending.value = question
        try {
            question.answer.await() ?: throw CancellationException("비밀번호 질문에서 내용 보기를 취소함")
        } finally {
            pending.compareAndSet(question, null)
        }
    }

    fun onCloseHandled() = pendingClose.consume(Unit)

    fun answer(id: Long, password: String) {
        pending.value?.takeIf { it.request.id == id }?.answer?.complete(ArchivePassword(password))
    }

    fun cancel(id: Long) {
        val question = pending.value?.takeIf { it.request.id == id } ?: return
        question.answer.complete(null)
        pendingClose.post(Unit)
    }

    private class PendingPassword(val request: ArchivePasswordRequest, val answer: CompletableDeferred<ArchivePassword?>)
}

data class ArchivePasswordRequest(val id: Long, val archiveName: String, val prompt: ArchivePasswordPrompt)
