package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import com.todokanai.composepracticenew.repository.RemoteStorageWriteFailureRepository

class RemoteStorageWriteFailureAlertUseCase(private val repo: RemoteStorageWriteFailureRepository) {
    /**
     * 알리기를 기다리는 저장·삭제 실패를 [show]로 넘긴다. 넘기는 규칙은 [deliverOneByOne]에 있다.
     * @param show 실패를 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
     */
    suspend fun deliver(show: suspend (RemoteStorageWriteFailureAlert) -> Unit): Nothing = repo.deliverOneByOne(show)
}
