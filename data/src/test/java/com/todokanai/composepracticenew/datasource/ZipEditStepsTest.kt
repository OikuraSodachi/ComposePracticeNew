package com.todokanai.composepracticenew.datasource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [isolatedResultOf]가 zip4j의 이름 기준 고치기와 같은 결과를 구하는지 검증하는 단위 테스트. */
class ZipEditStepsTest {

    @Test
    fun `미리 계산은 zip4j처럼 지금 있는 항목의 이름이 아닌 키를 쓰지 않는다`() {
        val infos = listOf(entryInfo("x/a.txt"), entryInfo("x/b.txt"))

        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(rename("x/" to "y/")), infos))
        assertEquals(listOf("x/a.txt", "x/b.txt"), isolatedResultOf(listOf(removeStep("x/")), infos))
    }

    @Test
    fun `앞 단계에서 지운 이름은 뒤 단계의 키로 쓰지 않는다`() {
        val infos = listOf(entryInfo("x/a"), entryInfo("x/ab.txt"))

        assertEquals(listOf(null, "x/ab.txt"), isolatedResultOf(listOf(removeStep("x/a"), rename("x/a" to "y/a")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 구분자를 바꾼 이름으로 찾은 항목이 폴더면 새 이름에 구분자를 붙이고 원래 키로 고른다`() {
        val infos = listOf(entryInfo("x\\", ArchiveEntryKind.FOLDER), entryInfo("x/a"))

        assertEquals(listOf("x\\", "y/a"), isolatedResultOf(listOf(rename("x/" to "y")), infos))
    }

    @Test
    fun `미리 계산은 zip4j처럼 이름이 같은 항목이 여럿이면 첫 항목의 종류로 새 이름에 구분자를 붙일지 정한다`() {
        val fileFirst = listOf(entryInfo("d", ArchiveEntryKind.FILE), entryInfo("d", ArchiveEntryKind.FOLDER))
        val folderFirst = fileFirst.reversed()

        assertEquals(listOf("e", "e"), isolatedResultOf(listOf(rename("d" to "e")), fileFirst))
        assertEquals(listOf("e/", "e/"), isolatedResultOf(listOf(rename("d" to "e")), folderFirst))
    }

    @Test
    fun `한 항목이 결과가 다른 두 키로 시작하면 결과를 정할 수 없어 null이다`() {
        val infos = listOf(entryInfo("x/", ArchiveEntryKind.FOLDER), entryInfo("x/s"), entryInfo("x/sub/a"))

        assertNull(isolatedResultOf(listOf(rename("x/" to "y/", "x/s" to "z/s")), infos))
    }

    private fun rename(vararg names: Pair<String, String>) = ZipEditStep.Rename(names.toMap())
}
