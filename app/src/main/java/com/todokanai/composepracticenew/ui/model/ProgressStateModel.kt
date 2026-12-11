package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.CurrentFile
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.IndeterminatePhase
import com.todokanai.composepracticenew.model.KnownSizeProgress
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td

@Immutable
data class ProgressStateModel(
    val operationType: FileOperationType,
    val phase: ProgressPhaseModel
)

sealed interface ProgressPhaseModel {

    /** 아직 진행을 셀 수 없는 시작 상태. 퍼센트를 0%로 지어내지 않고 알 수 없음으로 보인다. */
    data object Starting : ProgressPhaseModel

    data class Counted(
        val percent: Int,
        val processed: Int,
        val total: Int,
        val currentName: String
    ) : ProgressPhaseModel

    data class Bytes(
        val amount: ByteAmountModel,
        val writtenSize: String,
        val fileIndex: Int,
        val fileCount: Int,
        val currentFile: CurrentFileModel?
    ) : ProgressPhaseModel
}

sealed interface IndeterminatePhaseModel : ProgressPhaseModel {

    data class Preparing(
        val foundEntries: Int,
        val currentName: String
    ) : IndeterminatePhaseModel

    data class CheckingPassword(
        val archiveName: String
    ) : IndeterminatePhaseModel
}

sealed interface ByteAmountModel {

    data class Known(
        val percent: Int,
        val totalSize: String
    ) : ByteAmountModel

    data class PartlyUnknown(
        val knownSize: KnownSizeProgressModel
    ) : ByteAmountModel
}

data class CurrentFileModel(
    val name: String,
    val size: String?
)

/**
 * 크기를 아는 파일과 모르는 파일을 나눈 진행의 UI 상태.
 * @param progress 크기를 아는 파일들에 대한 진행도(0~100 퍼센트). 모두 처리 완료되기 전에는 99까지다. 크기를 아는 부분의 합이 0이면(그런 파일이 없거나 모두 빈 파일) null
 * @param writtenSize 크기를 아는 파일들에서 처리한 크기(사람이 읽을 수 있는 문자열)
 * @param totalSize 크기를 아는 파일들의 크기 합(사람이 읽을 수 있는 문자열)
 * @param unknownFileCount 크기를 모르는 파일 수
 * @param unknownWrittenSize 크기를 모르는 파일들에서 처리한 크기(사람이 읽을 수 있는 문자열)
 */
@Immutable
data class KnownSizeProgressModel(
    val progress: Int?,
    val writtenSize: String,
    val totalSize: String,
    val unknownFileCount: Int,
    val unknownWrittenSize: String
)

fun ProgressState.toModel(): ProgressStateModel = ProgressStateModel(operationType, phase.toModel())

private fun ProgressPhase.toModel(): ProgressPhaseModel = when (this) {
    ProgressPhase.Starting -> ProgressPhaseModel.Starting
    is IndeterminatePhase -> toIndeterminateModel()
    is ProgressPhase.Counted -> ProgressPhaseModel.Counted(percent, processed, total, currentName)
    is ProgressPhase.Bytes -> ProgressPhaseModel.Bytes(
        amount = amount.toModel(),
        writtenSize = readableFileSize_td(writtenBytes),
        fileIndex = fileIndex,
        fileCount = fileCount,
        currentFile = currentFile?.toModel()
    )
}

private fun IndeterminatePhase.toIndeterminateModel(): IndeterminatePhaseModel = when (this) {
    is IndeterminatePhase.Preparing -> IndeterminatePhaseModel.Preparing(foundEntries, currentName)
    is IndeterminatePhase.CheckingPassword -> IndeterminatePhaseModel.CheckingPassword(archiveName)
}

private fun ByteAmount.toModel(): ByteAmountModel = when (this) {
    is ByteAmount.Known -> ByteAmountModel.Known(percent, readableFileSize_td(totalBytes))
    is ByteAmount.PartlyUnknown -> ByteAmountModel.PartlyUnknown(knownSize.toModel())
}

private fun CurrentFile.toModel(): CurrentFileModel = CurrentFileModel(name, bytes?.let { readableFileSize_td(it) })

private fun KnownSizeProgress.toModel(): KnownSizeProgressModel = KnownSizeProgressModel(
    progress = knownPercentOf(knownWrittenBytes, knownCompletedBytes, knownTotalBytes),
    writtenSize = readableFileSize_td(knownWrittenBytes),
    totalSize = readableFileSize_td(knownTotalBytes),
    unknownFileCount = unknownFileCount,
    unknownWrittenSize = readableFileSize_td(unknownWrittenBytes)
)

/**
 * 크기를 아는 부분의 퍼센트를 구한다. 100%는 끝났다는 뜻이므로, 모든 파일이 처리 완료되기 전에는 99까지만 낸다.
 * @param written 진행 바이트
 * @param completed 처리 완료된 파일들의 크기 합
 * @param total 크기 합
 * @return 0~100 퍼센트. [total]이 0이면 나눌 기준이 없어 null
 */
private fun knownPercentOf(written: Long, completed: Long, total: Long): Int? = when {
    total <= 0 -> null
    completed >= total -> 100
    else -> (written * 100 / total).toInt().coerceIn(0, 99)
}

fun ProgressPhaseModel.Bytes.sizeText(): String = when (amount) {
    is ByteAmountModel.Known -> "$writtenSize / ${amount.totalSize}"
    is ByteAmountModel.PartlyUnknown -> writtenSize
}

fun ProgressPhaseModel.Bytes.percent(): Int? = when (amount) {
    is ByteAmountModel.Known -> amount.percent
    is ByteAmountModel.PartlyUnknown -> null
}
