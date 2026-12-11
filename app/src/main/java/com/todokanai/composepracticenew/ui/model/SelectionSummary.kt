package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.SizeMeasurement
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import java.text.DateFormat

sealed interface SelectionSummary {

    val size: SizeInfo

    /**
     * 항목 하나의 상세. 로컬 목록은 이름을 목록의 값으로, 위치를 저장소의 경로 규칙으로 정하고 그 밖의 정보는 다이얼로그를 열 때 저장소에서 다시 읽는다. 압축 파일은 모두 읽어 둔 목록으로 정한다([archiveSelectionSummaryOf]).
     * @param location 항목이 들어 있는 폴더 경로. 경로에 상위가 없으면 null
     * @param attributes 종류·수정 시각 표시 상태
     * @param size 크기(폴더는 하위 항목 포함) 표시 상태
     * @param childCount 폴더 바로 아래 항목 수 표시 상태. 폴더임을 확인하기 전(속성을 읽는 중이거나 읽지 못함)과 파일이면 null
     */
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

/** 단일 항목의 종류·수정 시각 표시 상태. 읽지 못한 항목이 목록 조회 때의 값으로 보이지 않도록 [Failed]로 구분한다. */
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

    /** 압축 파일 안의 링크(압축 해제하지 않는다). */
    data object Link : ItemKind

    /** 압축 해제 위치 밖을 가리키는 경로의 압축 파일 안 항목(압축 해제하지 않는다). */
    data object UnsafePath : ItemKind
}

/** 크기(하위 항목 포함) 표시 상태. 일부를 읽지 못했거나 크기를 모르는 합계가 정확한 합계로 보이지 않도록 [AtLeast]·[AtLeastUnrecorded]로 구분한다. */
sealed interface SizeInfo {
    data object Loading : SizeInfo

    data class Exact(val text: String) : SizeInfo

    data class AtLeast(val text: String, val unreadableCount: Int) : SizeInfo

    data class AtLeastUnrecorded(val text: String, val unrecordedCount: Int) : SizeInfo

    /** 크기 합이 표현할 수 있는 범위(Long)를 넘었다. 넘친 값을 크기로 보이지 않도록 따로 둔다. */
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
    }
}

/** 폴더 바로 아래 항목 수 표시 상태. 읽지 못한 폴더가 0개로 보이지 않도록 [Failed]로 구분한다. */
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
