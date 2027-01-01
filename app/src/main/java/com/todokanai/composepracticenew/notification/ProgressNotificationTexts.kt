package com.todokanai.composepracticenew.notification

import android.content.Context
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.ui.model.ByteAmountModel
import com.todokanai.composepracticenew.ui.model.IndeterminatePhaseModel
import com.todokanai.composepracticenew.ui.model.KnownSizeProgressModel
import com.todokanai.composepracticenew.ui.model.ProgressPhaseModel
import com.todokanai.composepracticenew.ui.model.knownPartTextOf
import com.todokanai.composepracticenew.ui.model.percent
import com.todokanai.composepracticenew.ui.model.phaseTextOf
import com.todokanai.composepracticenew.ui.model.remainingTimeTextOf
import com.todokanai.composepracticenew.ui.model.sizeText
import com.todokanai.composepracticenew.ui.model.unknownFilesTextOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlin.time.Duration

class ProgressNotificationDetail(val summary: String?, val lines: List<String>)

class ProgressNotificationTexts @Inject constructor(@ApplicationContext private val context: Context) {

    fun phaseText(phase: IndeterminatePhaseModel): String = phaseTextOf(phase).resolve(context)

    fun remainingText(remaining: Duration?): String? = remaining?.let { remainingTimeTextOf(it).resolve(context) }

    fun countDetail(phase: ProgressPhaseModel.Counted) = ProgressNotificationDetail(
        summary = summaryText(phase.currentName, "${phase.processed} / ${phase.total}"),
        lines = listOf(phase.currentName, fileCountText(phase.processed, phase.total)),
    )

    fun byteDetail(type: FileOperationType, phase: ProgressPhaseModel.Bytes): ProgressNotificationDetail {
        val progressText = phase.percent()?.let { "$it%" }
        return ProgressNotificationDetail(
            summary = summaryText(phase.currentFile?.name, progressText),
            lines = byteDetailLines(type, phase, progressText),
        )
    }

    private fun summaryText(fileName: String?, progressText: String?): String? =
        listOfNotNull(fileName, progressText).joinToString(" · ").ifEmpty { null }

    private fun byteDetailLines(type: FileOperationType, phase: ProgressPhaseModel.Bytes, progressText: String?): List<String> {
        val knownSizeLines = when (val amount = phase.amount) {
            is ByteAmountModel.Known -> emptyList()
            is ByteAmountModel.PartlyUnknown -> knownSizeLines(amount.knownSize, type)
        }
        return listOfNotNull(
            phase.currentFile?.name,
            listOfNotNull(phase.sizeText(), progressText).joinToString(" · "),
        ) + knownSizeLines + fileCountText(phase.fileIndex, phase.fileCount)
    }

    private fun fileCountText(index: Int, total: Int): String = context.getString(R.string.progress_file_count, index, total)

    private fun knownSizeLines(knownSize: KnownSizeProgressModel, operationType: FileOperationType): List<String> = listOfNotNull(
        knownSize.progress?.let { "${knownPartTextOf(it).resolve(context)} · ${knownSize.writtenSize} / ${knownSize.totalSize}" },
        unknownFilesTextOf(knownSize, operationType).resolve(context)
    )
}
