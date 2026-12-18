package com.todokanai.composepracticenew.data.ftp

internal fun directoryTarget(path: String) = RemoteDeletionTarget(FtpUri(path), path.substringAfterLast('/'), isDirectory = true)

internal fun fileTarget(path: String) = RemoteDeletionTarget(FtpUri(path), path.substringAfterLast('/'), isDirectory = false)
