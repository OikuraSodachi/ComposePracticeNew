package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.RemoteStorageItem as DomainRemoteStorageItem

@Immutable
data class RemoteStorageItem(
    val id: Long = 0,
    val name: String,
    val address: String,
    val port: Int,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
) {
    companion object {
        val PORT_RANGE = DomainRemoteStorageItem.PORT_RANGE

        fun from(domain: DomainRemoteStorageItem) = RemoteStorageItem(
            id = domain.id,
            name = domain.name,
            address = domain.address,
            port = domain.port,
            userId = domain.userId,
            password = domain.password,
            settings = RemoteProtocolSettings.from(domain.settings)
        )
    }

    fun toDomain() = DomainRemoteStorageItem(
        id = id,
        name = name,
        address = address,
        port = port,
        userId = userId,
        password = password,
        settings = settings.toDomain()
    )
}
