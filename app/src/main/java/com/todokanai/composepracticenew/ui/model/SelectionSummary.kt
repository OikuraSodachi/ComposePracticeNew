package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ArchiveSizeMeasurement
import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.SizeMeasurement
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import java.text.DateFormat

sealed interface SelectionSummary {

    val size: SizeInfo

    data class Single(
        val name: String,
        val location: String?,
        val attributes: AttributesInfo,
        override val size: SizeInfo,
        val childCount: ChildCountInfo?
    ) : SelectionSummary

    data class Multiple(val count: Int, override val size: SizeInfo) : SelectionSummary

    fun withSize(size: SizeInfo): SelectionSummary = when (this) {
        is Single -> copy(size = size)
        is Multiple -> copy(size = size)
    }

    companion object {
        fun loading(items: List<FileHolderItem>, locationOf: (FileHolderItem) -> String?): SelectionSummary =
            items.singleOrNull()?.let { loadingSingle(it, locationOf(it)) } ?: Multiple(count = items.size, size = SizeInfo.Loading)

        private fun loadingSingle(item: FileHolderItem, location: String?) = Single(
            name = item.name,
            location = location,
            attributes = AttributesInfo.Loading,
            size = SizeInfo.Loading,
            childCount = null
        )
    }
}

sealed interface AttributesInfo {
    data object Loading : AttributesInfo

    data class Known(val kind: ItemKind, val lastModified: String?) : AttributesInfo

    data class Failed(val message: UiText?) : AttributesInfo

    companion object {
        fun from(result: IoResult<ItemAttributes>, name: String): AttributesInfo = when (result) {
            is IoResult.Success -> Known(
                kind = kindOf(result.value, name),
                lastModified = DateFormat.getDateTimeInstance().format(result.value.lastModifiedMillis)
            )
            is IoResult.Failure -> Failed(failureTextOf(result, kind = null))
        }

        private fun kindOf(attributes: ItemAttributes, name: String): ItemKind =
            if (attributes.isDirectory) ItemKind.Folder else ItemKind.File(FileNameParts.extensionOf(name))
    }
}

sealed interface ItemKind {
    data object Folder : ItemKind

    data class File(val extension: String?) : ItemKind

    data object Link : ItemKind

    data object UnsafePath : ItemKind
}

sealed interface SizeInfo {
    data object Loading : SizeInfo

    data class Exact(val text: String) : SizeInfo

    data class AtLeast(val text: String, val unreadableCount: Int) : SizeInfo

    data class AtLeastUnrecorded(val text: String, val unrecordedCount: Int) : SizeInfo

    data object TooLarge : SizeInfo

    data class Failed(val message: UiText?) : SizeInfo

    companion object {
        fun from(result: IoResult<SizeMeasurement>): SizeInfo = when (result) {
            is IoResult.Success -> when (val measurement = result.value) {
                is SizeMeasurement.Complete -> Exact(readableFileSize_td(measurement.bytes))
                is SizeMeasurement.LowerBound -> AtLeast(readableFileSize_td(measurement.bytes), measurement.unreadable.size)
            }
            is IoResult.Failure -> Failed(failureTextOf(result, kind = null))
        }

        fun from(measurement: ArchiveSizeMeasurement): SizeInfo = when (measurement) {
            is ArchiveSizeMeasurement.Complete -> Exact(readableFileSize_td(measurement.bytes))
            is ArchiveSizeMeasurement.LowerBound -> AtLeastUnrecorded(readableFileSize_td(measurement.bytes), measurement.unrecordedCount)
            ArchiveSizeMeasurement.Overflow -> TooLarge
        }
    }
}

sealed interface ChildCountInfo {
    data object Loading : ChildCountInfo

    data class Known(val count: Int) : ChildCountInfo

    data class Failed(val message: UiText?) : ChildCountInfo

    companion object {
        fun from(result: IoResult<Int>): ChildCountInfo = when (result) {
            is IoResult.Success -> Known(result.value)
            is IoResult.Failure -> Failed(failureTextOf(result, kind = null))
        }
    }
}
