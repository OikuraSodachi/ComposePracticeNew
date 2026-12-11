package com.todokanai.composepracticenew.tools

import android.util.Log
import com.todokanai.composepracticenew.operation.UnexpectedFailureRecorder
import javax.inject.Inject

private const val TAG = "UnexpectedFailure"

class LogUnexpectedFailureRecorder @Inject constructor() : UnexpectedFailureRecorder {
    override fun record(error: Throwable) {
        Log.e(TAG, "작업 중 예상하지 못한 오류", error)
    }
}
