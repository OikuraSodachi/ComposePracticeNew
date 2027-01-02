package com.todokanai.composepracticenew.compose.activity

import android.content.Intent
import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_ACTION_KEY
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_INSTANCE_ID
import com.todokanai.composepracticenew.myobjects.OperationConstants.EXTRA_PROCESS_TOKEN
import com.todokanai.composepracticenew.notification.fileOperationTypeOf
import com.todokanai.notificationids.NotificationProcessToken

internal data class ProgressDialogRequest(val operationType: FileOperationType, val instanceId: Int)

internal fun progressDialogRequestOf(intent: Intent?): ProgressDialogRequest? {
    if (intent == null) return null
    return progressDialogRequestOf(
        processToken = intent.getStringExtra(EXTRA_PROCESS_TOKEN),
        operationType = fileOperationTypeOf(intent.getIntExtra(EXTRA_ACTION_KEY, MISSING_EXTRA)),
        instanceId = intent.getIntExtra(EXTRA_INSTANCE_ID, MISSING_EXTRA)
    )
}

internal fun progressDialogRequestOf(processToken: String?, operationType: FileOperationType?, instanceId: Int): ProgressDialogRequest? {
    if (!NotificationProcessToken.isFromThisProcess(processToken)) return null
    if (operationType == null || instanceId == MISSING_EXTRA) return null
    return ProgressDialogRequest(operationType, instanceId)
}

internal const val MISSING_EXTRA = -1

internal fun isNewLaunchIntent(hasSavedState: Boolean, intentFlags: Int): Boolean =
    !hasSavedState && (intentFlags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) == 0
