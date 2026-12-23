package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.repository.StorageVolumeLoader

class LoadStorageListUseCase(private val loader: StorageVolumeLoader) {
    fun execute() = loader.load()
}
