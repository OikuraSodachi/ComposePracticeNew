package com.todokanai.composepracticenew.data.ftp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 해석하지 못한 목록 줄([ListedItem.Unreadable])이 차지한 경로가 삭제의 막힘 판정에 쓰이는 규칙을 검증하는 단위 테스트. */
class ListedItemTest {

    @Test
    fun `해석하지 못한 줄은 그 줄이 나온 디렉터리 안을 차지한다`() {
        val dir = FtpUri("ftp://host/dir")
        val unreadable = ListedItem.Unreadable(dir, "?", ListedItem.Unreadable.Cause.UNINTERPRETABLE)

        assertTrue(dir.isAncestorOf(unreadable.occupiedPath))
        assertFalse(FtpUri("ftp://host/dir/sub").isAncestorOf(unreadable.occupiedPath))
    }
}
