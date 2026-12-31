package com.todokanai.composepracticenew.ui.model

sealed interface ConnectFailureDialog {
    data object UnreadableServer : ConnectFailureDialog

    data class BinaryTypeRefused(val reply: String) : ConnectFailureDialog

    data object InvalidPort : ConnectFailureDialog

    data object CredentialsUnencodable : ConnectFailureDialog
}
