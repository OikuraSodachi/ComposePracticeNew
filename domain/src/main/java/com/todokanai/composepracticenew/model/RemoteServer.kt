package com.todokanai.composepracticenew.model

data class RemoteServer(
    val name: String,
    val address: String,
    val port: Int,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
) {
    companion object {
        val PORT_RANGE = 1..65535
    }
}
