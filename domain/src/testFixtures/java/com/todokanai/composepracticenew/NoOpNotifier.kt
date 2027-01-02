package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind
import com.todokanai.composepracticenew.operation.FileOperationNotifier

object NoOpNotifier : FileOperationNotifier {
    override fun progressNotification(state: ProgressState, instanceId: Int) {}
    override fun completedNotification(kind: OperationKind, instanceId: Int) {}
    override fun cancelNotification(instanceId: Int) {}
    override fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int) {}
}
