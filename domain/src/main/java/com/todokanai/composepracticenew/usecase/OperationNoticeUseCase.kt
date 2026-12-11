package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.repository.OperationNoticeRepository

class OperationNoticeUseCase(private val repo: OperationNoticeRepository) {
    /**
     * 알리기를 기다리는 메시지를 [show]로 넘긴다. 넘기는 규칙은 [deliverOneByOne]에 있다.
     * @param show 메시지를 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     * @return 돌아오지 않는다(취소로만 끝난다)
     */
    suspend fun deliver(show: suspend (OperationNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
