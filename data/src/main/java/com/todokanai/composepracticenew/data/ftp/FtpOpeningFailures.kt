package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.ConnectFailureReason
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.RemoteStep
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal fun connectFailureReasonOf(opening: SessionOpening): ConnectFailureReason = when (opening) {
    SessionOpening.ListingFormatUnknown -> ConnectFailureReason.ListingFormatUnknown
    is SessionOpening.BinaryTypeRefused -> ConnectFailureReason.BinaryTypeRefused(opening.reply)
    is SessionOpening.LoginRefused -> ConnectFailureReason.LoginRefused(opening.reply)
    is SessionOpening.ServiceUnavailable -> ConnectFailureReason.ServiceUnavailable(opening.reply)
    is SessionOpening.CredentialsUnencodable -> ConnectFailureReason.CredentialsUnencodable
    is SessionOpening.IoFailed -> unreachableReasonOf(opening.cause)
    SessionOpening.Opened, SessionOpening.ClosedWhileOpening -> ConnectFailureReason.ConnectionFailed
}

private fun unreachableReasonOf(cause: IOException): ConnectFailureReason =
    generateSequence<Throwable>(cause) { it.cause }.firstNotNullOfOrNull(::knownConnectFailureOf) ?: ConnectFailureReason.ConnectionFailed

private fun knownConnectFailureOf(error: Throwable): ConnectFailureReason? = when (error) {
    is SocketTimeoutException -> ConnectFailureReason.TimedOut
    is UnknownHostException -> ConnectFailureReason.HostNotFound
    is ConnectException, is NoRouteToHostException -> ConnectFailureReason.Unreachable
    else -> null
}

internal fun operationOpenFailureOf(opening: SessionOpening.Failure): FailureReason = when (opening) {
    is SessionOpening.ServerRefusal -> FailureReason.ServerRefused(RemoteStep.OPEN_SESSION, opening.reply)
    SessionOpening.ListingFormatUnknown -> openStepFailed(FailureReason.ListingFormatUnknown)
    is SessionOpening.CredentialsUnencodable -> openStepFailed(FailureReason.UnencodableText(opening.encoding))
    is SessionOpening.IoFailed -> openStepFailed(connectionFailureReason(opening.cause))
    SessionOpening.ClosedWhileOpening -> openStepFailed(FailureReason.ConnectionClosed)
}

private fun openStepFailed(cause: FailureReason): FailureReason = FailureReason.RemoteStepFailed(RemoteStep.OPEN_SESSION, cause)
