package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.RemoteStorageStoreFailure
import com.todokanai.composepracticenew.model.RemoteStorageWriteAction
import com.todokanai.composepracticenew.model.RemoteStorageWriteFailureAlert
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteStorageWriteFailuresTest {

    @Test
    fun `꺼낼 화면이 없어도 맡긴 실패를 바로 반환하고 남겨 둔다`() {
        val failures = RemoteStorageWriteFailures()
        val alert = RemoteStorageWriteFailureAlert(RemoteStorageWriteAction.SAVE, RemoteStorageStoreFailure.STORAGE_FULL)

        failures.report(alert)

        assertEquals(listOf(alert), failures.pending.value.map { it.content })
    }
}
