package com.todokanai.composepracticenew.data.ftp

import java.io.IOException

internal class FtpEndpoint(val address: String, val port: Int, val userId: String, val password: String, val controlEncoding: String)

internal sealed interface SessionOpening {

    data object Opened : SessionOpening

    sealed interface Failure : SessionOpening

    sealed interface ServerRefusal : Failure {
        val reply: String
    }

    data class ServiceUnavailable(override val reply: String) : ServerRefusal

    data class LoginRefused(override val reply: String) : ServerRefusal

    data class BinaryTypeRefused(override val reply: String) : ServerRefusal

    data class CredentialsUnencodable(val encoding: String) : Failure

    data object ListingFormatUnknown : Failure

    data class IoFailed(val cause: IOException) : Failure

    data object ClosedWhileOpening : Failure
}
