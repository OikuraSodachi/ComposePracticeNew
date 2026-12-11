package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.StorageVolumeInfo
import kotlinx.coroutines.flow.StateFlow

interface StorageVolumeRepository {
    val storageList: StateFlow<List<StorageVolumeInfo>>
    fun load()
}
