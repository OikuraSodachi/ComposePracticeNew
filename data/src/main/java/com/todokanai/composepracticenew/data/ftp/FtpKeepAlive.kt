package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.delay

/** 서버의 유휴 제한으로 끊기지 않도록 NOOP을 보낸다. */
internal suspend fun FtpSession.keepAlive(intervalMillis: Long) {
    while (isReady()) {
        delay(intervalMillis)
        // NOOP 응답을 읽지 못하면(끊김·타임아웃) 세션이 응답 순서를 잃으므로 withConnectedClient가 세션을 종료하고,
        // 로그인 상태가 풀려 다음 루프 조건(isReady)에서 끝난다. NOOP을 거부한 응답은 세션 유지에 영향이 없어 결과를 보지 않는다
        withConnectedClient { client ->
            client.sendNoOp()
            IoResult.Done
        }
    }
}

internal const val KEEPALIVE_INTERVAL_MS = 30_000L
