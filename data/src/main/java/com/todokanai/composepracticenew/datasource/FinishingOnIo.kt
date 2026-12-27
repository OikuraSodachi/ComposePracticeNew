package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.operation.keepingFinished
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal suspend fun <T> finishingOnIo(block: suspend CoroutineScope.() -> T): T =
    keepingFinished { finish -> withContext(Dispatchers.IO) { finish(block()) } }
