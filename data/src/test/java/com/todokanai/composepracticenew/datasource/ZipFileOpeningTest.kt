package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ZipFileOpeningTest {

    private val dir: File = Files.createTempDirectory("zip-file-opening-test").toFile()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `헤더를 읽다 zip4j가 IOException이 아닌 예외를 던지면 읽지 못하는 압축 파일로 실패한다`() {
        val zip = zipWithShortZip64Field(File(dir, "a.zip"))

        val thrown = assertThrows(LocalFailureException::class.java) { openZipFile(zip) }

        assertEquals(FailureReason.UnreadableArchive("a.zip"), thrown.reason)
        assertTrue(thrown.cause is RuntimeException)
    }
}
