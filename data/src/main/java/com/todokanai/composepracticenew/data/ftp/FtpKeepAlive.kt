package com.todokanai.composepracticenew.data.ftp

import kotlinx.coroutines.delay

internal suspend fun FtpSession.keepAlive(intervalMillis: Long) {
    while (isReady()) {
        delay(intervalMillis)
        sendNoOp()
    }
}

internal const val KEEPALIVE_INTERVAL_MS = 30_000L
