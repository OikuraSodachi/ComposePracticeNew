package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.delay

internal suspend fun FtpSession.keepAlive(intervalMillis: Long) {
    while (isReady()) {
        delay(intervalMillis)
        withConnectedClient { client ->
            client.sendNoOp()
            IoResult.Done
        }
    }
}

internal const val KEEPALIVE_INTERVAL_MS = 30_000L
