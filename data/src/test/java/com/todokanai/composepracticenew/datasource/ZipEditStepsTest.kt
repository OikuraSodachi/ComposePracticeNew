package com.todokanai.composepracticenew.datasource

import org.junit.Assert.assertEquals
import org.junit.Test

/** [isolatedResultOf]가 zip4j의 이름 기준 고치기와 같은 결과를 구하는지 검증하는 단위 테스트. */
class ZipEditStepsTest {

    @Test
    fun `미리 계산은 zip4j처럼 지금 있는 항목의 이름이 아닌 키를 쓰지 않는다`() {
        val infos = listOf(info("x/a.txt"), info("x/b.txt"))

        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(rename("x/" to "y/")), infos))
        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(remove("x/")), infos))
    }

    @Test
    fun `앞 단계에서 지운 이름은 뒤 단계의 키로 쓰지 않는다`() {
        val infos = listOf(info("x/a"), info("x/ab.txt"))

        assertEquals(listOf(null, "x/ab.txt"), isolatedResultOf(listOf(remove("x/a"), rename("x/a" to "y/a")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 구분자를 바꾼 이름으로 찾은 항목이 폴더면 새 이름에 구분자를 붙이고 원래 키로 고른다`() {
        val infos = listOf(info("x\\", ArchiveEntryKind.FOLDER), info("x/a"))

        assertEquals(listOf("x\\", "y/a"), isolatedResultOf(listOf(rename("x/" to "y")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 이름이 같은 항목이 여럿이면 첫 항목의 종류로 새 이름에 구분자를 붙일지 정한다`() {
        val fileFirst = listOf(info("d", ArchiveEntryKind.FILE), info("d", ArchiveEntryKind.FOLDER))
        val folderFirst = fileFirst.reversed()

        assertEquals(listOf("e", "e"), isolatedResultOf(listOf(rename("d" to "e")), fileFirst))
        assertEquals(listOf("e/", "e/"), isolatedResultOf(listOf(rename("d" to "e")), folderFirst))
    }

    /** 지우기 단계. */
    private fun remove(vararg names: String) = ZipEditStep.Remove(names.toList())

    /** 이름 바꾸기 단계. */
    private fun rename(vararg names: Pair<String, String>) = ZipEditStep.Rename(names.toMap())

    /** [path]의 목록 정보. '/'로 끝나면 폴더다. */
    private fun info(path: String) = info(path, if (path.endsWith('/')) ArchiveEntryKind.FOLDER else ArchiveEntryKind.FILE)

    /** 종류가 [kind]인 [path]의 목록 정보. */
    private fun info(path: String, kind: ArchiveEntryKind) = ArchiveEntryInfo(path, kind, size = 1, lastModifiedMillis = 0, isEncrypted = false)
}
