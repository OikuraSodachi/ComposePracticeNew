package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.StorageVolumeRepository

/** 스토리지 볼륨 목록을 로드해 UI 상태를 갱신하는 UseCase. */
class LoadStorageListUseCase(private val storageRepo: StorageVolumeRepository) {
    /** 스토리지 볼륨 목록을 소스에서 다시 로드해 갱신한다. */
    fun execute() = storageRepo.load()
}
