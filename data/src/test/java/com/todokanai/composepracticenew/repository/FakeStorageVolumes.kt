package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.StorageVolumeInfo
import kotlinx.coroutines.flow.MutableStateFlow

class FakeStorageVolumes(vararg roots: String) : StorageVolumeRepository {
    override val storageList = MutableStateFlow(roots.map { StorageVolumeInfo(it, 0L, 0L) })
    override fun load() {}
}
