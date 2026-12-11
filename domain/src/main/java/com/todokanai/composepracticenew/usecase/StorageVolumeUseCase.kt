package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.StorageVolumeInfo
import com.todokanai.composepracticenew.repository.StorageVolumeRepository
import kotlinx.coroutines.flow.StateFlow

class StorageVolumeUseCase(private val repo: StorageVolumeRepository) {
    val storageList: StateFlow<List<StorageVolumeInfo>> = repo.storageList
}
