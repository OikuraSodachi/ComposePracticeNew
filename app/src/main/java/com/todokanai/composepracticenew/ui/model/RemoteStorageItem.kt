package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.RemoteServer as DomainRemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageItem as DomainRemoteStorageItem

@Immutable
data class RemoteStorageItem(
    val id: Long,
    val name: String,
    val address: String,
    val port: Int,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
) {
    companion object {
        val PORT_RANGE = DomainRemoteServer.PORT_RANGE

        fun from(domain: DomainRemoteStorageItem) = RemoteStorageItem(
            id = domain.id,
            name = domain.server.name,
            address = domain.server.address,
            port = domain.server.port,
            userId = domain.server.userId,
            password = domain.server.password,
            settings = RemoteProtocolSettings.from(domain.server.settings)
        )
    }

    fun toDomain() = DomainRemoteStorageItem(
        id = id,
        server = DomainRemoteServer(
            name = name,
            address = address,
            port = port,
            userId = userId,
            password = password,
            settings = settings.toDomain()
        )
    )
}
