package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import org.junit.Assert.assertEquals
import org.junit.Test

class MergeRulesTest {

    @Test
    fun `파일 위의 파일은 교체하며 폴더 위의 폴더는 합친다`() {
        assertEquals(MergeAction.Replace, mergeActionOf(MergeEntryKind.FILE, MergeEntryKind.FILE))
        assertEquals(MergeAction.MergeInto, mergeActionOf(MergeEntryKind.FOLDER, MergeEntryKind.FOLDER))
    }

    @Test
    fun `종류가 다르면 종류 충돌로 막는다`() {
        assertEquals(FailureReason.KindConflict("a"), blockedReason(MergeEntryKind.FILE, MergeEntryKind.FOLDER))
        assertEquals(FailureReason.KindConflict("a"), blockedReason(MergeEntryKind.FOLDER, MergeEntryKind.FILE))
    }

    @Test
    fun `링크가 끼면 링크로 막는다`() {
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.LINK, MergeEntryKind.FILE))
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.FILE, MergeEntryKind.LINK))
        assertEquals(FailureReason.UnsupportedLink("a"), blockedReason(MergeEntryKind.FOLDER, MergeEntryKind.LINK))
    }

    @Test
    fun `합치는 폴더 안의 빈 자리로는 파일과 폴더를 옮기고 링크는 막는다`() {
        assertEquals(null, mergeActionInMergedFolderOf(MergeEntryKind.FILE, null))
        assertEquals(null, mergeActionInMergedFolderOf(MergeEntryKind.FOLDER, null))
        assertEquals(MergeAction.LinkInvolved, mergeActionInMergedFolderOf(MergeEntryKind.LINK, null))
    }

    @Test
    fun `합치는 폴더 안의 찬 자리는 한 자리의 판정과 같다`() {
        for (moving in MergeEntryKind.entries) for (existing in MergeEntryKind.entries) {
            assertEquals(mergeActionOf(moving, existing), mergeActionInMergedFolderOf(moving, existing))
        }
    }

    private fun blockedReason(moving: MergeEntryKind, existing: MergeEntryKind): FailureReason =
        (mergeActionOf(moving, existing) as? MergeAction.Blocked)?.reasonAt("a") ?: throw AssertionError("막히지 않음: $moving → $existing")
}
