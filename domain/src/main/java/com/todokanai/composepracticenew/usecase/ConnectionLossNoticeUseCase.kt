package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

/**
 * 원격 세션의 예기치 않은 끊김을 화면에 알리기 위해 제공하는 UseCase.
 * @param repo 원격 세션의 끊김을 알려주는 ConnectionLossNoticeRepository
 */
class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) {
    /**
     * 알리기를 기다리는 끊김을 [show]로 하나씩, 앞 알림을 다 보여 준 뒤에 넘긴다. 취소될 때까지 돌아오지 않는다. 부르는 조건(화면이 보이는 동안)과 알림을 잃지 않고 한 번만 알리는 규칙은 [com.todokanai.composepracticenew.repository.NoticeInbox]에 있다.
     * @param show 끊김을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     * @return 돌아오지 않는다(취소로만 끝난다)
     */
    suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
