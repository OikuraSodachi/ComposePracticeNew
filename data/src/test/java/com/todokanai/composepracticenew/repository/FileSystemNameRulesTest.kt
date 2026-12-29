package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.unconnectedManager
import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileSystemNameRulesTest {

    private val local = LocalFileSystem(LocalFileDataSource(Dispatchers.IO), FakeStorageVolumes())
    private val ftp = FtpFileSystem(unconnectedManager())

    @Test
    fun `로컬·FTP 모두 UTF-8 255바이트까지 허용하고 초과하면 거부한다`() {
        listOf(local to NameLocation.NewIn("/dir"), ftp to NameLocation.NewIn("ftp://host/dir")).forEach { (fileSystem, location) ->
            assertTrue(fileSystem.nameViolationsOf("a".repeat(255), location).isEmpty())
            assertEquals(setOf(FileNameError.TOO_LONG), fileSystem.nameViolationsOf("a".repeat(256), location))
            assertTrue(fileSystem.nameViolationsOf("가".repeat(85), location).isEmpty())
            assertEquals(setOf(FileNameError.TOO_LONG), fileSystem.nameViolationsOf("가".repeat(86), location))
        }
    }

    @Test
    fun `위치를 처리하는 파일 시스템의 제약으로 판정한다`() {
        val rules = FileSystemNameRules(setOf(RejectingFileSystem("ftp://"), local))

        assertEquals(setOf(FileNameError.RESERVED_NAME), rules.violationsOf("a", NameLocation.NewIn("ftp://host/dir")))
        assertTrue(rules.violationsOf("a", NameLocation.NewIn("/dir")).isEmpty())
    }

    @Test
    fun `위치를 처리하는 파일 시스템이 없으면 확인할 수 없음으로 거부한다`() {
        val rules = FileSystemNameRules(setOf(local))

        assertEquals(setOf(FileNameError.UNVERIFIABLE_LOCATION), rules.violationsOf("a", NameLocation.NewIn("ftp://host/dir")))
    }

    private class RejectingFileSystem(private val prefix: String) : NameRuleFileSystem {
        override fun handles(path: String) = path.startsWith(prefix)
        override fun nameViolationsOf(fullName: String, location: NameLocation) = setOf(FileNameError.RESERVED_NAME)
    }
}
