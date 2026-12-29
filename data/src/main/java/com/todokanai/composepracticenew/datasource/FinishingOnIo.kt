package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.operation.keepingFinished
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext

internal suspend fun <T> finishingOnIo(ioDispatcher: CoroutineDispatcher, block: suspend CoroutineScope.() -> T): T =
    keepingFinished { finish -> withContext(ioDispatcher) { finish(block()) } }
