package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) {
    /**
     * 알리기를 기다리는 알림을 [show]로 하나씩 넘긴다 — 앞 알림을 다 보여 준 뒤에 다음 알림을 꺼낸다. 취소될 때까지 돌아오지 않는다.
     * 보여 주는 도중 취소되면 그 알림을 돌려놓아 다음에 다시 알린다. 보여 주는 도중 알림함에서 빠진 알림(더는 사실이 아님)은 [show]를 취소해 멈춘다.
     * @param show 알림을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수. 취소되면 보여 주던 것을 거둬야 한다
     */
    suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
