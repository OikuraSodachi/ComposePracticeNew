package com.todokanai.composepracticenew.usecase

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

    /** 이름·주소는 공백뿐일 수 없고, 포트는 1~65535 범위의 정수여야 한다. 아이디·비밀번호는 익명 접속을 위해 빈 값을 허용한다. */
    fun validateInput(input: RemoteStorageInput): RemoteStorageInputCheck {
        val errors = violationsOf(input)
        return if (errors.isEmpty()) RemoteStorageInputCheck.Valid(itemOf(input)) else RemoteStorageInputCheck.Invalid(errors)
    }

    suspend fun save(input: RemoteStorageInputCheck.Valid): RemoteStorageWriteResult = repo.insert(input.item)

    suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult = repo.delete(item)

    private fun violationsOf(input: RemoteStorageInput): Set<RemoteStorageInputError> = buildSet {
        if (input.name.isBlank()) add(RemoteStorageInputError.NAME_BLANK)
        if (input.address.isBlank()) add(RemoteStorageInputError.ADDRESS_BLANK)
        if (!isValidPort(input.port)) add(RemoteStorageInputError.PORT_OUT_OF_RANGE)
    }

    private fun isValidPort(port: String): Boolean = port.toIntOrNull()?.let { it in RemoteStorageItem.PORT_RANGE } ?: false

    private fun itemOf(input: RemoteStorageInput) = RemoteStorageItem(
        id = input.id,
        name = input.name,
        address = input.address,
        port = input.port.toInt(),
        userId = input.userId,
        password = input.password,
        settings = input.settings
    )
}
