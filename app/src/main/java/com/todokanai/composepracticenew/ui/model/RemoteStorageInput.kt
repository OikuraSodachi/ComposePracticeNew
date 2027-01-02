package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.RemoteStorageInput as DomainRemoteStorageInput

@Immutable
data class RemoteStorageInput(
    val editedId: Long?,
    val name: String,
    val address: String,
    val port: String,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
) {
    fun toDomain() = DomainRemoteStorageInput(
        editedId = editedId,
        name = name,
        address = address,
        port = port,
        userId = userId,
        password = password,
        settings = settings.toDomain()
    )
}
