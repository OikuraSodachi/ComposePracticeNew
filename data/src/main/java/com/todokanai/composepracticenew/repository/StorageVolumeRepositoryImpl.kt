package com.todokanai.composepracticenew.repository

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.StorageVolumeInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StorageVolumeRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : StorageVolumeRepository, StorageVolumeLoader {
    private val _storageList = MutableStateFlow<List<StorageVolumeInfo>>(emptyList())
    override val storageList: StateFlow<List<StorageVolumeInfo>> = _storageList.asStateFlow()

    override suspend fun load() {
        _storageList.value = withContext(ioDispatcher) { scanPhysicalVolumes() }
    }

    private fun scanPhysicalVolumes(): List<StorageVolumeInfo> {
        val defaultStorage = Environment.getExternalStorageDirectory()
        val volumes = context.getSystemService(StorageManager::class.java)?.storageVolumes
        val result = mutableListOf(
            StorageVolumeInfo(defaultStorage.absolutePath, defaultStorage.totalSpace, defaultStorage.freeSpace)
        )
        volumes?.forEach { volume ->
            if (!volume.isPrimary && volume.isRemovable) {
                val sdCard = volume.directory ?: return@forEach
                result.add(StorageVolumeInfo(sdCard.absolutePath, sdCard.totalSpace, sdCard.freeSpace))
            }
        }
        return result
    }
}
