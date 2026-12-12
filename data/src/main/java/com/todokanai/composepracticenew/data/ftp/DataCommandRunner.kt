package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException

/** 서버 응답을 무엇으로 볼지는 명령마다 받는 쪽이 정한다. */
internal sealed interface DataCommandOutcome {

    data class Refused(val step: RemoteStep) : DataCommandOutcome

    data class Finished(val acknowledged: Boolean) : DataCommandOutcome

    data class DataFailed(val cause: IOException) : DataCommandOutcome

    data class NotConnected(val cause: IOException) : DataCommandOutcome
}

internal fun dataConnectionFailure(cause: IOException): FailureReason =
    FailureReason.DataConnectionFailed(cause.message ?: cause.javaClass.simpleName)

internal sealed interface CancelCleanup {

    data object Done : CancelCleanup

    data class Refused(val reply: String) : CancelCleanup

    data object SessionEnded : CancelCleanup
}

/** 데이터 연결은 제어 채널과 따로 오가므로, 그 실패 뒤에도 완료 응답까지 읽으면 응답 순서가 유지된다. */
internal class DataCommandRunner(private val session: FtpDataCommandSession) {

    suspend fun <S : Closeable> run(
        client: FtpCommandClient,
        request: DataStreamRequest<S>,
        onCancel: () -> Unit = {},
        exchange: suspend (S) -> Unit
    ): DataCommandOutcome {
        // 스트림을 열지 못했으면 응답을 끝까지 읽은 것이다 — 응답 코드와 관계없이 이 명령만 실패다.
        // 기다릴 응답이 없으므로 completePendingCommand는 부르지 않는다. 부르면 오지 않을 응답을 상한까지 기다리며 세션 잠금을 쥔다
        val connection = when (val opening = session.openDataConnection { request.open(client) }) {
            is DataConnectionOpening.Opened -> opening.connection
            DataConnectionOpening.Refused -> return DataCommandOutcome.Refused(FtpReplyRules.refusedDataStepOf(request.command, refusedCommand(client)))
            is DataConnectionOpening.NotConnected -> {
                // 잠금 밖 종료가 소켓을 닫아 연결하지 못한 것이면 세션이 끝난 것이다 — 이 명령만의 실패로 보지 않고 경계가 끊김으로 알리게 한다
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
        return if (dataFailure != null) DataCommandOutcome.DataFailed(dataFailure) else DataCommandOutcome.Finished(acknowledged)
    }

    /** commons-net은 거부 응답을 읽은 직후 null을 돌려주므로 마지막으로 보낸 명령이 거부된 명령이다. */
    private fun refusedCommand(client: FtpCommandClient): String =
        checkNotNull(client.lastSentCommand) { "명령을 보내지 않았는데 데이터 연결이 거부됐다" }

    /** 같은 잠금 안에서 [run] 바로 뒤에 부른다. 취소는 [FtpSession.withConnectedClient]를 그대로 지나가므로, 취소 뒤의 정리 명령이 실패한 의미는 그 경계 대신 여기서 같은 규칙으로 정한다. 취소된 코루틴에서 부르므로 끝까지 실행한다 — 세션 상태 잠금을 기다리다 취소로 멈추면 정리 명령도, 정리하지 못했다는 결과도 없이 끝난다(#433). */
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
