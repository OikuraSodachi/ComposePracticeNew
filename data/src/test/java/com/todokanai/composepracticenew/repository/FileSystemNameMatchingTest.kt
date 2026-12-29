package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.unconnectedManager
import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FileSystemNameMatchingTest {

    private val local = LocalFileSystem(LocalFileDataSource(Dispatchers.IO), FakeStorageVolumes())
    private val ftp = FtpFileSystem(unconnectedManager())

    private val fileSystems = listOf<Pair<NameMatchFileSystem, String>>(local to "/dir", ftp to "ftp://host/dir")

    @Test
    fun `대소문자만 다른 이름은 같은 항목으로 묶는다`() {
        fileSystems.forEach { (fileSystem, location) ->
            assertSameEntry(fileSystem, location, "readme.txt", "README.TXT")
            assertSameEntry(fileSystem, location, "straße", "STRASSE")
        }
    }

    @Test
    fun `조합형과 분해형처럼 Unicode 정규형만 다른 이름은 같은 항목으로 묶는다`() {
        fileSystems.forEach { (fileSystem, location) ->
            assertSameEntry(fileSystem, location, "한.txt", "한.txt")
            assertSameEntry(fileSystem, location, "café", "CAFÉ")
        }
    }

    @Test
    fun `글자가 다른 이름은 다른 항목으로 본다`() {
        fileSystems.forEach { (fileSystem, location) ->
            assertNotEquals(fileSystem.nameMatchKeyOf("a.txt", location), fileSystem.nameMatchKeyOf("b.txt", location))
            assertNotEquals(fileSystem.nameMatchKeyOf("cafe", location), fileSystem.nameMatchKeyOf("café", location))
        }
    }

    @Test
    fun `위치를 처리하는 파일 시스템의 비교 규칙으로 비교 값을 구한다`() {
        val matching = FileSystemNameMatching(setOf(PrefixedKeyFileSystem("ftp://"), local))

        assertEquals("ftp://:A.txt", matching.matchKeyOf("A.txt", "ftp://host/dir"))
        assertEquals(local.nameMatchKeyOf("A.txt", "/dir"), matching.matchKeyOf("A.txt", "/dir"))
    }

    private fun assertSameEntry(fileSystem: NameMatchFileSystem, location: String, a: String, b: String) {
        assertEquals("$a / $b", fileSystem.nameMatchKeyOf(a, location), fileSystem.nameMatchKeyOf(b, location))
    }

    private class PrefixedKeyFileSystem(private val prefix: String) : NameMatchFileSystem {
        override fun handles(path: String) = path.startsWith(prefix)
        override fun nameMatchKeyOf(name: String, location: String) = "$prefix:$name"
    }
}
