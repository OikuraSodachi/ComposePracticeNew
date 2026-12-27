package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal suspend fun localOperation(block: suspend CoroutineScope.() -> IoResult<Unit>): IoResult<Unit> = finishingOnIo {
    localIo { block() }.cancelledIfStoppedMidway()
}

internal suspend fun <T> IoResult<T>.cancelledIfStoppedMidway(): IoResult<T> {
    when (this) {
        is IoResult.Success, is IoResult.PartiallyFailed -> Unit
        is IoResult.ItemFailed, is IoResult.ConnectionLost -> currentCoroutineContext().ensureActive()
    }
    return this
}
