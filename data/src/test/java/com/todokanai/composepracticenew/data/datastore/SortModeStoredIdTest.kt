package com.todokanai.composepracticenew.data.datastore

import com.todokanai.composepracticenew.model.SortMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SortModeStoredIdTest {

    @Test
    fun `저장 식별자는 기존 DataStore 값과 동일하다`() {
        val expected = listOf(
            "BY_DEFAULT",
            "BY_NAME_ASCENDING", "BY_NAME_DESCENDING",
            "BY_SIZE_ASCENDING", "BY_SIZE_DESCENDING",
            "BY_TYPE_ASCENDING", "BY_TYPE_DESCENDING",
            "BY_DATE_ASCENDING", "BY_DATE_DESCENDING"
        )
        assertEquals(expected, SortMode.entries.map { it.storedId })
    }

    @Test
    fun `저장된 식별자를 복원하고, 알 수 없는 값은 BY_DEFAULT로 폴백한다`() {
        SortMode.entries.forEach { assertEquals(it, sortModeOf(it.storedId)) }
        assertEquals(SortMode.BY_DEFAULT, sortModeOf("UNKNOWN"))
        assertEquals(SortMode.BY_DEFAULT, sortModeOf(null))
    }
}
