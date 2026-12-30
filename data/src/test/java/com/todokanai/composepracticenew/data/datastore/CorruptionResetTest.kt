package com.todokanai.composepracticenew.data.datastore

import org.junit.Assert.assertTrue
import androidx.datastore.core.CorruptionException
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import com.todokanai.composepracticenew.model.PreferenceFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CorruptionResetTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    @Test
    fun `손상된 파일은 빈 설정으로 바뀌고 초기화를 알리며 손상 원인을 기록한다`() = runBlocking {
        val file = folder.newFile("settings.preferences_pb").apply { writeBytes(byteArrayOf(0x0A, 0x05)) }
        val recorded = mutableListOf<Pair<PreferenceFailure, Throwable>>()
        val failures = PreferenceFailureNotices { failure, cause -> recorded += failure to cause }
        val corruptionReset = CorruptionReset(failures)
        val dataStore = PreferenceDataStoreFactory.create(
            corruptionHandler = corruptionReset.handler,
            scope = storeScope,
            produceFile = { file }
        )
        PreferencesStore(dataStore, storeScope, failures, corruptionReset)

        withTimeout(5_000) {
            assertEquals(emptyPreferences(), dataStore.data.first())
            assertEquals(PreferenceFailure.RESET, failures.pending.first { it.isNotEmpty() }.single().content)
            assertEquals(PreferenceFailure.RESET, recorded.single().first)
            assertTrue(recorded.single().second is CorruptionException)
        }
    }
}
