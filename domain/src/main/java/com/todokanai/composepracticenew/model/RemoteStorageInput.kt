package com.todokanai.composepracticenew.model

/**
 * 검증 전의 값이다.
 * @param editedId 수정할 항목의 id. 새 항목이면 null
 */
data class RemoteStorageInput(
    val editedId: Long?,
    val name: String,
    val address: String,
    val port: String,
    val userId: String,
    val password: String,
    val settings: RemoteProtocolSettings
)
