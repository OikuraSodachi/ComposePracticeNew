package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.cancelledIfStoppedMidway
import com.todokanai.composepracticenew.di.IoDispatcher
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.operation.keepingFinished
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

internal class FtpOperationSessions(
    private val sessionFactory: FtpSessionFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val keepAliveIntervalMillis: Long = KEEPALIVE_INTERVAL_MS
) {

    @Inject constructor(sessionFactory: FtpSessionFactory, @IoDispatcher ioDispatcher: CoroutineDispatcher) :
        this(sessionFactory, ioDispatcher, KEEPALIVE_INTERVAL_MS)

    suspend fun <T> withOperationSession(token: RemoteSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> =
        runInOwnSession(token, block).cancelledIfStoppedMidway()

    private suspend fun <T> runInOwnSession(token: RemoteSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> {
        val session = sessionFactory.create()
        try {
            return when (val opening = session.open(ftpEndpointOf(token.server))) {
                SessionOpening.Opened -> runKeepingAlive(session, block)
                is SessionOpening.Failure -> IoResult.ConnectionLost(operationOpenFailureOf(opening))
            }
        } finally {
            withContext(NonCancellable) { session.close() }
        }
    }

    private suspend fun <T> runKeepingAlive(session: FtpSession, block: suspend (FtpOperationParts<FtpSession>) -> IoResult<T>): IoResult<T> = keepingFinished { finish ->
        coroutineScope {
            val keepAlive = launch { session.keepAlive(keepAliveIntervalMillis) }
            try {
                finish(block(FtpOperationParts(session, ioDispatcher)))
            } finally {
                keepAlive.cancel()
            }
        }
    }
}
