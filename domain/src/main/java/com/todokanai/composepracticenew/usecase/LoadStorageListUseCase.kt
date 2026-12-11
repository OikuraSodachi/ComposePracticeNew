package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.StorageVolumeRepository

class LoadStorageListUseCase(private val storageRepo: StorageVolumeRepository) {
    fun execute() = storageRepo.load()
}
