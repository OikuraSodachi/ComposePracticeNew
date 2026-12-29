package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.datasource.finishingOnIo
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.CoroutineDispatcher

class FtpCommandRunner internal constructor(
    private val session: FtpCommandSession,
    private val ioDispatcher: CoroutineDispatcher
) {

    internal suspend fun run(
        command: FtpCommand,
        leave: ((FtpCommandClient) -> Unit)? = null,
        block: (FtpCommandClient) -> Boolean
    ): IoResult<Unit> =
        session.withConnectedClient { client ->
            finishingOnIo(ioDispatcher) {
                leave?.invoke(client)
                if (block(client)) IoResult.Done else FtpReplyRules.refusal(command, client.getReplyString())
            }
        }

    internal fun leavingTarget(targetFtpPath: String, outside: String): (FtpCommandClient) -> Unit {
        require(!isSameOrInside(outside, targetFtpPath)) { "나갈 곳이 대상 안이다: $outside" }
        return { client ->
            val current = client.workingDirectory
            if (current != null && isSameOrInside(current, targetFtpPath)) {
                exitCandidates(client, targetFtpPath, outside).firstOrNull { tryLeaveTo(client, it) }
            }
        }
    }

    private fun tryLeaveTo(client: FtpCommandClient, directoryPath: String): Boolean =
        try {
            client.changeDirectory(directoryPath)
        } catch (_: UnencodableCommandException) {
            false
        }

    private fun exitCandidates(client: FtpCommandClient, targetFtpPath: String, outside: String): List<String> {
        val home = client.homeDirectory?.takeUnless { isSameOrInside(it, targetFtpPath) }
        return listOfNotNull(outside, home).distinct()
    }

    private fun isSameOrInside(path: String, directoryPath: String): Boolean =
        path.trimEnd('/') == directoryPath.trimEnd('/') || path.startsWith(childPathPrefix(directoryPath))
}
