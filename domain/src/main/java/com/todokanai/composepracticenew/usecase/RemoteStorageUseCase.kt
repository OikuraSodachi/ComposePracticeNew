package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageInput
import com.todokanai.composepracticenew.model.RemoteStorageInputCheck
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import kotlinx.coroutines.flow.Flow

class RemoteStorageUseCase(private val repo: RemoteStorageRepository) {
    fun getAll(): Flow<RemoteStorageListing> = repo.getAll()

    /** 아이디·비밀번호는 익명 접속을 위해 빈 값을 허용한다. */
    fun validateInput(input: RemoteStorageInput): RemoteStorageInputCheck {
        val port = validPortOf(input.port)
        val errors = violationsOf(input, port)
        return if (port != null && errors.isEmpty()) RemoteStorageInputCheck.Valid(input.editedId, serverOf(input, port)) else RemoteStorageInputCheck.Invalid(errors)
    }

    suspend fun save(input: RemoteStorageInputCheck.Valid): RemoteStorageWriteResult = when (val id = input.editedId) {
        null -> repo.add(input.server)
        else -> repo.replace(id, input.server)
    }

    suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult = repo.delete(item)

    private fun violationsOf(input: RemoteStorageInput, port: Int?): Set<RemoteStorageInputError> = buildSet {
        if (input.name.isBlank()) add(RemoteStorageInputError.NAME_BLANK)
        if (input.address.isBlank()) add(RemoteStorageInputError.ADDRESS_BLANK)
        if (port == null) add(RemoteStorageInputError.PORT_OUT_OF_RANGE)
    }

    private fun validPortOf(port: String): Int? = port.toIntOrNull()?.takeIf { it in RemoteServer.PORT_RANGE }

    private fun serverOf(input: RemoteStorageInput, port: Int) = RemoteServer(
        name = input.name,
        address = input.address,
        port = port,
        userId = input.userId,
        password = input.password,
        settings = input.settings
    )
}
