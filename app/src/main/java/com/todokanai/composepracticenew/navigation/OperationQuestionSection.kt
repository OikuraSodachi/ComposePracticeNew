package com.todokanai.composepracticenew.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.compose.dialog.ArchivePasswordDialog
import com.todokanai.composepracticenew.compose.dialog.WriteConflictDialog
import com.todokanai.composepracticenew.ui.model.ConflictQuestion
import com.todokanai.composepracticenew.ui.model.PasswordAnswer
import com.todokanai.composepracticenew.ui.model.PasswordQuestion
import com.todokanai.composepracticenew.viewmodel.OperationQuestionViewModel
import com.todokanai.inputpolicy.compose.rememberSettledInput

@Composable
internal fun OperationQuestionSection(viewModel: OperationQuestionViewModel) {
    val question by viewModel.question.collectAsStateWithLifecycle()
    question?.let { current ->
        key(current.id) {
            val settled = rememberSettledInput(current.id)
            when (current) {
                is ConflictQuestion -> WriteConflictDialog(question = current, onAnswer = { answer -> settled.run { viewModel.answerConflict(current, answer) } })
                is PasswordQuestion -> ArchivePasswordDialog(
                    archiveName = current.archiveName,
                    prompt = current.prompt,
                    onConfirm = { password -> viewModel.answerPassword(current, PasswordAnswer.Enter(password)) },
                    onCancel = { settled.run { viewModel.answerPassword(current, PasswordAnswer.Cancel) } }
                )
            }
        }
    }
}
