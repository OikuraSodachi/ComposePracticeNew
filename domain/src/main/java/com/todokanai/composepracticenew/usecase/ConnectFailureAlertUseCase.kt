package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectFailureAlert
import com.todokanai.composepracticenew.repository.ConnectFailureAlertRepository

/** 원격 연결 실패를 화면에 알리기 위해 제공하는 UseCase. */
class ConnectFailureAlertUseCase(private val repo: ConnectFailureAlertRepository) {
    /**
     * 알리기를 기다리는 연결 실패를 [show]로 넘긴다. 넘기는 규칙은 [deliverOneByOne]에 있다.
     * @param show 연결 실패를 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     */
    suspend fun deliver(show: suspend (ConnectFailureAlert) -> Unit): Nothing = repo.deliverOneByOne(show)
}
