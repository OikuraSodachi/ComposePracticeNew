package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.RemoteProtocolSettings as DomainRemoteProtocolSettings

@Immutable
sealed interface RemoteProtocolSettings {

    fun toDomain(): DomainRemoteProtocolSettings

    data class Ftp(val encoding: String) : RemoteProtocolSettings {
        override fun toDomain() = DomainRemoteProtocolSettings.Ftp(encoding)

        companion object {
            const val DEFAULT_PORT = 21
            const val DEFAULT_ENCODING = "UTF-8"
        }
    }

    companion object {
        fun from(domain: DomainRemoteProtocolSettings): RemoteProtocolSettings = when (domain) {
            is DomainRemoteProtocolSettings.Ftp -> Ftp(domain.encoding)
        }
    }
}
