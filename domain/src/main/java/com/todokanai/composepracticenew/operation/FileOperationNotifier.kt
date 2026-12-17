package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.model.OperationKind
import com.todokanai.composepracticenew.model.ProgressState
import com.todokanai.composepracticenew.model.QuestionKind

/** 알림은 작업 인스턴스 ID로만 가리키며, 한 작업은 알림 하나를 갖는다. 그 ID를 어떤 알림 식별자로 쓸지와 다른 알림과 식별자가 겹치지 않게 하는 것은 구현이 맡는다. */
interface FileOperationNotifier {
    fun progressNotification(state: ProgressState, instanceId: Int)

    /** [instanceId] 작업의 진행 알림을 [kind] 질문에 답을 기다리는 상태로 바꾼다. 누르면 앱을 열어 질문을 보이게 한다. 다음 [progressNotification]가 진행 알림으로 되돌린다. */
    fun awaitingAnswerNotification(operationType: FileOperationType, kind: QuestionKind, instanceId: Int)

    /** [instanceId] 작업의 알림을 [kind] 작업의 완료 알림으로 띄운다. 진행 알림이 있었으면 지우고 완료 알림으로 대신한다. 그 작업에 대한 마지막 호출이다. */
    fun completedNotification(kind: OperationKind, instanceId: Int)

    /** 완료하지 못한 [instanceId] 작업의 알림을 지운다. 그 작업에 대한 마지막 호출이다. */
    fun cancelNotification(instanceId: Int)
}
