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

    /** 답을 기다리는 비밀번호 질문과 그 답을 받을 자리. */
    private val pending = MutableStateFlow<PendingPassword?>(null)

    /** 화면이 띄울 비밀번호 질문. 없으면 null. */
    val request: StateFlow<ArchivePasswordRequest?> =
        pending.map { it?.request }.stateIn(scope, SharingStarted.Eagerly, null)

    /** 질문 id 발급기. 다시 물을 때 다이얼로그를 새로 그려 앞서 입력한 값이 남지 않도록 질문마다 새 id를 준다. */
    private val questionIds = AtomicLong()

    /** [closeRequest]의 원본. 화면이 처리했다고 알릴 때까지 하나만 보관한다(#534). 연속 요청은 한 번의 닫기로 합쳐진다. */
    private val pendingClose = PendingRequest<Unit>()

    /** 화면을 닫으라는 요청(비밀번호 질문에서 취소)이 있으면 Unit. 없으면 null. */
    val closeRequest: StateFlow<Unit?> = pendingClose.request

    /** 목록 읽기가 비밀번호를 묻는 통로. 답을 받을 때까지 기다리고, 취소하면 읽기를 끝낸다. */
    val provider = ArchivePasswordProvider { archiveName, prompt ->
        val question = PendingPassword(ArchivePasswordRequest(questionIds.incrementAndGet(), archiveName, prompt), CompletableDeferred())
        pending.value = question
        try {
            question.answer.await() ?: throw CancellationException("비밀번호 질문에서 내용 보기를 취소함")
        } finally {
            pending.compareAndSet(question, null)
        }
    }

    /** 화면 닫기 요청을 처리했다고 알린다. */
    fun onCloseHandled() = pendingClose.consume(Unit)

    /**
     * [id] 질문에 [password]로 답한다. 이미 끝난 질문이면 아무것도 하지 않는다.
     * @param id 답할 질문의 id
     * @param password 입력한 비밀번호
     */
    fun answer(id: Long, password: String) {
        pending.value?.takeIf { it.request.id == id }?.answer?.complete(password)
    }

    /**
     * [id] 질문을 취소한다. 목록 읽기를 끝내고 화면을 닫는다. 이미 끝난 질문이면 아무것도 하지 않는다.
     * @param id 취소할 질문의 id
     */
    fun cancel(id: Long) {
        val question = pending.value?.takeIf { it.request.id == id } ?: return
        question.answer.complete(null)
        pendingClose.post(Unit)
    }

    /**
     * 답을 기다리는 비밀번호 질문.
     * @param request 화면에 보일 질문
     * @param answer 입력한 비밀번호를 받을 자리. 취소하면 null
     */
    private class PendingPassword(val request: ArchivePasswordRequest, val answer: CompletableDeferred<String?>)
}

/**
 * 내용 보기 화면이 띄우는 비밀번호 질문.
 * @param id 질문 id
 * @param archiveName 비밀번호를 묻는 압축 파일 이름
 * @param prompt 묻는 이유(처음·틀림·틀렸거나 손상)
 */
data class ArchivePasswordRequest(val id: Long, val archiveName: String, val prompt: ArchivePasswordPrompt)
