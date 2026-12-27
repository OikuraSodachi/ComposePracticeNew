package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.ui.model.ByteAmountModel
import com.todokanai.composepracticenew.ui.model.CurrentFileModel
import com.todokanai.composepracticenew.ui.model.IndeterminatePhaseModel
import com.todokanai.composepracticenew.ui.model.KnownSizeProgressModel
import com.todokanai.composepracticenew.ui.model.ProgressPhaseModel
import com.todokanai.composepracticenew.ui.model.ProgressStateModel
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.ui.model.knownPartTextOf
import com.todokanai.composepracticenew.ui.model.operationLabelRes
import com.todokanai.composepracticenew.ui.model.percent
import com.todokanai.composepracticenew.ui.model.phaseTextOf
import com.todokanai.composepracticenew.ui.model.remainingTimeTextOf
import com.todokanai.composepracticenew.ui.model.sizeText
import com.todokanai.composepracticenew.ui.model.unknownFilesTextOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

@Composable
fun CustomProgressDialog(
    progress: ProgressStateModel,
    onDismissRequest: () -> Unit = {},
    onCancel: () -> Unit = {}
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(R.string.progress_dialog_title)) },
        text = { ProgressItem(progress) },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(R.string.btn_dismiss))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}

@Composable
private fun ProgressItem(state: ProgressStateModel) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(operationLabelRes(state.operationType)),
            style = MaterialTheme.typography.labelMedium
        )
        when (val phase = state.phase) {
            ProgressPhaseModel.Starting -> PercentPart(percent = null, sizeText = null, remaining = null)
            is IndeterminatePhaseModel -> IndeterminatePart(phase)
            is ProgressPhaseModel.Counted -> {
                PercentPart(percent = phase.percent, sizeText = null, remaining = state.remaining)
                CurrentNamePart(phase.currentName, size = null)
                CountPart(phase.processed, phase.total)
            }
            is ProgressPhaseModel.Bytes -> {
                PercentPart(percent = phase.percent(), sizeText = phase.sizeText(), remaining = state.remaining)
                when (val amount = phase.amount) {
                    is ByteAmountModel.Known -> Unit
                    is ByteAmountModel.PartlyUnknown -> KnownSizePart(amount.knownSize, state.operationType)
                }
                phase.currentFile?.let { CurrentNamePart(it.name, it.size) }
                CountPart(phase.fileIndex, phase.fileCount)
            }
        }
    }
}

@Composable
private fun PercentPart(percent: Int?, sizeText: String?, remaining: Duration?) {
    if (percent != null) {
        ProgressLinearIndicator(
            modifier = Modifier.fillMaxWidth().height(8.dp),
            progress = percent / 100f
        )
    } else {
        IndeterminateIndicator()
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = progressText(percent), style = MaterialTheme.typography.bodySmall)
        sizeText?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
    }
    remaining?.let { Text(text = remainingTimeTextOf(it).asString(), style = MaterialTheme.typography.bodySmall) }
}

@Composable
private fun CurrentNamePart(name: String, size: String?) {
    Text(
        text = name,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    if (size != null) {
        Text(
            text = size,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CountPart(current: Int, total: Int) {
    ProgressLinearIndicator(
        modifier = Modifier.fillMaxWidth().height(6.dp),
        progress = current.toFloat() / total.coerceAtLeast(1),
        progressColor = MaterialTheme.colorScheme.secondary,
        backgroundColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)
    )
    Text(
        text = stringResource(R.string.progress_file_count, current, total),
        style = MaterialTheme.typography.bodySmall
    )
}

@Composable
private fun IndeterminatePart(phase: IndeterminatePhaseModel) {
    IndeterminateIndicator()
    Text(
        text = phaseTextOf(phase).asString(),
        style = MaterialTheme.typography.bodySmall
    )
    Text(
        text = phaseTargetName(phase),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

private fun phaseTargetName(phase: IndeterminatePhaseModel): String = when (phase) {
    is IndeterminatePhaseModel.Preparing -> phase.currentName
    is IndeterminatePhaseModel.CheckingPassword -> phase.archiveName
}

@Composable
private fun IndeterminateIndicator() {
    LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(16.dp)),
        color = Color.Red,
        trackColor = Color.Red.copy(0.24f)
    )
}

@Composable
private fun KnownSizePart(knownSize: KnownSizeProgressModel, operationType: FileOperationType) {
    knownSize.progress?.let { progress ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = knownPartTextOf(progress).asString(), style = MaterialTheme.typography.bodySmall)
            Text(text = "${knownSize.writtenSize} / ${knownSize.totalSize}", style = MaterialTheme.typography.bodySmall)
        }
        ProgressLinearIndicator(
            modifier = Modifier.fillMaxWidth().height(6.dp),
            progress = progress / 100f,
            progressColor = MaterialTheme.colorScheme.tertiary,
            backgroundColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.24f)
        )
    }
    Text(
        text = unknownFilesTextOf(knownSize, operationType).asString(),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun progressText(progress: Int?): String =
    progress?.let { "$it%" } ?: stringResource(R.string.progress_unknown)

@Composable
private fun ProgressLinearIndicator(
    modifier: Modifier = Modifier,
    progress: Float,
    progressColor: Color = Color.Red,
    backgroundColor: Color = Color.Red.copy(0.24f),
    clipShape: Shape = RoundedCornerShape(16.dp)
) {
    Box(
        modifier = modifier
            .clip(clipShape)
            .background(backgroundColor)
            .drawBehind {
                val filledWidth = size.width * progress.coerceIn(0f, 1f)
                val startX = if (layoutDirection == LayoutDirection.Rtl) size.width - filledWidth else 0f
                drawRect(
                    color = progressColor,
                    topLeft = Offset(x = startX, y = 0f),
                    size = Size(width = filledWidth, height = size.height)
                )
            }
    )
}

@Preview
@Composable
private fun CustomProgressDialogPreview() {
    Surface {
        CustomProgressDialog(
            progress = ProgressStateModel(
                operationType = FileOperationType.COPY,
                phase = ProgressPhaseModel.Bytes(
                    amount = ByteAmountModel.Known(percent = 42, totalSize = "10 MB"),
                    writtenSize = "4.2 MB",
                    fileIndex = 1,
                    fileCount = 3,
                    currentFile = CurrentFileModel(name = "photo.jpg", size = "5 MB")
                ),
                remaining = 3.minutes
            )
        )
    }
}

@Preview
@Composable
private fun CustomProgressDialogPreparingPreview() {
    Surface {
        CustomProgressDialog(
            progress = ProgressStateModel(
                operationType = FileOperationType.DOWNLOAD,
                phase = IndeterminatePhaseModel.Preparing(foundEntries = 1234, currentName = "photos")
            )
        )
    }
}

@Preview
@Composable
private fun CustomProgressDialogCheckingPasswordPreview() {
    Surface {
        CustomProgressDialog(
            progress = ProgressStateModel(
                operationType = FileOperationType.UNZIP,
                phase = IndeterminatePhaseModel.CheckingPassword(archiveName = "photos.rar")
            )
        )
    }
}

@Preview
@Composable
private fun CustomProgressDialogKnownSizePreview() {
    Surface {
        CustomProgressDialog(
            progress = ProgressStateModel(
                operationType = FileOperationType.DOWNLOAD,
                phase = ProgressPhaseModel.Bytes(
                    amount = ByteAmountModel.PartlyUnknown(
                        KnownSizeProgressModel(
                            progress = 100,
                            writtenSize = "4 KB",
                            totalSize = "4 KB",
                            unknownFileCount = 1,
                            unknownWrittenSize = "300 MB"
                        )
                    ),
                    writtenSize = "300 MB",
                    fileIndex = 2,
                    fileCount = 2,
                    currentFile = CurrentFileModel(name = "unknown.bin", size = null)
                )
            )
        )
    }
}
