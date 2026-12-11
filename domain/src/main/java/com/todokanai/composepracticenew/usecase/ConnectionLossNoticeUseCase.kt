package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) {
    /**
     * 알리기를 기다리는 끊김을 [show]로 넘긴다. 넘기는 규칙은 [deliverOneByOne]에 있다.
     * @param show 끊김을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     */
    suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
