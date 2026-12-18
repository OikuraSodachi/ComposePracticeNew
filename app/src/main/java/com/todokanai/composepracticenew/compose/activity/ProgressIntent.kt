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
    if (!NotificationProcessToken.isFromThisProcess(processToken)) return null
    if (operationTypeId == MISSING_EXTRA || instanceId == MISSING_EXTRA) return null
    return ProgressDialogRequest(operationTypeId, instanceId)
}

internal const val MISSING_EXTRA = -1

internal fun isNewLaunchIntent(hasSavedState: Boolean, intentFlags: Int): Boolean =
    !hasSavedState && (intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
