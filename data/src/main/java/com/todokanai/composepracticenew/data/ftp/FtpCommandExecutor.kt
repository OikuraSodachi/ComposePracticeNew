package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FtpCommandExecutor internal constructor(
    private val session: FtpCommandSession,
    private val commands: FtpCommandRunner
) {

    /**
     * fromPath를 toPath로 이름 변경 또는 이동한다.
     * 알려진 한계: 서버가 목록에서 숨긴 항목이 toPath에 있으면 충돌 검사에 보이지 않아, RNTO가 기존 파일을 바꾸는 서버(vsftpd 등)에서는
     * 묻지 않고 덮어쓴다([FtpListingReader.identifiedListing]).
     * @param fromPath 원본 경로
     * @param toPath 변경할 경로
     */
    internal suspend fun rename(fromPath: FtpUri, toPath: FtpUri): IoResult<Unit> {
        val fromFtpPath = fromPath.serverPath
        val toFtpPath = toPath.serverPath
        return commands.run(FtpCommand.RENAME, commands.leavingTarget(fromFtpPath, outside = parentFtpPath(fromFtpPath))) {
            it.rename(fromFtpPath, toFtpPath)
        }
    }

    internal suspend fun makeDirectory(path: FtpUri): IoResult<Unit> {
        val ftpPath = path.serverPath
        return commands.run(FtpCommand.MKD) { it.makeDirectory(ftpPath) }
    }

    /** 이미 있는 폴더에도 권한 없음과 같은 거부 응답이 와 응답으로는 구분할 수 없으므로, 거부되면 그 폴더로 CWD해 있는지 확인한다. */
    internal suspend fun ensureDirectory(ftpPath: String): IoResult<Unit> =
        session.withConnectedClient { client ->
            withContext(Dispatchers.IO) {
                if (client.makeDirectory(ftpPath)) {
                    IoResult.Done
                } else {
                    // 확인하는 CWD가 마지막 응답을 덮어쓰기 전에 MKD의 거부 응답을 읽어 둔다
                    val refused = FtpReplyRules.refusal(FtpCommand.MKD, client.getReplyString())
                    if (client.changeDirectory(ftpPath)) IoResult.Done else refused
                }
            }
        }
}
