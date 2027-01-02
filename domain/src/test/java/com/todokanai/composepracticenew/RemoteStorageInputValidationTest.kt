package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteServer
import com.todokanai.composepracticenew.model.RemoteStorageInput
import com.todokanai.composepracticenew.model.RemoteStorageInputCheck
import com.todokanai.composepracticenew.model.RemoteStorageInputError
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.model.RemoteStorageListing
import com.todokanai.composepracticenew.model.RemoteStorageWriteResult
import com.todokanai.composepracticenew.repository.RemoteStorageRepository
import com.todokanai.composepracticenew.usecase.RemoteStorageUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteStorageInputValidationTest {

    private val repo = RecordingRemoteStorageRepository()
    private val useCase = RemoteStorageUseCase(repo)

    @Test
    fun `이름·주소가 있고 포트가 범위 안이면 유효하다`() {
        assertTrue(useCase.validateInput(input(name = "nas", address = "192.168.0.1", port = "21")) is RemoteStorageInputCheck.Valid)
    }

    @Test
    fun `아이디·비밀번호와 무관하게 이름·주소·포트만 검증한다`() {
        assertTrue(useCase.validateInput(input(name = "n", address = "a", port = "65535")) is RemoteStorageInputCheck.Valid)
    }

    @Test
    fun `공백뿐인 이름과 주소는 거부한다`() {
        assertEquals(
            RemoteStorageInputCheck.Invalid(setOf(RemoteStorageInputError.NAME_BLANK, RemoteStorageInputError.ADDRESS_BLANK)),
            useCase.validateInput(input(name = "  ", address = "", port = "21"))
        )
    }

    @Test
    fun `포트는 1~65535 정수만 허용한다`() {
        listOf("0", "65536", "-1", "abc", "", " 21").forEach { port ->
            assertEquals(
                "port=\"$port\"",
                RemoteStorageInputCheck.Invalid(setOf(RemoteStorageInputError.PORT_OUT_OF_RANGE)),
                useCase.validateInput(input(name = "n", address = "a", port = port))
            )
        }
        listOf("1", "21", "65535").forEach { port ->
            assertTrue("port=\"$port\"", useCase.validateInput(input(name = "n", address = "a", port = port)) is RemoteStorageInputCheck.Valid)
        }
    }

    @Test
    fun `수정한 입력은 포트를 숫자로 바꾸고 프로토콜 설정을 유지해 그 id의 서버를 교체한다`() {
        val settings = RemoteProtocolSettings.Ftp("EUC-KR")
        val check = useCase.validateInput(input(editedId = 7, name = "nas", address = "a", port = "2121", settings = settings))

        runBlocking { useCase.save(check as RemoteStorageInputCheck.Valid) }

        assertEquals(
            listOf(RemoteStorageItem(id = 7, server = RemoteServer(name = "nas", address = "a", port = 2121, userId = "u", password = "p", settings = settings))),
            repo.replaced
        )
        assertEquals(emptyList<RemoteServer>(), repo.added)
    }

    @Test
    fun `새 입력은 서버를 추가한다`() {
        val settings = RemoteProtocolSettings.Ftp("EUC-KR")
        val check = useCase.validateInput(input(name = "nas", address = "a", port = "2121", settings = settings))

        runBlocking { useCase.save(check as RemoteStorageInputCheck.Valid) }

        assertEquals(listOf(RemoteServer(name = "nas", address = "a", port = 2121, userId = "u", password = "p", settings = settings)), repo.added)
        assertEquals(emptyList<RemoteStorageItem>(), repo.replaced)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `위반한 규칙이 없는 거부 결과는 만들 수 없다`() {
        RemoteStorageInputCheck.Invalid(emptySet())
    }

    private fun input(
        editedId: Long? = null,
        name: String,
        address: String,
        port: String,
        settings: RemoteProtocolSettings = RemoteProtocolSettings.Ftp("UTF-8")
    ) = RemoteStorageInput(editedId = editedId, name = name, address = address, port = port, userId = "u", password = "p", settings = settings)

    private class RecordingRemoteStorageRepository : RemoteStorageRepository {
        val added = mutableListOf<RemoteServer>()
        val replaced = mutableListOf<RemoteStorageItem>()

        override fun getAll(): Flow<RemoteStorageListing> = emptyFlow()
        override suspend fun add(server: RemoteServer): RemoteStorageWriteResult = RemoteStorageWriteResult.Written.also { added += server }
        override suspend fun replace(id: Long, server: RemoteServer): RemoteStorageWriteResult = RemoteStorageWriteResult.Written.also { replaced += RemoteStorageItem(id, server) }
        override suspend fun delete(item: RemoteStorageItem): RemoteStorageWriteResult = RemoteStorageWriteResult.Written
    }
}
