package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult

class FtpCommandExecutor internal constructor(
    private val commands: FtpCommandRunner
) {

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
}
