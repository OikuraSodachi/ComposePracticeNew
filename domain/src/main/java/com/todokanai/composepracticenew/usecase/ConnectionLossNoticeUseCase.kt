package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.repository.ConnectionLossNoticeRepository

/**
 * 원격 세션의 예기치 않은 끊김을 화면에 알리기 위해 제공하는 UseCase.
 * @param repo 원격 세션의 끊김을 알려주는 ConnectionLossNoticeRepository
 */
class ConnectionLossNoticeUseCase(private val repo: ConnectionLossNoticeRepository) {
    /**
     * 알리기를 기다리는 끊김을 [show]로 하나씩 넘긴다(넘기는 방식은 `.claude/rules/notice-inbox.md`). 취소될 때까지 돌아오지 않으며, 화면이 보이는 동안만 부른다.
     * @param show 끊김을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     * @return 돌아오지 않는다(취소로만 끝난다)
     */
    suspend fun deliver(show: suspend (ConnectionLossNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
