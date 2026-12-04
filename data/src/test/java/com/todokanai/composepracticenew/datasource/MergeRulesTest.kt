package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Test

/** [mergeActionOf]가 덮어쓰기·합치기에서 옮길 항목과 그 자리의 기존 항목에 따라 다루는 방법을 정하는지 검증하는 단위 테스트. */
class MergeRulesTest {

    @Test
    fun `빈 자리는 옮기고 파일 위의 파일은 교체하며 폴더 위의 폴더는 합친다`() {
        assertEquals(MergeAction.Move, mergeActionOf(MergeEntryKind.FILE, null))
        assertEquals(MergeAction.Move, mergeActionOf(MergeEntryKind.FOLDER, null))
        assertEquals(MergeAction.Replace, mergeActionOf(MergeEntryKind.FILE, MergeEntryKind.FILE))
        assertEquals(MergeAction.MergeInto, mergeActionOf(MergeEntryKind.FOLDER, MergeEntryKind.FOLDER))
    }

    @Test
    fun `종류가 다르면 종류 충돌로 막는다`() {
        assertEquals(FailureReason.KindConflict("a"), blockedReason(MergeEntryKind.FILE, MergeEntryKind.FOLDER))
        assertEquals(FailureReason.KindConflict("a"), blockedReason(MergeEntryKind.FOLDER, MergeEntryKind.FILE))
    }

    @Test
    fun `링크가 끼면 빈 자리여도 링크로 막는다`() {
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.LINK, null))
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.LINK, MergeEntryKind.FILE))
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.FILE, MergeEntryKind.LINK))
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.FOLDER, MergeEntryKind.LINK))
    }

    /** 막힌 판정의 실패 원인을 자리 `a`로 만든다. 막히지 않았으면 테스트를 실패시킨다. */
    private fun blockedReason(moving: MergeEntryKind, existing: MergeEntryKind?): FailureReason =
        (mergeActionOf(moving, existing) as? MergeAction.Blocked)?.reasonAt("a") ?: throw AssertionError("막히지 않음: $moving → $existing")
}
