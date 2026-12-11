package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

/** 원격 세션의 예기치 않은 끊김을 화면에 알리기 위해 제공하는 UseCase. */
class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) {
    /**
     * 알리기를 기다리는 끊김을 [show]로 넘긴다. 넘기는 규칙은 [deliverOneByOne]에 있다.
     * @param show 끊김을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     */
    suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
