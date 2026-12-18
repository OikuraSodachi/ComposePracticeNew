package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.StorageVolumeInfo
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td

@Immutable
data class StorageHolderItem(
    val absolutePath: String,
    val used: String,
    val total: String,
    val progress: Float
) {
    companion object {
        fun from(info: StorageVolumeInfo): StorageHolderItem {
            val usedBytes = info.totalSpace - info.freeSpace
            return StorageHolderItem(
                absolutePath = info.path,
                used = readableFileSize_td(usedBytes),
                total = readableFileSize_td(info.totalSpace),
                progress = usageRatio(usedBytes, info.totalSpace)
            )
        }

        private fun usageRatio(usedBytes: Long, totalSpace: Long): Float =
            if (totalSpace == 0L) 0f else (usedBytes.toDouble() / totalSpace.toDouble()).toFloat()
    }
}
