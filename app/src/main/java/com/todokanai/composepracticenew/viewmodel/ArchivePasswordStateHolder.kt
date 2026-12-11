package com.todokanai.composepracticenew.viewmodel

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

/**
 * 압축 파일 내용 보기의 목록 읽기가 묻는 비밀번호 질문과, 질문에서 취소했을 때의 화면 닫기 요청을 맡는다. ViewModel이 구성으로 보유하고 화면이 멤버를 직접 쓴다.
 * 비밀번호 질문은 이 화면의 읽기에 묶여 있어(작업이 아니다) 작업 질문함이 아니라 여기서 보관한다. [scope]가 끝나면 기다림도 끝난다.
 * @param scope 질문 상태를 공유하는 스코프 — 화면 ViewModel의 viewModelScope
 */
class ArchivePasswordStateHolder(scope: CoroutineScope) {

    private val pending = MutableStateFlow<PendingPassword?>(null)

    val request: StateFlow<ArchivePasswordRequest?> =
        pending.map { it?.request }.stateIn(scope, SharingStarted.Eagerly, null)

    /** 다시 물을 때 다이얼로그를 새로 그려 앞서 입력한 값이 남지 않도록 질문마다 새 id를 준다. */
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
        pending.value?.takeIf { it.request.id == id }?.answer?.complete(password)
    }

    fun cancel(id: Long) {
        val question = pending.value?.takeIf { it.request.id == id } ?: return
        question.answer.complete(null)
        pendingClose.post(Unit)
    }

    private class PendingPassword(val request: ArchivePasswordRequest, val answer: CompletableDeferred<String?>)
}

data class ArchivePasswordRequest(val id: Long, val archiveName: String, val prompt: ArchivePasswordPrompt)
