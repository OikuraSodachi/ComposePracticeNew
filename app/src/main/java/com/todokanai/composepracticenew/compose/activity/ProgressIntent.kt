package com.todokanai.composepracticenew.compose.activity

import android.content.Intent
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.notificationids.NotificationProcessToken

internal data class ProgressDialogRequest(val operationTypeId: Int, val instanceId: Int)

internal fun progressDialogRequestOf(intent: Intent?): ProgressDialogRequest? {
    if (intent == null) return null
    return progressDialogRequestOf(
        processToken = intent.getStringExtra(EXTRA_PROCESS_TOKEN),
        operationTypeId = intent.getIntExtra(EXTRA_ACTION_KEY, MISSING_EXTRA),
        instanceId = intent.getIntExtra(EXTRA_INSTANCE_ID, MISSING_EXTRA)
    )
}

internal fun progressDialogRequestOf(processToken: String?, operationTypeId: Int, instanceId: Int): ProgressDialogRequest? {
    // 이전 프로세스가 남긴 알림의 intent는 그 프로세스의 작업 ID를 담으므로, 이 프로세스의 같은 ID 작업을 가리키지 않도록 무시한다
    if (!NotificationProcessToken.isFromThisProcess(processToken)) return null
    if (operationTypeId == MISSING_EXTRA || instanceId == MISSING_EXTRA) return null
    return ProgressDialogRequest(operationTypeId, instanceId)
}

internal const val MISSING_EXTRA = -1

/**
 * 저장 상태가 있으면(회전 등 구성 변경, 프로세스 복원) 또는 최근 앱에서 다시 실행했으면 처음 실행한 intent를 다시 받은 것이다.
 */
internal fun isNewLaunchIntent(hasSavedState: Boolean, intentFlags: Int): Boolean =
    !hasSavedState && (intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
