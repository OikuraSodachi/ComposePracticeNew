package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SevenZipIncompleteListingTest {

    @Test
    fun `빠진 볼륨이 없어도 오류 표시가 있으면 읽지 못하는 압축 파일로 알린다`() {
        listOf(HEADERS_ERROR, UNEXPECTED_END, UNSUPPORTED_FEATURE).forEach { flag ->
            assertEquals(FailureReason.UnreadableArchive("a.rar"), reasonOf(errorFlags = flag))
        }
    }

    @Test
    fun `오류 표시가 없으면 실패로 보지 않는다`() {
        assertNull(reasonOf(errorFlags = 0))
        assertNull(reasonOf(errorFlags = null))
    }

    @Test
    fun `요청한 다음 볼륨이 없어도 아카이브가 오류를 알리지 않으면 세트의 끝으로 본다`() {
        assertNull(reasonOf(missingVolume = "a.part3.rar", errorFlags = 0))
    }

    @Test
    fun `아카이브가 빠진 볼륨을 알리면 오류 표시가 있어도 빠진 볼륨으로 알린다`() {
        val expected = FailureReason.MissingArchiveVolume("a.rar", "a.part2.rar")

        assertEquals(expected, reasonOf(missingVolume = "a.part2.rar", error = "Missing volume : a.part2.rar", errorFlags = 0))
        assertEquals(expected, reasonOf(missingVolume = "a.part2.rar", error = "Missing volume : a.part2.rar", errorFlags = UNEXPECTED_END))
    }

    @Test
    fun `마지막 볼륨이 잘려 다음 볼륨을 요청했으면 빠진 볼륨이 아니라 손상으로 알린다`() {
        assertEquals(FailureReason.UnreadableArchive("a.rar"), reasonOf(missingVolume = "a.part3.rar", errorFlags = UNEXPECTED_END))
    }

    @Test
    fun `오류 표시가 목록 누락을 뜻하지 않는 형식은 표시가 있어도 실패로 보지 않는다`() {
        assertNull(reasonOf(errorFlags = HEADERS_ERROR, errorFlagsMeanIncompleteListing = false))
    }

    @Test
    fun `라이브러리에 준 볼륨을 다 읽지 못했으면 오류 표시가 없어도 손상으로 알린다`() {
        assertEquals(FailureReason.UnreadableArchive("a.rar"), reasonOf(errorFlags = 0, suppliedVolumes = 2, readVolumes = 1))
    }

    @Test
    fun `준 볼륨을 모두 읽었거나 읽은 볼륨 수를 알리지 않는 형식이면 실패로 보지 않는다`() {
        assertNull(reasonOf(errorFlags = 0, suppliedVolumes = 2, readVolumes = 2))
        assertNull(reasonOf(errorFlags = 0, suppliedVolumes = 1, readVolumes = null))
    }

    private fun reasonOf(
        missingVolume: String? = null,
        error: Any? = null,
        errorFlags: Int?,
        errorFlagsMeanIncompleteListing: Boolean = true,
        suppliedVolumes: Int = 1,
        readVolumes: Int? = null,
    ): FailureReason? = incompleteListingFailureOf("a.rar", missingVolume, error, errorFlags, errorFlagsMeanIncompleteListing, suppliedVolumes, readVolumes)?.reason

    private companion object {
        const val HEADERS_ERROR = 1 shl 1
        const val UNEXPECTED_END = 1 shl 5
        const val UNSUPPORTED_FEATURE = 1 shl 8
    }
}
