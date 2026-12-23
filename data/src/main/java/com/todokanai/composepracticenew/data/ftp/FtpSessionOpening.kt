package com.todokanai.composepracticenew.data.ftp

import java.io.IOException

internal class FtpEndpoint(val address: String, val port: Int, val userId: String, val password: String, val controlEncoding: String)

internal sealed interface SessionOpening {

    data object Opened : SessionOpening

    sealed interface ServerRefusal : SessionOpening {
        val reply: String
    }

    data class ServiceUnavailable(override val reply: String) : ServerRefusal

    data class LoginRefused(override val reply: String) : ServerRefusal

    data class BinaryTypeRefused(override val reply: String) : ServerRefusal

    data class CredentialsUnencodable(val encoding: String) : SessionOpening

    data object ListingFormatUnknown : SessionOpening

    data class IoFailed(val cause: IOException) : SessionOpening

    data object ClosedWhileOpening : SessionOpening
}
