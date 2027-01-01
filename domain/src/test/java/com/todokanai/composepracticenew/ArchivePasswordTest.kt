package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.PasswordAnswer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class ArchivePasswordTest {

    @Test
    fun `빈 비밀번호는 만들 수 없다`() {
        assertThrows(IllegalArgumentException::class.java) { ArchivePassword("") }
    }

    @Test
    fun `문자열로 바꿔도 비밀번호가 드러나지 않는다`() {
        assertFalse(ArchivePassword("secret").toString().contains("secret"))
        assertFalse(PasswordAnswer.Enter(ArchivePassword("secret")).toString().contains("secret"))
    }
}
