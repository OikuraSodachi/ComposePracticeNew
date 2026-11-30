package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.OperationNotice
import com.todokanai.composepracticenew.repository.OperationNoticeRepository

/**
 * 파일 작업의 실패·거부·완료 메시지를 화면에 알리기 위해 제공하는 UseCase.
 * @param repo 알리기를 기다리는 메시지를 보관하는 OperationNoticeRepository
 */
class OperationNoticeUseCase(private val repo: OperationNoticeRepository) {
    /**
     * 알리기를 기다리는 메시지를 [show]로 하나씩 넘긴다(넘기는 방식은 `.claude/rules/notice-inbox.md`). 취소될 때까지 돌아오지 않으며, 화면이 보이는 동안만 부른다.
     * @param show 메시지를 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     * @return 돌아오지 않는다(취소로만 끝난다)
     */
    suspend fun deliver(show: suspend (OperationNotice) -> Unit): Nothing = repo.deliverOneByOne(show)
}
