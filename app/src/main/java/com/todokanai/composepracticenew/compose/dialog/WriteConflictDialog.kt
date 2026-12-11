package com.todokanai.composepracticenew.compose.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.checkbox.LabeledCheckbox
import com.todokanai.composepracticenew.compose.presets.dialog.AppAlertDialog
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.ui.model.ConflictAnswer
import com.todokanai.composepracticenew.ui.model.ConflictQuestion
import com.todokanai.composepracticenew.ui.model.operationLabelRes

/**
 * 바깥을 눌러 닫지 않는다 — 답하지 않고 닫으면 작업이 계속 기다리므로.
 */
@Composable
fun WriteConflictDialog(
    question: ConflictQuestion,
    onAnswer: (ConflictAnswer) -> Unit,
) {
    // question.id를 키로 — 다음 질문이 오면 체크를 다시 끄고, 화면 회전에도 이 질문의 체크 상태를 유지한다
    var applyToRest by rememberSaveable(question.id) { mutableStateOf(false) }
    val choose = { choice: ConflictChoice -> onAnswer(ConflictAnswer.Choose(choice, applyToRest)) }

    AppAlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(R.string.dialog_write_conflict_title, stringResource(operationLabelRes(question.operationType)))) },
        text = {
            Column {
                Text(stringResource(messageRes(question.kind), question.name, question.folderPath))
                Spacer(Modifier.height(8.dp))
                LabeledCheckbox(
                    checked = applyToRest,
                    onCheckedChange = { applyToRest = it },
                    label = stringResource(R.string.dialog_write_conflict_apply_to_rest)
                )
            }
        },
        confirmButton = {
            proceedLabelRes(question.kind)?.let { label ->
                Button(onClick = { choose(ConflictChoice.PROCEED) }) { Text(stringResource(label)) }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onAnswer(ConflictAnswer.Cancel) }) { Text(stringResource(R.string.btn_cancel)) }
                TextButton(onClick = { choose(ConflictChoice.SKIP) }) { Text(stringResource(R.string.btn_skip_conflicts)) }
            }
        }
    )
}

private fun messageRes(kind: WriteConflictKind): Int = when (kind) {
    WriteConflictKind.FILE -> R.string.dialog_write_conflict_file
    WriteConflictKind.FOLDER -> R.string.dialog_write_conflict_folder
    WriteConflictKind.TYPE_MISMATCH -> R.string.dialog_write_conflict_type_mismatch
}

private fun proceedLabelRes(kind: WriteConflictKind): Int? = when (kind) {
    WriteConflictKind.FILE -> R.string.btn_overwrite
    WriteConflictKind.FOLDER -> R.string.btn_merge
    WriteConflictKind.TYPE_MISMATCH -> null
}
