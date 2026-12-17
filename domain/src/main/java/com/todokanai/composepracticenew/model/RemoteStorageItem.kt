package com.todokanai.composepracticenew.model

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
        internal val PORT_RANGE = 1..65535
    }
}
