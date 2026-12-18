package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FtpCommandRunner internal constructor(
    private val session: FtpCommandSession
) {

    internal suspend fun run(
        command: FtpCommand,
        leave: ((FtpCommandClient) -> Unit)? = null,
        block: (FtpCommandClient) -> Boolean
    ): IoResult<Unit> =
        session.withConnectedClient { client ->
            withContext(Dispatchers.IO) {
                leave?.invoke(client)
                if (block(client)) IoResult.Done else FtpReplyRules.refusal(command, client.getReplyString())
            }
        }

    internal fun leavingTarget(targetFtpPath: String, outside: String): (FtpCommandClient) -> Unit {
        require(!isSameOrInside(outside, targetFtpPath)) { "나갈 곳이 대상 안이다: $outside" }
        return { client ->
            val current = client.workingDirectory
            if (current != null && isSameOrInside(current, targetFtpPath)) {
                exitCandidates(client, targetFtpPath, outside).firstOrNull { client.changeDirectory(it) }
            }
        }
    }

    private fun exitCandidates(client: FtpCommandClient, targetFtpPath: String, outside: String): List<String> {
        val home = client.homeDirectory?.takeUnless { isSameOrInside(it, targetFtpPath) }
        return listOfNotNull(outside, home).distinct()
    }

    private fun isSameOrInside(path: String, directoryPath: String): Boolean =
        path.trimEnd('/') == directoryPath.trimEnd('/') || path.startsWith(childPathPrefix(directoryPath))
}
