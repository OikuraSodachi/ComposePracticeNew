package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FtpCommandRunner internal constructor(
    private val session: FtpCommandSession
) {

    /** 성공 판정은 명령마다 성공 응답을 아는 commons-net의 반환값을 따른다. */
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

    /** LIST 서버의 목록 조회는 세션을 조회한 폴더 안에 남기므로, 그 폴더를 지우거나 옮기는 명령은 대상 밖에서 보낸다 — 세션이 들어가 있는 디렉터리의 삭제를 거부하는 서버가 있다. 명령과 같은 잠금 안에서 실행해야 그 사이 다른 조회가 다시 들어가지 않는다. 나가기는 그런 서버를 위한 사전 조치이므로, 어디로도 나가지 못해도 명령은 보내고 서버의 응답을 결과로 삼는다. */
    internal fun leavingTarget(targetFtpPath: String, outside: String): (FtpCommandClient) -> Unit {
        require(!isSameOrInside(outside, targetFtpPath)) { "나갈 곳이 대상 안이다: $outside" }
        return { client ->
            val current = client.workingDirectory
            if (current != null && isSameOrInside(current, targetFtpPath)) {
                exitCandidates(client, targetFtpPath, outside).firstOrNull { client.changeDirectory(it) }
            }
        }
    }

    /**
     * [targetFtpPath] 밖으로 나갈 때 차례로 시도할 디렉터리. 대상의 상위 디렉터리를 먼저, 거부되면 로그인 홈([FtpCommandClient.homeDirectory])을 시도한다.
     * 가상 경로 권한을 쓰는 서버는 상위 디렉터리로의 이동을 거부할 수 있지만, 홈은 로그인한 사용자가 들어가 있던 곳이다. 홈이 대상 안이면 시도하지 않는다.
     * @param client 잠금을 확보한 FTP 클라이언트
     */
    private fun exitCandidates(client: FtpCommandClient, targetFtpPath: String, outside: String): List<String> {
        val home = client.homeDirectory?.takeUnless { isSameOrInside(it, targetFtpPath) }
        return listOfNotNull(outside, home).distinct()
    }

    private fun isSameOrInside(path: String, directoryPath: String): Boolean =
        path.trimEnd('/') == directoryPath.trimEnd('/') || path.startsWith(directoryPath.trimEnd('/') + "/")
}
