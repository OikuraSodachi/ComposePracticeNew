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
import kotlin.time.Duration

@Immutable
data class ProgressStateModel(
    val operationType: FileOperationType,
    val phase: ProgressPhaseModel,
    val remaining: Duration? = null
)

sealed interface ProgressPhaseModel {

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

@Immutable
data class KnownSizeProgressModel(
    val progress: Int?,
    val writtenSize: String,
    val totalSize: String,
    val unknownFileCount: Int,
    val unknownWrittenSize: String
)

fun ProgressState.toModel(): ProgressStateModel = ProgressStateModel(operationType, phase.toModel(), remaining)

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
