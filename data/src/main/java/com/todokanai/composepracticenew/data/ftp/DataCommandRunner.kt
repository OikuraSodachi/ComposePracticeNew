package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

internal sealed interface DataCommandOutcome {

    data class Refused(val step: RemoteStep) : DataCommandOutcome

    data class Finished(val acknowledged: Boolean) : DataCommandOutcome

    data class DataFailed(val cause: IOException, val refusal: String?) : DataCommandOutcome

    data class NotConnected(val cause: IOException) : DataCommandOutcome
}

internal fun dataConnectionFailure(cause: IOException): FailureReason =
    FailureReason.DataConnectionFailed(cause.message ?: cause.javaClass.simpleName)

internal sealed interface CancelCleanup {

    data object Done : CancelCleanup

    data class Refused(val reply: String) : CancelCleanup

    data object SessionEnded : CancelCleanup
}

internal class DataCommandRunner(private val session: FtpDataCommandSession) {

    suspend fun <S : Closeable> run(
        client: FtpCommandClient,
        request: DataStreamRequest<S>,
        onCancel: () -> Unit = {},
        exchange: suspend (S) -> Unit
    ): DataCommandOutcome {
        val connection = when (val opening = session.openDataConnection { request.open(client) }) {
            is DataConnectionOpening.Opened -> opening.connection
            DataConnectionOpening.Refused -> return DataCommandOutcome.Refused(FtpReplyRules.refusedDataStepOf(request.command, refusedCommand(client)))
            is DataConnectionOpening.NotConnected -> {
                if (!session.isReady()) throw opening.cause
                return DataCommandOutcome.NotConnected(opening.cause)
            }
        }
        val dataFailure = try {
            exchange(connection.stream)
            connection.finish()
            null
        } catch (e: IOException) {
            connection.abort()
            e
        } catch (e: CancellationException) {
            onCancel()
            connection.abort()
            try {
                client.completePendingCommand()
            } catch (_: IOException) {
                session.endUnusableSession()
            }
            throw e
        } catch (e: Exception) {
            connection.abort()
            throw e
        }
        val acknowledged = try {
            client.completePendingCommand()
        } catch (controlFailure: IOException) {
            dataFailure?.let(controlFailure::addSuppressed)
            throw controlFailure
        }
        if (dataFailure == null) return DataCommandOutcome.Finished(acknowledged)
        val refusal = if (acknowledged || dataFailure is LocalEndException) null else client.getReplyString().trim()
        return DataCommandOutcome.DataFailed(dataFailure, refusal)
    }

    private fun refusedCommand(client: FtpCommandClient): String =
        checkNotNull(client.lastSentCommand) { "명령을 보내지 않았는데 데이터 연결이 거부됐다" }

    suspend fun cleanUpAfterCancel(client: FtpCommandClient, cleanup: () -> Boolean): CancelCleanup = withContext(NonCancellable) {
        if (!session.isReady()) return@withContext CancelCleanup.SessionEnded
        try {
            if (cleanup()) CancelCleanup.Done else CancelCleanup.Refused(client.getReplyString())
        } catch (_: IOException) {
            session.endUnusableSession()
            CancelCleanup.SessionEnded
        }
    }
}
