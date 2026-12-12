package com.todokanai.composepracticenew.datasource

import net.lingala.zip4j.ZipFile
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** ZIP 항목을 압축 파일에 담긴 순서대로 읽는지([ZipArchiveExtractor.entries], [zipHeadersOf]) 검증하는 단위 테스트. */
class ZipEntryOrderTest {

    private val dir: File = Files.createTempDirectory("zip-entry-order-test").toFile()

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `내용 보기 항목은 압축 파일에 담긴 순서대로 읽는다`() {
        val zip = zipOf("b.txt", "a.txt", "c/d.txt")

        assertEquals(listOf("b.txt", "a.txt", "c/d.txt"), ZipArchiveExtractor().entries(zip.path, unexpectedPasswordSession()).map { it.path })
    }

    @Test
    fun `항목을 압축 파일에 담긴 순서대로 읽는다`() {
        val zip = zipOf("b.txt", "a.txt")

        assertEquals(listOf("b.txt", "a.txt"), ZipFile(zip).use { zf -> zipHeadersOf(zf).map { it.fileName } })
    }

    /** [names]를 그 순서로 담은 ZIP 파일을 만든다. 항목 내용은 "x"다. */
    private fun zipOf(vararg names: String): File =
        File(dir, "a.zip").also { file ->
            ZipOutputStream(file.outputStream()).use { zos ->
                names.forEach { name ->
                    zos.putNextEntry(ZipEntry(name))
                    zos.write("x".toByteArray())
                    zos.closeEntry()
                }
            }
        }
}
